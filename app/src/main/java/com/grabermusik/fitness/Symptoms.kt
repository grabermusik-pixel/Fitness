package com.grabermusik.fitness

import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Beschwerden erfassen und lernen, welche Messmuster vorher auftreten (wie Whoop „Symptome vorhersagen“). */
object Symptoms {
    /** Beschwerden, bei denen der Körper wirklich krank ist (Normalwerte aussetzen, nicht nach dem Grund fragen) */
    val ILL = setOf("Erkältung", "Halsschmerzen", "Fieber", "Gliederschmerzen", "Magen-Darm")
    fun ill(d: AppData, date: String) = d.symptoms[date].orEmpty().any { it in ILL }
    val LIST = listOf("Erkältung", "Halsschmerzen", "Kopfschmerzen", "Müdigkeit", "Fieber", "Gliederschmerzen", "Magen-Darm", "Allergie", "Migräne", "Rückenschmerzen")
    private val SIG = listOf("Ruhepuls nachts", "HRV", "Körpertemperatur", "Atemfrequenz")

    private fun zs(d: AppData, date: String): Map<String, Double> = Scores.monitor(d, date).signals.associate { it.name to it.z }

    /** Beginn jeder Episode (kein gleicher Eintrag in den 3 Tagen davor). */
    fun episodes(d: AppData, s: String): List<String> = d.symptoms.filter { s in it.value }.keys.sorted().filter { k -> (1L..3L).none { d.symptoms[dateMinus(k, it)]?.contains(s) == true } }

    data class Pattern(val symptom: String, val n: Int, val signals: Map<String, Double>, val text: String)
    /** Typisches Muster am Vortag und am ersten Tag. */
    fun patterns(d: AppData): List<Pattern> = LIST.mapNotNull { s ->
        val eps = episodes(d, s)
        if (eps.size < 2) return@mapNotNull null
        val per = eps.map { k -> val a = zs(d, dateMinus(k, 1)); val b = zs(d, k); SIG.associateWith { n -> listOfNotNull(a[n], b[n]).takeIf { it.isNotEmpty() }?.average() } }
        val avg = SIG.associateWith { n -> per.mapNotNull { it[n] }.takeIf { it.size >= 2 }?.average() }.filterValues { it != null }.mapValues { it.value!! }
        if (avg.isEmpty()) return@mapNotNull null
        val strong = avg.filter { abs(it.value) >= 0.8 }
        val text = if (strong.isEmpty()) "Noch kein klares Muster." else "Davor typisch: " + strong.entries.joinToString(", ") { (k, v) ->
            when (k) { "HRV" -> "HRV ${if (v < 0) "fällt" else "steigt"}"; "Ruhepuls nachts" -> "Ruhepuls ${if (v > 0) "steigt" else "sinkt"}"; "Körpertemperatur" -> "Temperatur ${if (v > 0) "steigt" else "sinkt"}"; else -> "Atmung ${if (v > 0) "schneller" else "langsamer"}" }
        } + "."
        Pattern(s, eps.size, avg, text)
    }

    data class Warning(val symptom: String, val similarity: Int, val text: String)
    /** Ähnelt dein heutiges Muster dem vor einer früheren Beschwerde? */
    fun warning(d: AppData): Warning? {
        // Wer die Beschwerde schon eingetragen hat, braucht keine Vorwarnung mehr davor
        val current = (0L..3L).flatMap { d.symptoms[dateMinus(today(), it)].orEmpty() }.toSet()
        val now = zs(d, today())
        if (now.values.none { abs(it) >= 1.2 }) return null
        val best = patterns(d).filter { it.symptom !in current }.mapNotNull { p ->
            val keys = p.signals.keys.filter { it in now && abs(p.signals[it]!!) >= 0.5 }
            if (keys.size < 2) return@mapNotNull null
            val dot = keys.sumOf { now[it]!! * p.signals[it]!! }
            val na = sqrt(keys.sumOf { now[it]!! * now[it]!! }); val nb = sqrt(keys.sumOf { p.signals[it]!! * p.signals[it]!! })
            val cos = if (na * nb > 0) dot / (na * nb) else 0.0
            if (cos < 0.75) null else Warning(p.symptom, (cos * 100).roundToInt(), "Deine Werte ähneln dem Muster vor deinen letzten ${p.n} Episoden „${p.symptom}“. Gönn dir heute Ruhe, trink viel und schlaf früh.")
        }.maxByOrNull { it.similarity }
        return best
    }
}

/** Jetlag: erkennt Zeitzonenwechsel und plant die Umstellung (wie Whoop). */
object Jetlag {
    fun offsetH(zone: String): Double = try { ZoneId.of(zone).rules.getOffset(java.time.Instant.now()).totalSeconds / 3600.0 } catch (e: Exception) { 0.0 }

    /** Beim Abgleich aufrufen: speichert die Zone und legt bei einem Wechsel ab 2 Stunden eine Reise an. */
    fun check(store: Store): Trip? {
        val now = ZoneId.systemDefault().id
        val d = store.value
        if (d.settings.lastZone.isBlank()) { store.update { it.copy(settings = it.settings.copy(lastZone = now)) }; return null }
        if (d.settings.lastZone == now) return null
        val delta = offsetH(now) - offsetH(d.settings.lastZone)
        val trip = if (abs(delta) >= 2) Trip(today(), d.settings.lastZone, now, delta) else null
        store.update { it.copy(settings = it.settings.copy(lastZone = now), trip = trip ?: it.trip) }
        return trip
    }

    fun daysNeeded(t: Trip) = kotlin.math.ceil(abs(t.deltaH) / (if (t.deltaH > 0) 1.0 else 1.5)).toInt()

    data class DayPlan(val day: Int, val residual: Double, val bed: String, val wake: String, val light: String, val avoid: String, val caffeine: String, val training: String)
    fun plan(d: AppData, t: Trip): List<DayPlan> {
        val (wake, bed) = Rhythm.wakeBed(d)
        val east = t.deltaH > 0
        val rate = if (east) 1.0 else 1.5
        val pre = if (t.planned) 2 else 0
        return (-pre until daysNeeded(t)).map { i ->
            val residual = if (i < 0) t.deltaH else (abs(t.deltaH) - rate * i).coerceAtLeast(0.0) * if (east) 1 else -1
            // Zielzeiten in Ortszeit, schrittweise vom Körpergefühl zur neuen Zone
            val shift = if (i < 0) (if (east) -1.0 else 1.0) * (pre + i + 1) else residual * 0.5
            val b = bed + shift; val w = wake + shift
            val light = if (east) "Morgenlicht ${Insights.clock(w)}–${Insights.clock(w + 3)}" else "Abendlicht ${Insights.clock(b - 5)}–${Insights.clock(b - 2)}"
            val avoid = if (east) "Helles Licht ab ${Insights.clock(b - 4)} meiden" else "Licht vor ${Insights.clock(w + 1)} meiden"
            DayPlan(i, residual, Insights.clock(b), Insights.clock(w), light, avoid, "Koffein nur bis ${Insights.clock(w + 5)}", if (east) "Training am Vormittag" else "Training am späten Nachmittag")
        }
    }
    fun dayIndex(t: Trip) = java.time.temporal.ChronoUnit.DAYS.between(LocalDate.parse(t.date), LocalDate.now()).toInt()
    fun active(t: Trip?) = t != null && dayIndex(t) in (if (t.planned) -2 else 0) until daysNeeded(t)
}

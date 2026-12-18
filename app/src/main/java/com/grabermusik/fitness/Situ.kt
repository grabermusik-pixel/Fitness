package com.grabermusik.fitness

import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Situationen, die die Messwerte allein nicht erklären: Auftritt, Alkohol, Sauna, Krankheit, Reise, Ring nicht getragen,
 * Krafttraining, fremde Person auf der Waage. Ist die App unsicher, fragt sie nach – die Antwort steuert die Auswertung.
 */
object Situ {
    const val GIG = "Auftritt / lange Nacht"
    data class Q(val id: String, val title: String, val text: String, val options: List<Pair<String, String>>)

    fun has(a: AppData, date: String, tag: String) = a.journal[date].orEmpty().contains(tag)
    private fun tag(a: AppData, date: String, t: String) = a.copy(journal = a.journal + (date to (a.journal[date].orEmpty() + t).distinct()))
    private fun strength(w: Workout) = w.sport.contains("Kraft", true) || w.sport.contains("Gewicht", true)
    private fun dayOf(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate().toString()

    /** Stressminuten, die in die Zeit eines Auftritts fallen (Abend ab 20 Uhr und die Stunden bis 6 Uhr danach). */
    fun gigStress(a: AppData, date: String): Double {
        val d = a.days[date] ?: return 0.0
        var m = 0.0
        if (has(a, date, GIG)) m += (20..23).sumOf { d.hourStress.getOrElse(it) { 0.0 } }
        if (has(a, dateMinus(date, 1), GIG)) m += (0..5).sumOf { d.hourStress.getOrElse(it) { 0.0 } }
        return m
    }
    /** Zusätzliche Belastung für Krafttraining: der Puls allein unterschätzt es. Punkte je Minute nach deiner Einschätzung. */
    private fun strengthExtra(a: AppData, date: String): Double = a.workouts.filter { strength(it) && dayOf(it.start) == date }.sumOf { w ->
        w.durationMin * when (a.asked["kraft:${w.id}"]) { "leicht" -> 0.3; "mittel" -> 0.8; "hart" -> 1.4; else -> 0.0 } }

    /** Antworten in die Tage einrechnen. Mehrfach aufrufbar, das Ergebnis bleibt gleich. */
    fun apply(a: AppData): AppData {
        var days = a.days
        for (n in 0L..6L) { val k = dateMinus(today(), n); val d = days[k] ?: continue
            val g = gigStress(a, k).takeIf { it > 0 }; val x = strengthExtra(a, k).takeIf { it > 0 }
            if (d.stressGigMin != g || d.trimpExtra != x) days = days + (k to d.copy(stressGigMin = g, trimpExtra = x)) }
        val z = if (a.zone.isEmpty()) ZoneId.systemDefault().id else a.zone
        return if (days === a.days && z == a.zone) a else a.copy(days = days, zone = z)
    }

    /** Offene Rückfragen, wichtigste zuerst. */
    fun open(a: AppData): List<Q> {
        val out = mutableListOf<Q>(); val t = today(); val y = dateMinus(t, 1); val now = LocalTime.now().hour
        val td = a.day(t); val yd = a.day(y)
        // Kein Schlaf und kein Hinweis auf eine durchgemachte Nacht: Ring nicht getragen?
        if (now >= 11 && td.sleepMin == null && td.oSleepMin == null && t !in a.noSleep)
            out += Q("schlaf:$t", "Kein Schlaf von letzter Nacht", "Vom Ring ist nichts angekommen. Was war los?", listOf("Ring nicht getragen" to "ringlos", "Nicht geschlafen" to "wach", "Kommt noch" to "spaeter"))
        // Auffällige Werte: gab es einen harmlosen Grund?
        if (Scores.monitor(a, t).level >= 1 && listOf("Alkohol", "Sauna", "Krank").none { has(a, y, it) || has(a, t, it) })
            out += Q("grund:$t", "Deine Werte sind heute auffällig", "Ruhepuls, HRV oder Temperatur weichen ab. Gab es gestern einen Grund dafür?", listOf("Alkohol" to "alkohol", "Sauna / heißes Bad" to "sauna", "Ich bin krank" to "krank", "Nichts davon" to "nein"))
        // Langer erhöhter Puls am Abend bei wenig Bewegung: Auftritt oder Stress?
        val hrs = (20..23).map { yd.hourStress.getOrElse(it) { 0.0 } } + (0..5).map { td.hourStress.getOrElse(it) { 0.0 } }
        if (hrs.count { it >= 20 } >= 3 && !has(a, y, GIG))
            out += Q("gig:$y", "Gestern Abend: Auftritt?", "Dein Puls war über ${hrs.count { it >= 20 }} Stunden erhöht, zusammen ${hrs.sum().roundToInt()} Minuten. Bei einem Auftritt zählt das nicht als Stress.", listOf("Ja, Auftritt" to "ja", "Nein" to "nein"))
        // Krafttraining: der Puls sagt wenig über die Anstrengung
        a.workouts.filter { strength(it) && dayOf(it.start).let { k -> k == t || k == y } }.forEach { w ->
            out += Q("kraft:${w.id}", "Wie anstrengend war das Krafttraining?", "${w.durationMin.roundToInt()} Minuten. Beim Krafttraining unterschätzt der Puls die Belastung – deine Einschätzung gleicht das aus.", listOf("Leicht" to "leicht", "Mittel" to "mittel", "Hart" to "hart")) }
        // Zeitzone gewechselt
        val zone = ZoneId.systemDefault().id
        if (a.zone.isNotEmpty() && a.zone != zone)
            out += Q("zone:$zone", "Neue Zeitzone erkannt", "Dein Handy läuft jetzt in einer anderen Zeitzone. Auf Reisen bewerte ich Schlafzeiten ein paar Tage lang nicht.", listOf("Ja, ich bin auf Reise" to "ja", "Nein" to "nein"))
        // Gewichtssprung: warst das du?
        for (k in listOf(t, y)) { val w = a.days[k]?.weight ?: continue
            if (k in a.weightIgnore) continue
            val prev = (1L..30L).mapNotNull { n -> dateMinus(k, n).let { p -> a.days[p]?.weight?.takeIf { p !in a.weightIgnore } } }.take(5)
            if (prev.size < 3) continue
            val med = prev.sorted()[prev.size / 2]
            if (abs(w - med) >= maxOf(3.0, med * 0.04))
                out += Q("gewicht:$k", "Gewicht ${String.format(java.util.Locale.GERMANY, "%.1f", w)} kg – warst das du?", "Das weicht stark von deinen letzten Messungen ab (zuletzt etwa ${String.format(java.util.Locale.GERMANY, "%.1f", med)} kg).", listOf("Ja, das bin ich" to "ja", "Nein, jemand anderes" to "nein")) }
        return out.filter { it.id !in a.asked }
    }

    /** Antwort speichern und die Auswertung entsprechend anpassen. „skip“ heißt weggeklickt. */
    fun answer(a0: AppData, id: String, ans: String): AppData {
        var a = a0.copy(asked = (a0.asked + (id to ans)).toList().takeLast(200).toMap())
        val key = id.substringAfter(':'); val t = today(); val y = dateMinus(t, 1)
        when (id.substringBefore(':')) {
            "gig" -> if (ans == "ja") a = tag(a, key, GIG)
            "grund" -> when (ans) { "alkohol" -> a = tag(a, y, "Alkohol"); "sauna" -> a = tag(a, y, "Sauna"); "krank" -> a = tag(a, t, "Krank") }
            "schlaf" -> if (ans == "wach") a = a.copy(noSleep = (a.noSleep - "!$key" + key).distinct().takeLast(60))
            "zone" -> { a = a.copy(zone = ZoneId.systemDefault().id); if (ans == "ja") a = tag(a, t, "Reise") }
            "gewicht" -> if (ans == "nein") a = a.copy(weightIgnore = (a.weightIgnore + key).distinct().takeLast(60))
        }
        return Scores.recomputeRecent(apply(a), 3)
    }

    /** Auf Reise (und zwei Tage danach) oder nach einem Auftritt sagt die Uhrzeit des Schlafs nichts über seine Qualität. */
    fun timingOff(a: AppData, date: String): String? = when {
        has(a, dateMinus(date, 1), GIG) -> "nach Auftritt nicht gewertet"
        (0L..2L).any { has(a, dateMinus(date, it), "Reise") } -> "auf Reise nicht gewertet"
        else -> null
    }
    /** Tage, die nicht in deine Normalwerte gehören: krank gemeldet oder deutlich erhöhte Temperatur. */
    fun sickDay(a: AppData, date: String) = has(a, date, "Krank") || (a.days[date]?.tempDev ?: 0.0) >= 0.6
}

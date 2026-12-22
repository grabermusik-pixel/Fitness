package com.grabermusik.fitness

import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Lernt aus deinen Nächten (Einschlaf- und Aufwachzeit von Oura bzw. der Uhr):
 * - deine besten Einschlafzeiten und die für dich optimale Schlafdauer (Kernel-Glättung über alle Nächte),
 * - deine üblichen Aufstehzeiten je Wochentag,
 * - was deinen Schlaf verbessert oder verschlechtert,
 * und empfiehlt daraus die Schlafenszeit für heute Nacht.
 */
object SleepLearn {
    data class Night(val date: String, val bed: Double, val wake: Double, val dur: Double, val score: Double?, val form: Double?, val deep: Double?, val rem: Double?, val lat: Double?)

    fun nights(d0: AppData, days: Long = 90): List<Night> {
        val d = Situ.stored(d0)
        val e = Eff(d.settings, d)
        return (0L until days).mapNotNull { n ->
            val x = d.day(dateMinus(today(), n))
            val bed = Situ.bed(x) ?: return@mapNotNull null; val wake = x.wakeH ?: return@mapNotNull null
            val dur = e.sleep(x) ?: return@mapNotNull null
            if (dur < 180) return@mapNotNull null
            Night(x.date, bed, wake, dur, x.sleepScore?.toDouble(), x.form?.toDouble(), e.deep(x), e.rem(x), e.latency(x))
        }
    }
    /** Wie gut war die Nacht: Schlafwert und Tagesform danach, gleich gewichtet. */
    private fun quality(n: Night) = listOfNotNull(n.score, n.form).takeIf { it.isNotEmpty() }?.average()

    data class Curve(val xs: List<Double>, val ys: List<Double?>, val best: Double?, val bestY: Double?)
    /** Geglättete Qualität über einer Größe (Einschlafzeit oder Dauer). */
    private fun curve(ns: List<Night>, x: (Night) -> Double, from: Double, to: Double, step: Double, bw: Double): Curve {
        val pts = ns.mapNotNull { n -> quality(n)?.let { x(n) to it } }
        val mean = pts.map { it.second }.average()
        val xs = generateSequence(from) { it + step }.takeWhile { it <= to + 1e-9 }.toList()
        val ys = xs.map { c ->
            var ws = 0.0; var s = 0.0
            pts.forEach { (xx, y) -> val w = exp(-((xx - c) * (xx - c)) / (2 * bw * bw)); ws += w; s += w * y }
            if (ws < 1.5) null else (s + 2 * mean) / (ws + 2)   // Schrumpfung zum Mittel bei wenig Daten
        }
        // Unterscheiden sich die Nächte kaum, gibt es keine „beste“ Zeit – eine zu nennen wäre geraten
        val seen = ys.filterNotNull(); val clear = seen.isNotEmpty() && seen.max() - seen.min() >= 2
        val bi = if (clear) ys.indices.filter { ys[it] != null }.maxByOrNull { ys[it]!! } else null
        return Curve(xs, ys, bi?.let { xs[it] }, bi?.let { ys[it] })
    }
    fun bedCurve(d: AppData) = curve(nights(d), { it.bed }, 21.0, 26.0, 0.25, 0.5)
    fun durCurve(d: AppData) = curve(nights(d), { it.dur / 60 }, 5.5, 9.5, 0.25, 0.4)

    /** Übliche Aufstehzeit für einen Wochentag (Median), sonst Werktag/Wochenende, sonst alle. */
    fun usualWake(d: AppData, day: LocalDate): Double? {
        val ns = nights(d, 56)
        fun med(l: List<Double>) = l.sorted().let { if (it.isEmpty()) null else it[it.size / 2] }
        val we = day.dayOfWeek.value >= 6
        return med(ns.filter { LocalDate.parse(it.date).dayOfWeek == day.dayOfWeek }.map { it.wake }).takeIf { ns.count { LocalDate.parse(it.date).dayOfWeek == day.dayOfWeek } >= 2 }
            ?: med(ns.filter { (LocalDate.parse(it.date).dayOfWeek.value >= 6) == we }.map { it.wake })
            ?: med(ns.map { it.wake })
    }

    data class Plan(val from: Double, val to: Double, val wake: Double, val need: Double, val debt: Double, val learnedBed: Double?, val learnedDur: Double?, val nights: Int, val reason: String)
    /** Empfehlung für heute Nacht. */
    fun tonight(d0: AppData): Plan? {
        val d = Situ.stored(d0)
        val ns = nights(d)
        if (ns.size < 3) return null
        // Nach Mitternacht und noch nicht geschlafen: es geht um das Aufstehen heute früh, nicht um morgen
        val td = d.day(today()); val slept = (td.sleepMin ?: td.oSleepMin) != null && !Situ.nightPending(d, today())
        val tomorrow = if (java.time.LocalTime.now().hour < 4 && !slept) LocalDate.now() else LocalDate.now().plusDays(1)
        val wake = usualWake(d, tomorrow) ?: return null
        val goal = Daily.base(d, "Schlaf")
        val dc = durCurve(d)
        val learnedDur = if (ns.count { quality(it) != null } >= 10) dc.best?.times(60) else null
        // Gelernter Bedarf nur in vernünftigen Grenzen (6,5–8,5 Std.) – lange Erholungsnächte treiben ihn sonst zu hoch
        val baseNeed = (learnedDur ?: goal).coerceIn(390.0, 510.0)
        val e = Eff(d.settings, d)
        // Dasselbe Schlafdefizit wie auf der Seite Vitalwerte; pro Nacht wird höchstens ein Drittel nachgeholt
        val debt = Daily.sleepDebt(d0)?.second ?: 0.0; val extra = (debt / 3).coerceAtMost(45.0)
        val need = baseNeed + extra
        val lat = ns.mapNotNull { it.lat }.takeIf { it.isNotEmpty() }?.average() ?: 15.0
        val awake = ns.map { n -> val inBed = ((n.wake + 24 - n.bed) % 24) * 60; (inBed - n.dur).coerceIn(0.0, 90.0) }.average().coerceAtMost(60.0)
        // Zeit fürs Licht-aus: Aufstehen minus Schlafbedarf minus Einschlaf- und Wachzeit
        val byWake = wake + 24 - (need + lat + awake * 0.7) / 60
        val bc = bedCurve(d)
        val learnedBed = if (ns.count { quality(it) != null } >= 10) bc.best else null
        // Gelernte beste Einschlafzeit zählt mit, aber nur so weit, dass die Aufstehzeit erreichbar bleibt
        val usualBed = ns.take(21).map { it.bed }.sorted().let { it[it.size / 2] }
        val lb = learnedBed?.takeIf { abs(it - usualBed) <= 1.5 }
        val raw = if (lb != null && lb < byWake) (byWake * 0.6 + lb * 0.4) else byWake
        // Nie mehr als 90 Minuten vor deiner üblichen Zeit und nie vor 21 Uhr – sonst ist der Plan nicht lebbar
        val lo = maxOf(21.0, usualBed - 1.5)
        val target = raw.coerceIn(minOf(lo, 27.0), minOf(28.0, maxOf(lo, usualBed + 1.0)))
        val dayName = tomorrow.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.GERMANY)
        val reason = buildString {
            append("Am $dayName stehst du gewöhnlich um ${Insights.clock(wake)} auf. ")
            append(if (learnedDur != null) "Am besten erholst du dich bei ${hm(learnedDur)} Std. Schlaf. " else "Dein Schlafziel sind ${hm(goal)} Std. ")
            if (debt >= 30) append("Dir fehlen gerade ${dur(debt)} Schlaf, heute kannst du ${extra.roundToInt()} min davon nachholen. ")
            if (learnedBed != null) append(if (abs(learnedBed - target) <= 0.75) "Deine besten Nächte beginnen um ${Insights.clock(learnedBed)}."
                else if (learnedBed > target) "Deine besten Nächte beginnen sonst um ${Insights.clock(learnedBed)}, dafür reicht die Zeit bis zum Aufstehen heute nicht." else "")
        }
        // Mit Oura-Verbindung: Ouras ideale Schlafenszeit übernehmen
        val ob = listOf(d.day(today()), d.day(dateMinus(today(), 1))).firstOrNull { it.oBedFrom != null && it.oBedTo != null }
        if (ob != null) return ob.oBedFrom!!.let { if (it < 12) it + 24 else it }.let { f -> val e2 = ob.oBedTo!!.let { if (it < 12) it + 24 else it }; f to maxOf(e2, f) }.let { (f, e2) -> Plan(f, e2, wake, need, debt, learnedBed, learnedDur, ns.size, "Ideale Schlafenszeit laut Oura.") }
        return Plan(target - 0.25, target + 0.25, wake, need, debt, learnedBed, learnedDur, ns.size, reason.trim())
    }

    // ---------------- Erkenntnisse mit Vorschlägen
    data class Finding(val title: String, val text: String, val tip: String?, val strength: Double)
    fun findings(d: AppData): List<Finding> {
        val ns = nights(d)
        if (ns.size < 7) return emptyList()
        val out = mutableListOf<Finding>()
        fun cmp(name: String, a: List<Night>, b: List<Night>, f: (Night) -> Double?, unit: String, tipBad: String?, labelA: String, labelB: String) {
            val x = a.mapNotNull(f); val y = b.mapNotNull(f)
            if (x.size < 3 || y.size < 3) return
            val diff = x.average() - y.average()
            if (abs(diff) < (if (unit == "Punkte") 3.0 else 5.0)) return
            out += Finding(name, "$labelA: ${if (diff >= 0) "+" else "−"}${abs(diff).roundToInt()} $unit gegenüber $labelB (${x.size} zu ${y.size} Nächte).", if (diff < 0) tipBad else null, abs(diff))
        }
        // Konsistenz
        val beds = ns.map { it.bed }; val mb = beds.average(); val sd = sqrt(beds.sumOf { (it - mb) * (it - mb) } / beds.size)
        val regular = ns.filter { abs(it.bed - mb) <= 0.5 }; val irregular = ns.filter { abs(it.bed - mb) > 1.0 }
        cmp("Regelmäßigkeit", irregular, regular, { it.score }, "Punkte", "Geh jeden Abend etwa zur gleichen Zeit ins Bett – auch am Wochenende.", "Nächte mit über 1 Std. Abweichung", "regelmäßigen Nächten")
        out += Finding("Schlafrhythmus", "Deine Einschlafzeit schwankt um ±${(sd * 60).roundToInt()} min.", if (sd > 0.75) "Ziel: weniger als ±30 Minuten. Das stabilisiert HRV und Tiefschlaf." else null, if (sd > 0.75) 6.0 else 1.0)
        // Sozialer Jetlag
        val wkMid = ns.filter { LocalDate.parse(it.date).dayOfWeek.value in 1..5 }.map { (it.bed + it.wake + 24) / 2 }
        val weMid = ns.filter { LocalDate.parse(it.date).dayOfWeek.value >= 6 }.map { (it.bed + it.wake + 24) / 2 }
        if (wkMid.size >= 3 && weMid.size >= 2) {
            val j = weMid.average() - wkMid.average()
            if (abs(j) >= 0.75) out += Finding("Wochenend-Jetlag", "Am Wochenende verschiebt sich deine Schlafmitte um ${hm(abs(j) * 60)} Std.", "Halte den Unterschied unter einer Stunde – sonst fühlt sich der Montag wie ein Flug an.", abs(j) * 5)
        }
        // Späte Nacht
        cmp("Nach Mitternacht", ns.filter { it.bed >= 24.5 }, ns.filter { it.bed < 24 }, { it.score }, "Punkte", "Wenn möglich vor Mitternacht einschlafen.", "Einschlafen nach 0:30", "vor Mitternacht")
        // Training am Abend
        val lateW = ns.filter { n -> d.workouts.any { w -> val end = java.time.Instant.ofEpochMilli(w.start + (w.durationMin * 60000).toLong()).atZone(java.time.ZoneId.systemDefault()); val night = LocalDate.parse(n.date).minusDays(1); end.toLocalDate() == night && end.hour + end.minute / 60.0 > n.bed - 24 + 24 - 3 } }
        cmp("Spätes Training", lateW, ns - lateW.toSet(), { it.score }, "Punkte", "Intensives Training mindestens 3 Stunden vor dem Schlafen beenden.", "Training in den 3 Std. vor dem Schlaf", "ohne")
        // Belastung des Vortags auf Tiefschlaf
        val withStrain = ns.mapNotNull { n -> Insights.strain(d.day(dateMinus(n.date, 1)).trimpAll)?.let { n to it } }
        if (withStrain.size >= 8) {
            val med = withStrain.map { it.second }.sorted()[withStrain.size / 2]
            cmp("Bewegung und Tiefschlaf", withStrain.filter { it.second > med }.map { it.first }, withStrain.filter { it.second <= med }.map { it.first }, { it.deep }, "min", null, "Aktive Tage", "ruhige Tage")
        }
        // Tagebuch
        listOf("Alkohol", "Koffein nach 14 Uhr", "Spät gegessen", "Bildschirm im Bett", "Auftritt / lange Nacht", "Stress bei der Arbeit", "Sauna", "Meditation").forEach { h ->
            val yes = ns.filter { n -> d.journal[dateMinus(n.date, 1)]?.contains(h) == true }
            val no = ns.filter { n -> d.journal[dateMinus(n.date, 1)]?.let { h !in it } == true }
            cmp(h, yes, no, { it.score }, "Punkte", when (h) {
                "Alkohol" -> "Wenn Alkohol, dann früh am Abend und mit Wasser – oder ganz weglassen."
                "Koffein nach 14 Uhr" -> "Kaffee nur bis zum frühen Nachmittag."
                "Spät gegessen" -> "Letzte große Mahlzeit 3 Stunden vor dem Schlafen."
                "Bildschirm im Bett" -> "Handy 30 Minuten vor dem Schlafen weglegen."
                "Auftritt / lange Nacht" -> "Nach langen Nächten den Folgetag als Erholungstag planen und mittags 20 Minuten ruhen."
                else -> null
            }, "Mit „$h“", "ohne")
        }
        // Dauer und Einschlafzeit aus den Kurven
        if (ns.count { quality(it) != null } >= 10) {
            durCurve(d).best?.let { out += Finding("Deine optimale Schlafdauer", "Am erholtesten bist du nach etwa ${hm(it * 60)} Std. Schlaf.", null, 4.0) }
            bedCurve(d).best?.let { out += Finding("Deine beste Einschlafzeit", "Deine besten Nächte beginnen um ${Insights.clock(it)}.", null, 4.0) }
        }
        val lat = ns.mapNotNull { it.lat }
        if (lat.size >= 5 && lat.average() > 25) out += Finding("Einschlafen dauert lange", "Im Schnitt ${lat.average().roundToInt()} min.", "Erst ins Bett, wenn du müde bist; abends gedimmtes Licht und kühles Schlafzimmer (etwa 18 °C).", 3.0)
        return out.sortedByDescending { it.strength }
    }
}

package com.grabermusik.fitness

import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.roundToInt

/** Lernt deinen Tagesrhythmus: wann du dich bewegst, wann du lange sitzt, getrennt nach Werktag und Wochenende. */
object Rhythm {
    private fun weekend(date: String) = LocalDate.parse(date).dayOfWeek.value >= 6
    private fun hist(d: AppData, days: Long = 28) = (1L..days).map { d.day(dateMinus(today(), it)) }.filter { it.hourSteps.size == 24 && (it.steps ?: 0) > 500 }

    /** Durchschnittliche Schritte je Stunde; neuere Tage zählen stärker (exponentiell gewichtet). */
    fun profile(d: AppData, weekendDays: Boolean? = null, dow: Int? = null): DoubleArray? {
        val h = hist(d).withIndex().filter { (_, x) -> (weekendDays == null || weekend(x.date) == weekendDays) && (dow == null || LocalDate.parse(x.date).dayOfWeek.value == dow) }
        if (h.size < (if (dow != null) 2 else 4)) return null
        val out = DoubleArray(24); var wsum = 0.0
        h.forEach { (i, x) -> val w = Math.pow(0.95, i.toDouble()); wsum += w; x.hourSteps.forEachIndexed { hh, v -> out[hh] += v * w } }
        for (i in 0 until 24) out[i] /= wsum
        return out
    }
    fun profileFor(d: AppData, date: String = today()) = profile(d, dow = LocalDate.parse(date).dayOfWeek.value) ?: profile(d, weekend(date)) ?: profile(d)

    /** Üblicher Stand bis jetzt, nach deinem Rhythmus. */
    fun expectedNow(d: AppData): Double? {
        val p = profileFor(d) ?: return null
        val now = LocalTime.now()
        return (0 until now.hour).sumOf { p[it] } + p[now.hour] * now.minute / 60.0
    }

    /** Übliche Wach- und Schlafzeit aus deinen Nächten. */
    fun wakeBed(d: AppData): Pair<Double, Double> {
        val s = Situ.stored(d); val ds = (0L..20L).map { s.day(dateMinus(today(), it)) }.filterNot { Situ.nightPending(s, it.date) }
        val w = ds.mapNotNull { it.wakeH }.sorted(); val b = ds.mapNotNull { Situ.bed(it) }.sorted()
        return (w.getOrNull(w.size / 2) ?: 7.0) to (b.getOrNull(b.size / 2) ?: 23.0)
    }

    data class Block(val from: Int, val to: Int, val avg: Double)
    /** Längste ruhige Phase im wachen Tag (Stunden mit wenig Bewegung). */
    fun sitting(p: DoubleArray, wake: Double, bed: Double): Block? {
        val a = (wake.toInt() + 1).coerceIn(5, 12); val z = (bed.toInt() - 1).coerceIn(17, 23)
        var best: Block? = null; var s = -1
        for (h in a..z) {
            val low = h < z && p[h] < 250
            if (low && s < 0) s = h
            if ((!low || h == z) && s >= 0) {
                val e = if (low) h + 1 else h
                if (e - s >= 2 && (best == null || e - s > best.to - best.from)) best = Block(s, e, (s until e).map { p[it] }.average())
                s = -1
            }
        }
        return best
    }

    fun peak(p: DoubleArray): Pair<Int, Int> { // aktivste 2 Stunden
        val i = (0 until 23).maxBy { p[it] + p[it + 1] }
        return i to i + 2
    }

    data class Insight(val title: String, val text: String)
    fun insights(d: AppData): List<Insight> {
        val all = profile(d) ?: return emptyList()
        val out = mutableListOf<Insight>()
        val (wake, bed) = wakeBed(d)
        val wd = profile(d, false); val we = profile(d, true)
        wd?.let { p -> val (a, b) = peak(p); out += Insight("Aktivste Zeit unter der Woche", "$a–$b Uhr, im Schnitt ${(p[a] + p[a + 1]).roundToInt().de()} Schritte") }
        we?.let { p -> val (a, b) = peak(p); out += Insight("Aktivste Zeit am Wochenende", "$a–$b Uhr") }
        (wd ?: all).let { p -> sitting(p, wake, bed)?.let { out += Insight("Längste ruhige Phase", "${it.from}–${it.to} Uhr mit nur ${it.avg.roundToInt()} Schritten pro Stunde – hier wirkt eine Bewegungspause am meisten.") } }
        if (wd != null && we != null) {
            val a = wd.sum(); val b = we.sum()
            out += Insight("Werktag gegen Wochenende", if (b > a * 1.1) "Am Wochenende ${((b / a - 1) * 100).roundToInt()} % mehr Bewegung." else if (a > b * 1.1) "Unter der Woche ${((a / b - 1) * 100).roundToInt()} % mehr Bewegung." else "Etwa gleich viel Bewegung.")
        }
        val dows = (1..7).mapNotNull { dw -> profile(d, dow = dw)?.let { dw to it.sum() } }
        if (dows.size >= 5) {
            val best = dows.maxBy { it.second }; val worst = dows.minBy { it.second }
            fun n(x: Int) = java.time.DayOfWeek.of(x).getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.GERMANY)
            out += Insight("Wochentage", "${n(best.first)} ist dein aktivster Tag (${best.second.roundToInt().de()}), ${n(worst.first)} der ruhigste (${worst.second.roundToInt().de()}).")
        }
        val half = all.withIndex().let { l -> var c = 0.0; val tot = all.sum(); l.first { (_, v) -> c += v; c >= tot / 2 }.index }
        out += Insight("Chronotyp", "Die Hälfte deiner Schritte hast du im Schnitt bis $half Uhr gemacht. Du stehst gewöhnlich um ${Insights.clock(wake)} auf und schläfst um ${Insights.clock(bed)} ein.")
        return out
    }

    /** Erfolgsquote von Hinweisen je Tageszeit. */
    fun nudgeHourRate(d: AppData, hour: Int): Pair<Double, Int> {
        val l = d.nudges.filter { it.hit != null && java.time.Instant.ofEpochMilli(it.time).atZone(java.time.ZoneId.systemDefault()).hour in (hour - 1)..(hour + 1) }
        return (l.count { it.hit == true } + 1.0) / (l.size + 2.0) to l.size
    }
}

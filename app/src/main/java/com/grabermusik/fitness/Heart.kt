package com.grabermusik.fitness

import kotlin.math.roundToInt

/** Herz-Gesundheitswert nach dem Vorbild von Samsung (Gefäßbelastung, Heart Health Score). */
object Heart {
    data class Part(val name: String, val value: String, val score: Int, val weight: Int, val tip: String?)
    data class Result(val score: Int, val label: String, val parts: List<Part>, val dip: Double?)

    private fun lin(v: Double, pts: List<Pair<Double, Double>>): Double {
        if (v <= pts.first().first) return pts.first().second
        if (v >= pts.last().first) return pts.last().second
        for (i in 0 until pts.size - 1) { val (x0, y0) = pts[i]; val (x1, y1) = pts[i + 1]; if (v in x0..x1) return y0 + (y1 - y0) * (v - x0) / (x1 - x0) }
        return pts.last().second
    }

    fun compute(d: AppData): Result? {
        val e = Eff(d.settings, d)
        fun avg(n: Long, f: (Day) -> Double?) = (0L until n).mapNotNull { f(d.day(dateMinus(today(), it))) }.takeIf { it.size >= 3 }?.average()
        val parts = mutableListOf<Part>()
        val day = avg(14) { it.hrDay }; val night = avg(14) { it.hrNight }
        var dip: Double? = null
        if (day != null && night != null && day > 0) {
            dip = (day - night) / day * 100
            parts += Part("Nächtliches Absinken", "${dip.roundToInt()} % (Tag ${day.roundToInt()}, Nacht ${night.roundToInt()} bpm)", lin(dip, listOf(0.0 to 10.0, 5.0 to 40.0, 10.0 to 75.0, 15.0 to 100.0)).roundToInt(), 20,
                if (dip < 10) "Dein Puls sinkt nachts wenig ab. Späte Mahlzeiten, Alkohol und spätes Training vermeiden hilft." else null)
        }
        avg(30) { e.rhr(it) }?.let { r -> parts += Part("Ruhepuls", "${r.roundToInt()} bpm", lin(r, listOf(50.0 to 100.0, 60.0 to 85.0, 70.0 to 60.0, 80.0 to 30.0, 90.0 to 10.0)).roundToInt(), 20,
            if (r > 65) "Regelmäßige lockere Ausdauer senkt den Ruhepuls über Wochen." else null) }
        val age = Insights.age(d.settings) ?: 35
        avg(30) { e.hrv(it) }?.let { h -> val norm = (62 - 0.7 * (age - 20)).coerceAtLeast(18.0); parts += Part("HRV", "${h.roundToInt()} ms · üblich ${norm.roundToInt()}", (70 + (h / norm - 1) * 60).coerceIn(10.0, 100.0).roundToInt(), 15,
            if (h < norm * 0.85) "Schlaf, weniger Alkohol und Stressabbau heben die HRV." else null) }
        Insights.status(d).vo2?.let { v -> val norm = (if (d.settings.sex == "Weiblich") 43.0 else 50.0) - 0.35 * (age - 20); parts += Part("VO₂max", "${v.de(1)} · üblich ${norm.de(0)}", (70 + (v - norm) * 4).coerceIn(10.0, 100.0).roundToInt(), 20,
            if (v < norm) "Zwei Einheiten pro Woche mit Intervallen verbessern die VO₂max am schnellsten." else null) }
        val bp = (0L..89L).firstNotNullOfOrNull { n -> d.day(dateMinus(today(), n)).bpSys } ?: d.labs.filter { it.key == "Blutdruck" }.maxByOrNull { it.date }?.value
        bp?.let { parts += Part("Blutdruck", "${it.roundToInt()} systolisch", lin(it, listOf(115.0 to 100.0, 120.0 to 95.0, 130.0 to 75.0, 140.0 to 45.0, 160.0 to 15.0)).roundToInt(), 15,
            if (it >= 130) "Mehr Bewegung, weniger Salz und Alkohol; bei dauerhaft über 140 ärztlich abklären." else null) }
        val body = Body.latest(d, 90)
        val vf = body["Viszerales Fett"]?.second; val bf = body["Körperfett"]?.second
        if (vf != null) parts += Part("Viszerales Fett", vf.de(1), lin(vf, listOf(5.0 to 100.0, 9.9 to 85.0, 12.0 to 55.0, 15.0 to 30.0)).roundToInt(), 10, if (vf >= 10) "Bauchfett belastet Herz und Gefäße – Ausdauer in Zone 2 hilft gezielt." else null)
        else if (bf != null) parts += Part("Körperfett", "${bf.de(1)} %", lin(bf, if (d.settings.sex == "Weiblich") listOf(24.0 to 100.0, 31.0 to 75.0, 38.0 to 35.0) else listOf(15.0 to 100.0, 21.0 to 75.0, 28.0 to 35.0)).roundToInt(), 10, null)
        val zMin = (0L..27L).sumOf { val z = d.day(dateMinus(today(), it)).zoneMin; if (z.size == 5) z[1] + z[2] + z[3] + z[4] else 0.0 } / 4
        if ((0L..27L).any { d.day(dateMinus(today(), it)).zoneMin.size == 5 }) parts += Part("Ausdauer pro Woche", "${zMin.roundToInt()} min ab Zone 2", lin(zMin, listOf(0.0 to 20.0, 75.0 to 60.0, 150.0 to 100.0)).roundToInt(), 10,
            if (zMin < 150) "Ziel der WHO: 150 Minuten moderate Bewegung pro Woche." else null)
        if (parts.size < 3) return null
        val score = (parts.sumOf { it.score * it.weight }.toDouble() / parts.sumOf { it.weight }).roundToInt()
        val label = when { score >= 85 -> "Ausgezeichnet"; score >= 70 -> "Gut"; score >= 50 -> "Ausbaufähig"; else -> "Achtung" }
        return Result(score, label, parts.sortedBy { it.score }, dip)
    }
}

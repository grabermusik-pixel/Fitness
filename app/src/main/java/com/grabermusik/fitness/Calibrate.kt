package com.grabermusik.fitness

import kotlin.math.abs

/**
 * Selbst-Kalibrierung: Sobald Ouras eigene Werte aus dem Export vorliegen, lernt die App eine Korrektur
 * (Gerade durch die Punkte „eigener Wert → Oura-Wert“), damit Tagesform und Schlafwert Ouras Skala treffen.
 */
object Calibrate {
    data class Info(val n: Int, val before: Double, val after: Double)
    fun info(s: Settings, key: String): Info? = s.calib[key]?.takeIf { it.size >= 5 }?.let { Info(it[2].toInt(), it[3], it[4]) }

    fun fit(d: AppData): AppData {
        val pairsF = mutableListOf<Pair<Double, Double>>(); val pairsS = mutableListOf<Pair<Double, Double>>()
        (0L..180L).forEach { n ->
            val k = dateMinus(today(), n); val day = d.days[k] ?: return@forEach
            if (day.ouraReadiness == null && day.ouraSleep == null) return@forEach
            val r = Scores.compute(d, k, raw = true)
            if (day.ouraReadiness != null && r.form != null) pairsF += r.form.toDouble() to day.ouraReadiness.toDouble()
            if (day.ouraSleep != null && r.sleep != null) pairsS += r.sleep.toDouble() to day.ouraSleep.toDouble()
        }
        val calib = d.settings.calib.toMutableMap()
        listOf("form" to pairsF, "sleep" to pairsS).forEach { (key, p) ->
            if (p.size < 14) return@forEach
            val mx = p.map { it.first }.average(); val my = p.map { it.second }.average()
            val vx = p.sumOf { (it.first - mx) * (it.first - mx) }
            // Steigung begrenzen, damit wenige Ausreißer die Skala nicht verzerren
            val b = (if (vx > 1e-6) p.sumOf { (it.first - mx) * (it.second - my) } / vx else 1.0).coerceIn(0.5, 1.5)
            val a = my - b * mx
            val before = p.map { abs(it.first - it.second) }.average()
            val after = p.map { abs(a + b * it.first - it.second) }.average()
            if (after < before) calib[key] = listOf(a, b, p.size.toDouble(), before, after)
        }
        return if (calib == d.settings.calib) d else Scores.recomputeAll(d.copy(settings = d.settings.copy(calib = calib)))
    }
}

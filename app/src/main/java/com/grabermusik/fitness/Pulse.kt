package com.grabermusik.fitness

import kotlin.math.exp
import kotlin.math.roundToInt

/** Pulsverlauf eines Trainings: Kurve, Zeit in vier Zonen (wie bei Google Health), Zonenminuten und Belastung. */
object Pulse {
    val NAMES = listOf("Leicht", "Mittel", "Intensiv", "Höchstleistung")
    private val CUTS = listOf(0.4, 0.6, 0.85)   // Anteil der Herzfrequenzreserve
    data class Result(val curve: List<Int>, val step: Int, val zones: List<Double>, val limits: List<Int>, val azm: Double, val load: Double, val avg: Double, val max: Double)

    /** [samples]: Zeit in ms und Puls. null, wenn zu wenig gemessen wurde. */
    fun of(samples: List<Pair<Long, Int>>, start: Long, end: Long, rest: Double, hrMax: Double): Result? {
        val s = samples.filter { it.first in start until end && it.second in 30..230 }.sortedBy { it.first }.distinctBy { it.first }
        if (s.size < 3 || end <= start || hrMax <= rest + 20) return null
        val step = maxOf(30, ((end - start) / 1000 / 240).toInt() + 1).let { (it + 9) / 10 * 10 }
        val sum = HashMap<Int, Pair<Int, Int>>(); s.forEach { (t, v) -> val i = ((t - start) / 1000 / step).toInt(); val o = sum[i] ?: (0 to 0); sum[i] = (o.first + v) to (o.second + 1) }
        val curve = (0..((end - start - 1) / 1000 / step).toInt()).map { i -> sum[i]?.let { (it.first.toDouble() / it.second).roundToInt() } ?: 0 }
        val z = DoubleArray(4); var azm = 0.0; var load = 0.0; var hs = 0.0; var ds = 0.0
        s.forEachIndexed { i, (t, v) -> val next = if (i + 1 < s.size) s[i + 1].first else end
            val from = if (i == 0) maxOf(start, t - 300_000L) else t
            val dt = (next - from).coerceIn(0L, 300_000L) / 60_000.0; val pct = ((v - rest) / (hrMax - rest)).coerceIn(0.0, 1.2)
            z[CUTS.count { pct >= it }] += dt
            if (pct >= 0.6) azm += 2 * dt else if (pct >= 0.4) azm += dt
            if (pct > 0.3) load += dt * pct * 0.64 * exp(1.92 * pct)
            hs += v * dt; ds += dt }
        if (ds <= 0) return null
        return Result(curve, step, z.toList(), CUTS.map { (rest + it * (hrMax - rest)).roundToInt() }, azm, load, hs / ds, s.maxOf { it.second }.toDouble())
    }
    fun apply(w: Workout, r: Result) = w.copy(hr = r.curve, hrStep = r.step, zones = r.zones, zoneLim = r.limits, azm = r.azm, load = r.load, avgHr = r.avg, maxHr = r.max)
    /** Schon ausgewertete Kurve beim nächsten Abgleich behalten */
    fun keep(w: Workout, o: Workout?) = if (o == null || o.hrStep == 0 || o.durationMin != w.durationMin) w
        else w.copy(hr = o.hr, hrStep = o.hrStep, zones = o.zones, zoneLim = o.zoneLim, azm = o.azm, load = o.load, avgHr = if (o.hrStep > 0) o.avgHr else w.avgHr, maxHr = if (o.hrStep > 0) o.maxHr else w.maxHr)
}

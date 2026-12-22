package com.grabermusik.fitness

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

/** Schlaf aller Geräte zusammenführen: Überlappt eine Aufzeichnung, ist es derselbe Schlaf → Mittelwert statt Summe. */
object SleepMerge {
    /** Nachtschlaf eines Geräts */
    data class Ep(val src: String, val start: Instant, val end: Instant, val sleep: Double, val deep: Double?, val rem: Double?, val awake: Double, val inBed: Double,
                  val ups: Int, val latency: Double?, val hyp: String?)
    data class Nap(val start: Instant, val end: Instant, val min: Double)
    data class Night(val start: Instant, val end: Instant, val spanStart: Instant, val spanEnd: Instant, val sleep: Double, val deep: Double?, val rem: Double?,
                     val awake: Double, val inBed: Double, val ups: Int, val latency: Double?, val hyp: String?, val sources: List<String>)

    private fun overlaps(a1: Instant, b1: Instant, a2: Instant, b2: Instant) = a1.isBefore(b2) && a2.isBefore(b1)
    private fun avgInstant(xs: List<Instant>) = Instant.ofEpochSecond(xs.map { it.epochSecond }.average().toLong())

    /** Nächte und Tagschlaf eines Schlaftags aus allen Geräten */
    fun merge(nights: List<Ep>, naps: List<Nap>, zone: ZoneId): Pair<Night?, List<Nap>> {
        // Bezug ist die längste Aufzeichnung; überlappende Aufzeichnungen anderer Geräte sind dieselbe Nacht
        val ref = nights.maxByOrNull { Duration.between(it.start, it.end) }
        val same = if (ref == null) emptyList() else nights.filter { overlaps(it.start, it.end, ref.start, ref.end) }
        // Was nicht zur Nacht gehört und tagsüber beginnt, ist Tagschlaf
        val extra = nights.filter { it !in same && it.start.atZone(zone).hour in 9..21 }.map { Nap(it.start, it.end, it.sleep) }
        // Tagschlaf: überlappende Einträge (verschiedene Geräte) → Mittelwert; getrennte zählen einzeln
        val clusters = mutableListOf<MutableList<Nap>>()
        (naps + extra).sortedBy { it.start }.forEach { n ->
            val c = clusters.firstOrNull { cl -> cl.any { overlaps(it.start, it.end, n.start, n.end) } }
            if (c != null) c += n else clusters += mutableListOf(n)
        }
        val napList = clusters.map { cl -> Nap(avgInstant(cl.map { it.start }), avgInstant(cl.map { it.end }), cl.map { it.min }.average()) }
        if (same.isEmpty()) return null to napList
        fun avg(f: (Ep) -> Double?) = same.mapNotNull(f).takeIf { it.isNotEmpty() }?.average()
        // Hypnogramm vom Ring, sonst vom ersten Gerät mit Phasen
        val hypSrc = same.firstOrNull { it.src.contains("ouraring", true) && it.hyp != null } ?: same.firstOrNull { it.hyp != null }
        return Night(
            start = avgInstant(same.map { it.start }), end = avgInstant(same.map { it.end }),
            spanStart = same.minOf { it.start }, spanEnd = same.maxOf { it.end },
            sleep = avg { it.sleep }!!, deep = avg { it.deep }, rem = avg { it.rem }, awake = avg { it.awake }!!, inBed = avg { it.inBed }!!,
            ups = same.map { it.ups }.average().roundToInt(), latency = avg { it.latency }, hyp = hypSrc?.hyp,
            sources = same.map { it.src }.distinct()) to napList
    }
}

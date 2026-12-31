package com.grabermusik.fitness

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/** Alles, was du gemacht oder eingetragen hast, in einer Liste – neuestes zuerst. */
object Timeline {
    enum class Kind(val filter: String) { TRAINING("Training"), SCHLAF("Schlaf"), KOERPER("Körper"), TAGEBUCH("Tagebuch"), BESCHWERDEN("Tagebuch"), STIMMUNG("Tagebuch") }
    data class Entry(val date: String, val min: Int?, val kind: Kind, val title: String, val sub: String, val value: String = "", val unit: String = "", val route: String? = null)
    val FILTERS = listOf("Alles", "Training", "Schlaf", "Körper", "Tagebuch")

    private fun at(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
    private fun clock(m: Int) = "%02d:%02d".format(m / 60 % 24, m % 60)

    fun entries(d0: AppData, from: LocalDate, to: LocalDate, filter: String = "Alles"): List<Entry> {
        val d = Situ.stored(d0); val a = from.toString(); val b = to.toString(); val out = mutableListOf<Entry>()
        fun inside(k: String) = k in a..b
        d.workouts.forEach { w ->
            val t = at(w.start); val k = t.toLocalDate().toString(); if (!inside(k)) return@forEach
            val m = t.hour * 60 + t.minute
            out += Entry(k, m, Kind.TRAINING, w.sport, listOfNotNull(clock(m), "${w.durationMin.roundToInt()} min", w.distanceKm?.takeIf { it > 0.05 }?.let { "${it.de(1)} km" }, w.sets?.let { "$it Sätze" }, w.avgHr?.let { "Ø ${it.roundToInt()} bpm" }).joinToString(" · "),
                w.kcal?.takeIf { it > 0 }?.roundToInt()?.de() ?: "", if ((w.kcal ?: 0.0) > 0) "kcal" else "", "workout:${w.id}")
        }
        d.days.values.filter { inside(it.date) }.forEach { x ->
            val e = Eff(d.settings, d); val sl = e.sleep(x)
            if (sl != null && !Situ.nightPending(d, x.date)) out += Entry(x.date, x.wakeH?.let { (it * 60).roundToInt() }, Kind.SCHLAF, "Nacht", listOfNotNull(hm(sl) + " Std.", Situ.bed(x)?.let { bd -> x.wakeH?.let { w -> "${Insights.clock(bd)}–${Insights.clock(w)}" } }).joinToString(" · "), x.sleepScore?.toString() ?: "", if (x.sleepScore != null) "Punkte" else "", "schlaf")
            val nap = Daily.napTotal(d, x.date)
            if (nap >= 10) { val txt = (d.manualNaps[x.date].orEmpty() + listOfNotNull(x.napText ?: x.oNapText)).distinct().joinToString(", ")
                out += Entry(x.date, Regex("(\\d{1,2}):(\\d{2})").find(txt)?.let { it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt() } ?: 14 * 60, Kind.SCHLAF, "Tagschlaf", txt.ifBlank { "tagsüber" }, "${nap.roundToInt()}", "min", "schlaf") }
        }
        // Waage: je Tag ein Eintrag, eigene Eingabe geht vor
        val ew = Eff(d.settings, d); val wd = (d.days.keys + d.measures.map { it.date }).distinct()
        val weights = wd.filter { inside(it) }.mapNotNull { x -> ew.weight(d.day(x))?.let { x to it } }.toMap()
        weights.forEach { (k, v) -> val before = wd.filter { it < k }.sortedDescending().take(60).firstNotNullOfOrNull { ew.weight(d.day(it)) }
            out += Entry(k, 7 * 60, Kind.KOERPER, "Gewogen", before?.let { p -> (v - p).let { df -> if (kotlin.math.abs(df) < 0.05) "unverändert" else "${if (df > 0) "+" else "−"}${kotlin.math.abs(df).de(1)} kg zur letzten Messung" } } ?: "erste Messung", v.de(1), "kg", "koerper") }
        d.labs.filter { inside(it.date) }.forEach { out += Entry(it.date, null, Kind.KOERPER, it.key, "Laborwert", it.value.de(1) + (it.value2?.let { v -> "/${v.de(0)}" } ?: ""), "", "labor") }
        d.journal.filter { inside(it.key) && it.value.isNotEmpty() }.forEach { (k, v) -> out += Entry(k, null, Kind.TAGEBUCH, v.joinToString(", "), "Tagebuch", route = "tagebuch") }
        d.moods.filter { inside(it.date) }.forEach { m -> out += Entry(m.date, at(m.time).let { it.hour * 60 + it.minute }, Kind.STIMMUNG, "Stimmung: ${Mood.name(m.level)}", (listOf(Mood.clock(m.time)) + m.feelings + m.tags).joinToString(" · "), route = "stimmung") }
        d.findings.filter { inside(it.date) }.forEach { out += Entry(it.date, null, Kind.KOERPER, it.title.ifBlank { it.area }.ifBlank { "Befund" }, "Befund", route = "befund:${it.id}") }
        d.symptoms.filter { inside(it.key) && it.value.isNotEmpty() }.forEach { (k, v) -> out += Entry(k, null, Kind.BESCHWERDEN, v.joinToString(", "), "Beschwerden", route = "beschwerden") }
        return out.filter { filter == "Alles" || it.kind.filter == filter }.sortedWith(compareByDescending<Entry> { it.date }.thenByDescending { it.min ?: -1 })
    }

    /** Kurzliste für die Startseite: was du getan hast. Nächte stehen schon oben im Kreis, sie würden hier nur Platz nehmen. */
    fun recent(d: AppData, n: Int, days: Long = 14) = entries(d, LocalDate.now().minusDays(days), LocalDate.now()).filter { it.title != "Nacht" && it.kind != Kind.STIMMUNG }.take(n)

    fun dayName(k: String): String { val x = LocalDate.parse(k); val t = LocalDate.now()
        return when (x) { t -> "Heute"; t.minusDays(1) -> "Gestern"; else -> x.format(java.time.format.DateTimeFormatter.ofPattern(if (x.year == t.year) "EEEE, d. MMMM" else "d. MMMM yyyy", java.util.Locale.GERMANY)) } }

    // ---------------- Kennzahlen je Zeitraum
    enum class Metric(val label: String) { TAGE("Trainingstage"), DAUER("Dauer"), DISTANZ("Distanz"), KCAL("Kalorien"), LAST("Belastung") }
    private fun of(d: AppData, x: LocalDate) = d.workouts.filter { at(it.start).toLocalDate() == x }
    fun value(d0: AppData, x: LocalDate, m: Metric): Double? { val d = Situ.stored(d0); val w = of(d, x)
        return when (m) { Metric.TAGE -> if (w.isEmpty()) 0.0 else 1.0; Metric.DAUER -> w.sumOf { it.durationMin }; Metric.DISTANZ -> w.sumOf { it.distanceKm ?: 0.0 }
            Metric.KCAL -> d.day(x.toString()).activeKcal; Metric.LAST -> Insights.strain(d.day(x.toString()).trimpAll) } }
    /** Zeitraum in einer Zahl: Summe, bei der Belastung der Schnitt je Tag */
    fun total(d: AppData, from: LocalDate, to: LocalDate, m: Metric): Double { val v = generateSequence(from) { it.plusDays(1) }.takeWhile { it <= to && it <= LocalDate.now() }.mapNotNull { value(d, it, m) }.toList()
        return if (v.isEmpty()) 0.0 else if (m == Metric.LAST) v.average() else v.sum() }
    fun fmt(v: Double, m: Metric) = when (m) { Metric.TAGE -> v.roundToInt().toString(); Metric.DAUER -> hm(v) + " Std."; Metric.DISTANZ -> v.de(1) + " km"; Metric.KCAL -> v.roundToInt().de() + " kcal"; Metric.LAST -> v.de(1) + " im Schnitt" }
    fun trained(d: AppData, x: LocalDate) = of(Situ.stored(d), x).isNotEmpty()
}

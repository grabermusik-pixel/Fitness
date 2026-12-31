package com.grabermusik.fitness

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Ein Stimmungseintrag: Stufe 1 (sehr schlecht) bis 5 (sehr gut), dazu Gefühle und Auslöser zum Antippen. */
@Serializable
data class MoodEntry(val id: String, val time: Long, val date: String, val level: Int, val feelings: List<String> = emptyList(), val tags: List<String> = emptyList())

/** Stimmung: nur zum Verfolgen. Sie ändert keinen gemessenen Wert wie Tagesform, Schlafwert oder Stress. */
object Mood {
    val LEVELS = listOf("Sehr schlecht", "Schlecht", "Geht so", "Gut", "Sehr gut")
    fun name(l: Int) = LEVELS[l.coerceIn(1, 5) - 1]
    val GOOD = listOf("Glücklich", "Zufrieden", "Dankbar", "Entspannt", "Ruhig", "Stolz", "Motiviert", "Zuversichtlich", "Begeistert", "Verbunden", "Erleichtert", "Voller Energie")
    val MID = listOf("Müde", "Nachdenklich", "Gelangweilt", "Unruhig", "Abgelenkt", "Gleichgültig", "Überrascht")
    val BAD = listOf("Angst", "Besorgt", "Nervös", "Gestresst", "Überfordert", "Traurig", "Niedergeschlagen", "Einsam", "Wütend", "Genervt", "Frustriert", "Enttäuscht", "Unsicher", "Schuldig", "Erschöpft")
    /** Gruppen für „Was ist gerade passiert?“ */
    val TAGS = listOf(
        "Menschen" to listOf("Familie", "Partnerschaft", "Freunde", "Streit", "Gutes Gespräch", "Allein"),
        "Arbeit und Alltag" to listOf("Arbeit", "Auftritt", "Zeitdruck", "Erfolg", "Etwas ging schief", "Geld", "Haushalt", "Unterwegs"),
        "Körper" to listOf("Sport", "Gut geschlafen", "Schlecht geschlafen", "Schmerzen", "Krank", "Essen", "Alkohol"),
        "Freizeit und Umfeld" to listOf("Musik", "Hobby", "Pause", "Natur", "Wetter", "Gute Nachricht", "Schlechte Nachricht"),
    )
    /** Passende Gefühle zuerst; die übrigen stehen hinter „Weitere“ */
    fun feelings(level: Int): List<String> = when { level >= 4 -> GOOD; level == 3 -> MID + listOf("Ruhig", "Zufrieden", "Besorgt", "Gestresst"); else -> BAD }

    /** Zwei Tipps innerhalb von zehn Minuten sind eine Korrektur, kein zweiter Eintrag. */
    fun tap(d: AppData, level: Int, date: String, now: Long, newId: String): Pair<AppData, String> {
        val last = d.moods.maxByOrNull { it.time }
        if (last != null && now - last.time in 0..600_000L) return edit(d, last.id) { it.copy(level = level) } to last.id
        return d.copy(moods = d.moods + MoodEntry(newId, now, date, level)) to newId
    }
    fun edit(d: AppData, id: String, f: (MoodEntry) -> MoodEntry) = d.copy(moods = d.moods.map { if (it.id == id) f(it) else it })

    fun of(d: AppData, date: String) = d.moods.filter { it.date == date }.sortedBy { it.time }
    fun between(d: AppData, from: LocalDate, to: LocalDate): List<MoodEntry> { val a = from.toString(); val b = to.toString(); return d.moods.filter { it.date in a..b }.sortedBy { it.time } }
    /** Schnitt je Tag – Tage mit vielen Einträgen zählen nicht mehr als andere */
    fun byDay(l: List<MoodEntry>): Map<String, Double> = l.groupBy { it.date }.mapValues { (_, v) -> v.map { it.level }.average() }
    fun clock(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).let { "%02d:%02d".format(it.hour, it.minute) }

    enum class Range(val label: String) { WOCHE("Woche"), MONAT("Monat"), JAHR("Jahr") }
    fun span(r: Range, back: Int, t: LocalDate = LocalDate.now()): Pair<LocalDate, LocalDate> = when (r) {
        Range.WOCHE -> t.minusDays(t.dayOfWeek.value - 1L).minusWeeks(back.toLong()).let { it to it.plusDays(6) }
        Range.MONAT -> t.withDayOfMonth(1).minusMonths(back.toLong()).let { it to it.plusMonths(1).minusDays(1) }
        Range.JAHR -> t.withDayOfYear(1).minusYears(back.toLong()).let { it to it.plusYears(1).minusDays(1) }
    }

    data class Rating(val avg: Double, val title: String, val text: String)
    /** Bewertung eines Zeitraums. Verglichen wird nur, wenn beide Zeiträume genug Tage haben. */
    fun rate(d: AppData, r: Range, back: Int, t: LocalDate = LocalDate.now()): Rating? {
        val (a, b) = span(r, back, t); val cur = byDay(between(d, a, b)); if (cur.isEmpty()) return null
        val avg = cur.values.average(); val need = when (r) { Range.WOCHE -> 3; Range.MONAT -> 7; Range.JAHR -> 30 }
        val title = "Im Schnitt " + when { avg >= 4.5 -> "sehr gut"; avg >= 3.5 -> "gut"; avg >= 2.5 -> "gemischt"; avg >= 1.5 -> "schlecht"; else -> "sehr schlecht" }
        val days = "${cur.size} ${if (cur.size == 1) "Tag" else "Tage"} mit Einträgen"
        if (cur.size < need) return Rating(avg, title, "$days. Für einen Vergleich braucht es mindestens $need.")
        val (pa, pb) = span(r, back + 1, t); val prev = byDay(between(d, pa, pb))
        val name = when (r) { Range.WOCHE -> "in der Woche davor"; Range.MONAT -> "im Monat davor"; Range.JAHR -> "im Jahr davor" }
        if (prev.size < need) return Rating(avg, title, "$days.")
        val df = avg - prev.values.average()
        return Rating(avg, title, "$days. " + if (abs(df) < 0.3) "Etwa so wie $name." else if (df > 0) "Besser als $name." else "Schlechter als $name.")
    }

    fun counts(l: List<MoodEntry>, f: (MoodEntry) -> List<String>): List<Pair<String, Int>> = l.flatMap(f).groupingBy { it }.eachCount().toList().sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })

    /** Unterschied der Mittelwerte – nur, wenn er klar größer ist als das normale Auf und Ab */
    private fun diff(a: List<Double>, b: List<Double>, min: Int, t: Double): Double? {
        if (a.size < min || b.size < min) return null
        // Untergrenze für die Streuung: lauter gleiche Einträge dürfen nicht als „völlig sicher“ gelten
        fun v(x: List<Double>) = maxOf(0.15, x.average().let { m -> x.sumOf { (it - m) * (it - m) } / (x.size - 1) }) / x.size
        val df = a.average() - b.average(); return df.takeIf { abs(it) >= 0.4 && abs(it) >= t * sqrt(v(a) + v(b)) }
    }
    data class Effect(val name: String, val diff: Double, val n: Int)
    /** Bei welchen Auslösern deine Stimmung deutlich besser oder schlechter ist (letzte 180 Tage) */
    fun triggers(d: AppData, t: LocalDate = LocalDate.now()): List<Effect> {
        val l = between(d, t.minusDays(180), t).filter { it.tags.isNotEmpty() }
        return TAGS.flatMap { it.second }.mapNotNull { tag -> val (yes, no) = l.partition { tag in it.tags }
            diff(yes.map { it.level.toDouble() }, no.map { it.level.toDouble() }, 4, 2.0)?.let { Effect(tag, it, yes.size) } }.sortedByDescending { abs(it.diff) }
    }

    /** Zusammenhang mit gemessenen Werten: Tage mit viel gegen Tage mit wenig. Laufende Tage zählen erst, wenn sie vorbei sind. */
    fun body(d0: AppData, t: LocalDate = LocalDate.now()): List<String> {
        val d = Situ.stored(d0); val e = Eff(d.settings, d); val m = byDay(between(d, t.minusDays(180), t))
        fun half(done: Boolean, f: (Day) -> Double?): Double? {
            val p = m.filterKeys { !done || it < t.toString() }.mapNotNull { (k, v) -> d.days[k]?.let(f)?.let { it to v } }.sortedBy { it.first }
            if (p.size < 14) return null; val h = p.size / 2
            return diff(p.takeLast(h).map { it.second }, p.take(h).map { it.second }, 7, 2.2)
        }
        val trained = d.workouts.filter { it.durationMin >= 15 }.map { Instant.ofEpochMilli(it.start).atZone(ZoneId.systemDefault()).toLocalDate().toString() }.toSet()
        val sport = m.filterKeys { it < t.toString() }.entries.partition { it.key in trained }.let { (y, n) -> diff(y.map { it.value }, n.map { it.value }, 7, 2.2) }
        fun s(v: Double) = if (v > 0) "besser" else "schlechter"
        return listOfNotNull(
            half(false) { e.sleep(it) }?.let { "Nach längeren Nächten ist deine Stimmung ${s(it)} als nach kurzen." },
            half(true) { it.stressNet }?.let { "An Tagen mit viel gemessenem Stress ist deine Stimmung ${s(it)} als an ruhigen Tagen." },
            half(true) { it.steps?.toDouble() }?.let { "An Tagen mit vielen Schritten ist deine Stimmung ${s(it)} als an Tagen mit wenigen." },
            sport?.let { "An Trainingstagen ist deine Stimmung ${s(it)} als an Tagen ohne Training." })
    }

    /** Über zwei Wochen meist schlecht: mindestens sieben Tage mit Einträgen, davon zwei Drittel schlecht, und der letzte ist frisch */
    fun low(d: AppData, t: LocalDate = LocalDate.now()): Boolean {
        val m = byDay(between(d, t.minusDays(13), t))
        return m.size >= 7 && m.values.count { it <= 2.4 } * 3 >= m.size * 2 && m.keys.any { it >= t.minusDays(3).toString() }
    }
    fun fact(d: AppData): String? { val l = between(d, LocalDate.now().minusDays(6), LocalDate.now()); if (l.isEmpty()) return null
        return l.takeLast(10).joinToString("\n") { "${it.date} ${clock(it.time)}: ${(listOf(name(it.level)) + it.feelings).joinToString(", ")}" + if (it.tags.isEmpty()) "" else " (Auslöser: ${it.tags.joinToString(", ")})" } }
}

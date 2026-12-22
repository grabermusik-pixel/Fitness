package com.grabermusik.fitness

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.sqrt

/** Kennzahlen nach dem Vorbild von Google Health: Wochenziel Cardio, stündliche Aktivität, Trainingstage, Vitalwerte, Rekorde. */
object Activity {
    private fun monday(): LocalDate = LocalDate.now().with(DayOfWeek.MONDAY)

    // ---------------- Aktivzonenminuten: mittlere Zone zählt einfach, hohe Zone doppelt (Woche ab Montag)
    data class Cardio(val minutes: Int, val goal: Int, val perDay: List<Int?>)
    fun zoneMinutes(d: Day): Int? {
        // Wie Fitbits Aktivzonenminuten / WHO-Empfehlung: ab 40 % der Herzfrequenzreserve (zügiges Gehen) zählt eine Minute,
        // ab 60 % (Ausdauertraining) doppelt
        d.azm?.let { return it.toInt() }
        val z = d.zoneMin; if (z.size != 5) return null
        return (z[0] + z[1] + 2 * (z[2] + z[3] + z[4])).toInt()
    }
    fun cardioWeek(data0: AppData): Cardio {
        val data = Situ.stored(data0)
        val per = (0L..6L).map { monday().plusDays(it) }.map { day -> if (day.isAfter(LocalDate.now())) null else zoneMinutes(data.day(day.toString())) ?: 0 }
        return Cardio(per.filterNotNull().sum(), Daily.base(data, "Aktivzonen").toInt(), per)
    }

    // ---------------- Stündliche Aktivität: Stunden zwischen 9 und 17 Uhr mit Bewegung.
    // Ab 100 Schritten gilt die Stunde als bewegt – dieselbe Grenze wie bei „Aktiv bleiben“. (250 wie bei Fitbit war strenger
    // als Ouras Maß, das nur Stunden ganz ohne Aufstehen anmahnt, und widersprach der Nachbarzeile.)
    data class Hourly(val done: Int, val of: Int, val hours: List<Boolean?>)
    fun hourly(d: Day): Hourly? {
        if (d.hourSteps.size != 24) return null
        val now = if (d.date == today() && !d.carry) java.time.LocalTime.now().hour else 24
        // Nur Stunden, die schon vorbei sind oder gerade laufen, zählen mit
        if (d.hourSteps.sum() == 0) return null       // Tag ohne Schrittdaten ist unbekannt, nicht „nie bewegt“
        // Stunden im Schlaf (nach einer langen Nacht) und die laufende, noch nicht bewegte Stunde zählen nicht als verpasst
        val wake = d.wakeH?.toInt() ?: 0
        val hs = (9..17).map { h -> val m = d.hourSteps[h] >= 100; if (h > now || (!m && (h == now || h <= wake))) null else m }
        if (hs.all { it == null }) return null
        return Hourly(hs.count { it == true }, hs.count { it != null }.coerceAtLeast(1), hs)
    }

    // ---------------- Trainingstage der Woche
    fun trainingDays(data: AppData): Pair<Int, Int> {
        val zone = ZoneId.systemDefault()
        val since = monday().atStartOfDay(zone).toInstant().toEpochMilli()
        val days = data.workouts.filter { it.start >= since }.map { java.time.Instant.ofEpochMilli(it.start).atZone(zone).toLocalDate() }.toSet()
        return days.size to Daily.base(data, "Trainingstage").toInt()
    }
    fun runKmWeek(data: AppData): Double {
        val since = monday().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        return data.workouts.filter { it.start >= since && (it.sport.contains("Lauf", true) || it.sport.contains("Jogg", true)) }.sumOf { it.distanceKm ?: 0.0 }
    }

    // ---------------- Persönliche Rekorde
    data class Record(val label: String, val value: String, val date: String)
    fun records(data: AppData): List<Record> {
        val e = Eff(data.settings, data)
        val days = data.days.values.toList()
        val out = mutableListOf<Record>()
        days.filter { (it.steps ?: 0L) > 0L }.maxByOrNull { it.steps!! }?.let { out += Record("Meiste Schritte", it.steps!!.toInt().de(), it.date) }
        days.filter { e.rhr(it) != null }.minByOrNull { e.rhr(it)!! }?.let { out += Record("Niedrigster Ruhepuls", "${e.rhr(it)!!.toInt()} bpm", it.date) }
        days.filter { e.hrv(it) != null }.maxByOrNull { e.hrv(it)!! }?.let { out += Record("Höchste HRV", "${e.hrv(it)!!.toInt()} ms", it.date) }
        days.filter { it.form != null }.maxByOrNull { it.form!! }?.let { out += Record("Beste Tagesform", "${it.form}", it.date) }
        days.filter { it.sleepScore != null }.maxByOrNull { it.sleepScore!! }?.let { out += Record("Bester Schlafwert", "${it.sleepScore}", it.date) }
        val zone = ZoneId.systemDefault()
        data.workouts.filter { (it.distanceKm ?: 0.0) > 0 }.maxByOrNull { it.distanceKm!! }?.let { w ->
            out += Record("Längste Strecke · ${w.sport}", "${w.distanceKm!!.de(1)} km", java.time.Instant.ofEpochMilli(w.start).atZone(zone).toLocalDate().toString()) }
        data.workouts.maxByOrNull { it.durationMin }?.let { w ->
            out += Record("Längstes Training · ${w.sport}", dur(w.durationMin), java.time.Instant.ofEpochMilli(w.start).atZone(zone).toLocalDate().toString()) }
        return out
    }

    // ---------------- Woher die Werte kommen
    data class Source(val device: String, val what: String, val pkg: String?)
    fun sources(data: AppData): List<Source> {
        val o = data.origins
        fun pk(metric: String, ring: Boolean) = o[metric].orEmpty().firstOrNull { it.contains("ouraring", true) == ring }
        val watch = listOf("Schritte", "Kalorien", "Distanz").firstNotNullOfOrNull { pk(it, false) }
        val ring = listOf("Schlaf", "HRV", "Ruhepuls").firstNotNullOfOrNull { pk(it, true) }
        val scale = o["Gewicht"].orEmpty().firstOrNull { !it.contains("ouraring", true) }
        return listOf(
            Source("Uhr", "Schritte, Kalorien, Strecke, Etagen, Puls am Tag, Trainings", watch),
            Source("Ring", "Schlaf, Schlafphasen, Ruhepuls, HRV, Atmung, Temperatur, Sauerstoff", ring),
            Source("Waage", "Gewicht und alle Körperwerte", scale),
        )
    }
}

/** Ein Training, auch wenn es mehrere Geräte aufgezeichnet haben. Vorrang: eigene Aufzeichnung, dann Uhr, dann Ring. */
object WorkoutMerge {
    // Das Studio-Protokoll enthält Sätze und deine Einschätzung – es darf nicht von der gleichzeitigen Uhr-Aufzeichnung verdrängt werden
    private fun rank(w: Workout) = when { w.id.startsWith("studio-") -> -1; w.id.startsWith("oura-") -> 2; !w.id.startsWith("hc-") -> 0; w.source == "Oura" -> 2; else -> 1 }
    private fun end(w: Workout) = w.start + (w.durationMin * 60_000).toLong()
    fun dedupe(list: List<Workout>): List<Workout> {
        val out = mutableListOf<Workout>()
        list.sortedWith(compareBy<Workout>({ rank(it) }, { -it.durationMin })).forEach { w ->
            val i = out.indexOfFirst { same(it, w) }
            if (i < 0) out += w
            // Gleiche Einheit, aber das andere Gerät hat deutlich länger aufgezeichnet (auf der Uhr zu früh beendet): die ganze Zeit zählt,
            // Sätze und deine Einschätzung bleiben
            else out[i].let { o -> if (alike(o.sport, w.sport) && w.durationMin > o.durationMin * 1.5 && o.sport != "Sonstiges" && w.start <= o.start + 600_000)
                out[i] = o.copy(start = minOf(o.start, w.start), durationMin = (maxOf(end(o), end(w)) - minOf(o.start, w.start)) / 60_000.0, kcal = listOfNotNull(o.kcal, w.kcal).maxOrNull(), distanceKm = listOfNotNull(o.distanceKm, w.distanceKm).maxOrNull(),
                    avgHr = w.avgHr ?: o.avgHr, maxHr = listOfNotNull(o.maxHr, w.maxHr).maxOrNull(), hr = w.hr, hrStep = w.hrStep, zones = w.zones, zoneLim = w.zoneLim, azm = w.azm, load = w.load, zoneMin = emptyList()) }
        }
        return out.sortedByDescending { it.start }
    }
    private fun strength(s: String) = listOf("Kraft", "Functional", "HIIT").any { s.contains(it, true) }
    private fun alike(a: String, b: String): Boolean { val x = sportDef(a); val y = sportDef(b)
        return a == b || x == null || y == null || "Sonstiges" in listOf(a, b) || (strength(a) && strength(b)) || (x.group == y.group && x.group != "Studio") }
    /** Ist [w] dieselbe Einheit wie das schon übernommene [o]? Gleiche Sportart: sobald sie sich großteils decken.
     *  Andere Sportart: nur, wenn [w] größtenteils in [o] liegt. Wer nach den Gewichten aufs Rad steigt und das
     *  Krafttraining etwas später beendet, hat zwei Einheiten gemacht – früher ging das Rad dabei verloren. */
    fun same(o: Workout, w: Workout): Boolean {
        val ov = minOf(end(w), end(o)) - maxOf(w.start, o.start); if (ov <= 0) return false
        val lw = end(w) - w.start; val lo = end(o) - o.start
        return ov > 0.5 * (if (alike(o.sport, w.sport)) minOf(lw, lo) else lw)
    }
    /** Aktive Kalorien aller Trainings eines Tages; überschneidende Zeit zählt einmal, mit dem höheren Verbrauch */
    fun kcal(list: List<Workout>, date: java.time.LocalDate): Double {
        val zone = java.time.ZoneId.systemDefault(); val ds = date.atStartOfDay(zone).toInstant().toEpochMilli(); val de = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val l = list.filter { (it.kcal ?: 0.0) > 0 && it.durationMin > 0 && end(it) > ds && it.start < de }
        val cuts = (l.flatMap { listOf(it.start, end(it)) } + listOf(ds, de)).filter { it in ds..de }.distinct().sorted()
        return cuts.zipWithNext().sumOf { (a, b) -> (l.filter { it.start <= a && end(it) >= b }.maxOfOrNull { it.kcal!! / it.durationMin } ?: 0.0) * (b - a) / 60_000.0 }
    }
    /** Aktive Kalorien aus dem Gesamtverbrauch. Liegt er kaum über dem Grundumsatz, wurde nichts gemessen. */
    fun activeOf(total: Double, min: Double, basalDay: Double): Double? { val b = basalDay / 1440 * min; return (total - b).takeIf { min > 0 && it > 0.3 * b } }
    /** Der Tag kann nicht weniger Kalorien haben als seine Trainings. Der höhere Wert zählt, es wird nichts addiert. */
    fun dayKcal(measured: Double?, list: List<Workout>, date: java.time.LocalDate): Double? = kcal(list, date).let { k -> if (k > (measured ?: 0.0)) k else measured }

    /** Aktive Minuten eines Tages: Trainingszeiten ohne Überschneidungen */
    fun activeMin(list: List<Workout>, date: java.time.LocalDate): Double {
        val zone = java.time.ZoneId.systemDefault()
        val ds = date.atStartOfDay(zone).toInstant().toEpochMilli(); val de = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val iv = list.map { maxOf(it.start, ds) to minOf(end(it), de) }.filter { it.second > it.first }.sortedBy { it.first }
        var total = 0L; var cs = -1L; var ce = -1L
        iv.forEach { (s, e) -> if (s > ce) { if (ce > cs) total += ce - cs; cs = s; ce = e } else ce = maxOf(ce, e) }
        if (ce > cs) total += ce - cs
        return total / 60_000.0
    }
}

package com.grabermusik.fitness

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.sqrt

/** Kennzahlen nach dem Vorbild von Google Health: Wochenziel Cardio, stündliche Aktivität, Trainingstage, Vitalwerte, Rekorde. */
object Activity {
    private fun monday(): LocalDate = LocalDate.now().with(DayOfWeek.MONDAY)
    private fun weekDays(): List<LocalDate> = (0L..6L).map { monday().plusDays(it) }.filter { !it.isAfter(LocalDate.now()) }

    // ---------------- Aktivzonenminuten: mittlere Zone zählt einfach, hohe Zone doppelt (Woche ab Montag)
    data class Cardio(val minutes: Int, val goal: Int, val perDay: List<Int?>)
    fun zoneMinutes(d: Day): Int? {
        val z = d.zoneMin; if (z.size != 5) return null
        return (z[1] + z[2] + 2 * (z[3] + z[4])).toInt()
    }
    fun cardioWeek(data: AppData): Cardio {
        val per = (0L..6L).map { monday().plusDays(it) }.map { day -> if (day.isAfter(LocalDate.now())) null else zoneMinutes(data.day(day.toString())) ?: 0 }
        return Cardio(per.filterNotNull().sum(), (data.settings.goals["Aktivzonen"] ?: 150.0).toInt(), per)
    }

    // ---------------- Stündliche Aktivität: Stunden zwischen 9 und 17 Uhr mit mindestens 250 Schritten
    data class Hourly(val done: Int, val of: Int, val hours: List<Boolean?>)
    fun hourly(d: Day): Hourly? {
        if (d.hourSteps.size != 24) return null
        val now = if (d.date == today()) java.time.LocalTime.now().hour else 24
        val hs = (9..17).map { h -> if (h > now) null else d.hourSteps[h] >= 250 }
        return Hourly(hs.count { it == true }, 9, hs)
    }

    // ---------------- Trainingstage der Woche
    fun trainingDays(data: AppData): Pair<Int, Int> {
        val zone = ZoneId.systemDefault()
        val since = monday().atStartOfDay(zone).toInstant().toEpochMilli()
        val days = data.workouts.filter { it.start >= since }.map { java.time.Instant.ofEpochMilli(it.start).atZone(zone).toLocalDate() }.toSet()
        return days.size to (data.settings.goals["Trainingstage"] ?: 3.0).toInt()
    }
    fun runKmWeek(data: AppData): Double {
        val since = monday().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        return data.workouts.filter { it.start >= since && (it.sport.contains("Lauf", true) || it.sport.contains("Jogg", true)) }.sumOf { it.distanceKm ?: 0.0 }
    }

    // ---------------- Vitalwerte vom Ring gegen deine Basis
    data class Vital(val key: String, val label: String, val value: String, val ok: Boolean?, val note: String)
    fun vitals(data: AppData): List<Vital> {
        val e = Eff(data.settings, data)
        val t = data.day(today())
        fun base(f: (Day) -> Double?): Pair<Double, Double>? {
            val xs = (1L..21L).mapNotNull { f(data.day(dateMinus(today(), it))) }
            if (xs.size < 5) return null
            val m = xs.average(); val sd = sqrt(xs.sumOf { (it - m) * (it - m) } / xs.size)
            return m to sd
        }
        fun judge(v: Double?, f: (Day) -> Double?, minBand: Double): Pair<Boolean?, String> {
            if (v == null) return null to "keine Daten"
            val b = base(f) ?: return null to "Basis entsteht"
            val band = maxOf(minBand, 1.5 * b.second)
            val ok = abs(v - b.first) <= band
            return ok to (if (ok) "im üblichen Bereich" else if (v > b.first) "höher als üblich" else "niedriger als üblich")
        }
        val out = mutableListOf<Vital>()
        e.resp(t).let { v -> val (ok, n) = judge(v, { e.resp(it) }, 1.0); out += Vital("Atmung", "Atemfrequenz", v?.de(1)?.let { "$it /min" } ?: "–", ok, n) }
        t.spo2.let { v -> val (ok, n) = judge(v, { it.spo2 }, 1.5); out += Vital("SpO2", "Sauerstoff", v?.let { "${it.toInt()} %" } ?: "–", ok, n) }
        e.rhr(t).let { v -> val (ok, n) = judge(v, { e.rhr(it) }, 3.0); out += Vital("Ruhepuls", "Ruhepuls", v?.let { "${it.toInt()} bpm" } ?: "–", ok, n) }
        e.hrv(t).let { v -> val (ok, n) = judge(v, { e.hrv(it) }, 6.0); out += Vital("HRV", "HRV", v?.let { "${it.toInt()} ms" } ?: "–", ok, n) }
        t.tempDev.let { v -> val ok = v?.let { abs(it) <= 0.5 }; out += Vital("Temperatur", "Temperatur", v?.let { (if (it >= 0) "+" else "−") + abs(it).de(1) + " °C" } ?: "–", ok, if (v == null) "keine Daten" else if (ok == true) "im üblichen Bereich" else "abweichend") }
        return out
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
            out += Record("Längstes Training · ${w.sport}", hm(w.durationMin) + " Std.", java.time.Instant.ofEpochMilli(w.start).atZone(zone).toLocalDate().toString()) }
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

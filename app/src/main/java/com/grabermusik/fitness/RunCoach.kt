package com.grabermusik.fitness

import android.content.Context
import android.speech.tts.TextToSpeech
import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToInt

/** Ein Abschnitt einer Einheit: nach Strecke (m) oder Zeit (s), mit Zieltempo in min/km. */
@Serializable data class Step(val kind: String, val label: String, val meters: Double? = null, val seconds: Int? = null, val paceMin: Double? = null, val paceMax: Double? = null)
@Serializable data class RunSession(val id: String, val title: String, val text: String, val steps: List<Step>)

/** Lauf-Coach: schätzt deine Form aus deinen Läufen und plant strukturierte Einheiten bis zum Ziel. */
object RunCoach {
    val GOALS = listOf("Fitter werden", "5 km", "10 km", "Halbmarathon", "Marathon")
    fun fmtPace(p: Double) = "%d:%02d".format(p.toInt(), ((p % 1) * 60).roundToInt().coerceAtMost(59))

    /** Geschätztes 5-km-Tempo (min/km) aus deinen besten Läufen der letzten 60 Tage (Riegel-Formel). */
    fun pace5k(d: AppData): Pair<Double, String> {
        val since = System.currentTimeMillis() - 60 * 86_400_000L
        val runs = d.workouts.filter { it.sport == "Laufen" && it.start >= since && (it.distanceKm ?: 0.0) >= 2.0 && it.durationMin > 8 && it.durationMin / it.distanceKm!! in 2.7..12.0 }   // unmögliche Tempi sind GPS-Fehler oder Fahrten
        val best = runs.minOfOrNull { w -> val t5 = w.durationMin * (5.0 / w.distanceKm!!).pow(1.06); t5 / 5 }
        if (best != null) return best to "aus ${runs.size} Läufen"
        val vo2 = Insights.status(d).vo2
        if (vo2 != null) return ((0.7 + 163 / vo2) * 1.05).coerceIn(3.0, 9.0) to "aus deiner VO₂max geschätzt"
        return 6.5 to "Startwert – wird nach deinen ersten Läufen genauer"
    }

    data class Paces(val easy: Pair<Double, Double>, val long: Pair<Double, Double>, val tempo: Pair<Double, Double>, val k1: Pair<Double, Double>, val m400: Pair<Double, Double>)
    fun paces(p5: Double) = Paces(p5 * 1.22 to p5 * 1.35, p5 * 1.25 to p5 * 1.38, p5 * 1.05 to p5 * 1.10, p5 * 0.97 to p5 * 1.01, p5 * 0.90 to p5 * 0.95)

    private fun goalKm(g: String) = when (g) { "5 km" -> 5.0; "10 km" -> 10.0; "Halbmarathon" -> 21.1; "Marathon" -> 42.2; else -> 8.0 }
    /** Lauftage der Woche; fällt einer auf deinen Ruhetag, rückt er auf den nächsten freien Tag. */
    fun runDays(n: Int, rest: Int): List<DayOfWeek> {
        val ds = days(n); val r = ds.firstOrNull { it.value == rest } ?: return ds
        val free = listOf(-1, 1, -2, 2, -3, 3).map { DayOfWeek.of((rest - 1 + it + 7) % 7 + 1) }.firstOrNull { it !in ds } ?: return ds
        return (ds - r + free).sortedBy { it.value }
    }
    private fun days(n: Int) = when (n) { 2 -> listOf(DayOfWeek.WEDNESDAY, DayOfWeek.SUNDAY); 3 -> listOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY, DayOfWeek.SUNDAY); 4 -> listOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY); else -> listOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY) }

    private fun warm() = Step("warm", "Einlaufen", seconds = 600)
    private fun cool() = Step("cool", "Auslaufen", seconds = 480)

    fun easy(id: String, min: Int, pc: Paces, title: String = "Lockerer Lauf") = RunSession(id, title, "$min min ruhig in Zone 2 – du kannst dich dabei unterhalten.",
        listOf(Step("run", "Locker", seconds = min * 60, paceMin = pc.easy.first, paceMax = pc.easy.second)))
    fun long(id: String, km: Double, pc: Paces) = RunSession(id, "Langer Lauf", "${km.de(1)} km ganz ruhig. Baut Ausdauer und Fettstoffwechsel auf.",
        listOf(Step("run", "Langer Lauf", meters = km * 1000, paceMin = pc.long.first, paceMax = pc.long.second)))
    fun tempo(id: String, min: Int, pc: Paces) = RunSession(id, "Tempodauerlauf", "$min min zügig – anstrengend, aber kontrolliert.",
        listOf(warm(), Step("run", "Tempo", seconds = min * 60, paceMin = pc.tempo.first, paceMax = pc.tempo.second), cool()))
    fun intervals(id: String, n: Int, meters: Double, pc: Paces) = RunSession(id, "Intervalle ${n}×${meters.roundToInt()} m",
        "$n schnelle Abschnitte mit Trabpausen. Macht dich schneller.",
        listOf(warm()) + (1..n).flatMap { i -> listOfNotNull(
            Step("run", "Intervall $i von $n", meters = meters, paceMin = (if (meters < 800) pc.m400 else pc.k1).first, paceMax = (if (meters < 800) pc.m400 else pc.k1).second),
            if (i < n) Step("rest", "Trabpause", seconds = if (meters < 800) 90 else 120) else null) } + cool())

    /** Wochenplan für die laufende Woche. */
    fun week(d: AppData, ref: LocalDate = LocalDate.now()): List<Pair<DayOfWeek, RunSession>> {
        val s = d.settings
        if (s.runGoal.isBlank()) return emptyList()
        val pc = paces(pace5k(d).first)
        val start = s.runStart.takeIf { it.isNotBlank() }?.let { LocalDate.parse(it) } ?: ref
        // Wochen ab Montag zählen – sonst wechselt der Plan mitten in der Woche
        val wk = ChronoUnit.WEEKS.between(start.with(DayOfWeek.MONDAY), ref.with(DayOfWeek.MONDAY)).toInt().coerceAtLeast(0)
        val deload = wk % 4 == 3
        val f = (1 + 0.08 * (wk - wk / 4)).coerceAtMost(2.0) * (if (deload) 0.8 else 1.0)
        val gk = goalKm(s.runGoal)
        val longKm = ((gk * 0.55).coerceIn(5.0, 12.0) * f).coerceAtMost(if (gk > 21) 32.0 else gk * 1.15).let { (it * 2).roundToInt() / 2.0 }
        val ds = runDays(s.runDays, s.restDay)
        val pool = mutableListOf<RunSession>()
        val tag = "$wk"
        when (s.runGoal) {
            "Fitter werden" -> { pool += easy("e1-$tag", (30 * f).roundToInt(), pc); pool += intervals("i-$tag", (4 * f).roundToInt().coerceIn(4, 8), 400.0, pc); pool += easy("e2-$tag", (40 * f).roundToInt(), pc, "Ruhiger Dauerlauf") }
            else -> {
                pool += if (wk % 2 == 0) intervals("i-$tag", if (gk <= 5) (5 * f).roundToInt().coerceIn(5, 10) else (3 * f).roundToInt().coerceIn(3, 6), if (gk <= 5) 400.0 else 1000.0, pc) else tempo("t-$tag", (15 * f).roundToInt().coerceIn(15, 40), pc)
                pool += easy("e1-$tag", (35 * f).roundToInt(), pc)
                if (ds.size >= 4) pool += easy("e2-$tag", (30 * f).roundToInt(), pc, "Lockerer Lauf mit Steigerungen")
                if (ds.size >= 5) pool += easy("e3-$tag", 25, pc, "Regenerationslauf")
            }
        }
        pool += long("l-$tag", longKm, pc)
        return ds.zip(pool.take(ds.size - 1) + pool.last())
    }

    /** Einheit für heute, angepasst an die Tagesform. */
    fun today(d: AppData): RunSession? {
        val s = week(d).firstOrNull { it.first == LocalDate.now().dayOfWeek }?.second ?: return null
        // Das Health Radar geht vor: bei deutlicher Belastung kein Lauf, bei leichter nur locker
        val radar = Scores.monitor(d, today()).level
        if (radar >= 2) return null
        // Gestern anstrengend: heute locker, auch wenn die Tagesform gut aussieht
        val bal = Balance.level(d); val pc = paces(pace5k(d).first)
        val f = d.day(today()).form ?: if (radar == 1 || bal > 0) 65 else return s
        return when {
            f < 55 -> null
            bal > 0 && (s.steps.any { it.kind == "run" && (it.paceMin ?: 9.0) < pc.easy.first } || (bal == 2 && s.id.startsWith("l-"))) -> easy(s.id + "-ruhig", if (bal == 2) 25 else 30, pc, "Lockerer Lauf statt ${s.title}")
            (f < 70 || radar == 1) && s.steps.any { it.kind == "run" && (it.paceMin ?: 9.0) < paces(pace5k(d).first).easy.first } -> easy(s.id + "-leicht", 25, paces(pace5k(d).first), "Lockerer Lauf statt ${s.title}")
            else -> s
        }
    }

    fun describe(st: Step): String = buildString {
        append(st.label); append(": ")
        st.meters?.let { append(if (it >= 1000) "${(it / 1000).de(1)} km" else "${it.roundToInt()} m") }
        st.seconds?.let { append("${it / 60} min" + if (it % 60 > 0) " ${it % 60} s" else "") }
        if (st.paceMin != null && st.paceMax != null) append(" · ${fmtPace(st.paceMin)}–${fmtPace(st.paceMax)} /km")
    }
}


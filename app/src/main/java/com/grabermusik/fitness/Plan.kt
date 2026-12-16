package com.grabermusik.fitness

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/** Meilenstein: d = Distanz am Stück (km), t = Dauer am Stück (min), c = Anzahl Einheiten, s = Tage in Folge */
data class Mile(val label: String, val kind: Char, val v: Double)

data class MileState(val mile: Mile, val have: Double, val done: Boolean) {
    val frac get() = (have / mile.v).coerceIn(0.0, 1.0)
    val haveText: String get() = when (mile.kind) {
        'd' -> if (mile.v < 3) "${(have * 1000).roundToInt().de()} von ${(mile.v * 1000).roundToInt().de()} m" else "${have.de(1)} von ${mile.v.de(if (mile.v % 1.0 == 0.0) 0 else 1)} km"
        't' -> "${hm(have)} von ${hm(mile.v)} Std."
        's' -> "${have.roundToInt()} von ${mile.v.roundToInt()} Tagen"
        else -> "${have.roundToInt()} von ${mile.v.roundToInt()}"
    }
}

object Plan {
    fun milestones(sport: String, workouts: List<Workout>): List<MileState> {
        val w = workouts.filter { it.sport == sport }
        val bestD = w.maxOfOrNull { it.distanceKm ?: 0.0 } ?: 0.0
        val bestT = w.maxOfOrNull { it.durationMin } ?: 0.0
        val count = w.size.toDouble()
        val days = w.map { Instant.ofEpochMilli(it.start).atZone(ZoneId.systemDefault()).toLocalDate() }.toSortedSet().toList()
        var streak = 0; var run = 0; var prev: LocalDate? = null
        days.forEach { d -> run = if (prev != null && ChronoUnit.DAYS.between(prev, d) == 1L) run + 1 else 1; streak = max(streak, run); prev = d }
        return LADDERS[sport].orEmpty().map { m ->
            val have = when (m.kind) { 'd' -> bestD; 't' -> bestT; 's' -> streak.toDouble(); else -> count }
            MileState(m, have, have >= m.v)
        }
    }

    fun nextMile(sport: String, workouts: List<Workout>): MileState? = milestones(sport, workouts).firstOrNull { !it.done }

    data class Check(val verdict: String, val detail: String, val level: Int) // 0 gut, 1 ehrgeizig, 2 zu schnell

    fun check(goal: Goal, current: Double?): Check {
        val weeks = max(1.0, ChronoUnit.DAYS.between(LocalDate.now(), pd(goal.endDate, 84)) / 7.0)
        return when (goal.type) {
            "Gewicht" -> {
                val now = current ?: return Check("Gewicht fehlt", "Trag zuerst dein aktuelles Gewicht ein oder verbinde die Waage.", 1)
                val delta = now - goal.target
                if (delta <= 0) return Check("Schon erreicht", "Der Plan setzt auf Halten und Kraftaufbau.", 0)
                val rate = delta / weeks; val pct = rate / now * 100
                val kcal = (rate * 7700 / 7 / 50).roundToInt() * 50
                when {
                    pct <= 0.5 -> Check("Gut machbar", "−${rate.de(2)} kg pro Woche · rund $kcal kcal am Tag unter deinem Bedarf · ${goal.daysPerWeek} Einheiten pro Woche.", 0)
                    pct <= 1.0 -> Check("Ehrgeizig, aber gesund", "−${rate.de(2)} kg pro Woche · rund $kcal kcal am Tag unter Bedarf. Ruhetage sind eingeplant.", 1)
                    else -> {
                        val need = ceil(delta / (now * 0.0075)).toLong()
                        val rec = LocalDate.now().plusWeeks(need)
                        Check("Zu schnell", "Mehr als 1 % pro Woche ist auf Dauer ungesund. Empfohlen: bis ${rec.dayOfMonth}. ${rec.month.getDisplayName(TextStyle.FULL, Locale.GERMANY)} ${rec.year}.", 2)
                    }
                }
            }
            "Körperfett" -> {
                val now = current ?: return Check("Körperfett fehlt", "Die Waage liefert noch keinen Wert.", 1)
                val rate = (now - goal.target) / weeks
                if (rate <= 0) Check("Schon erreicht", "Der Plan setzt auf Halten.", 0)
                else if (rate <= 0.25) Check("Gut machbar", "−${rate.de(2)} Prozentpunkte pro Woche, dazu 2 × Kraft pro Woche, damit du Muskeln behältst.", 0)
                else Check("Sehr ehrgeizig", "−${rate.de(2)} Prozentpunkte pro Woche sind viel. Ein späterer Termin ist realistischer.", 2)
            }
            "Meilenstein" -> Check(goal.title, "Der lange Termin wird pro Woche um höchstens 10 % gesteigert, ${goal.daysPerWeek} Einheiten pro Woche.", 0)
            else -> Check(goal.title.ifBlank { "Eigenes Ziel" }, "Der Weg bis zum Termin wird gleichmäßig auf ${goal.daysPerWeek} Einheiten pro Woche verteilt.", 0)
        }
    }

    data class Item(val day: DayOfWeek, val sport: String, val text: String, val sub: String)

    /** Datum lesen; fehlt es, gilt heute plus [plus] Tage */
    private fun pd(s: String, plus: Long): LocalDate = try { LocalDate.parse(s) } catch (e: Exception) { LocalDate.now().plusDays(plus) }
    fun weekInfo(goal: Goal): Triple<Int, Int, String> {
        val start = pd(goal.startDate, 0)
        val total = max(1, ceil(ChronoUnit.DAYS.between(start, pd(goal.endDate, 84)) / 7.0).toInt())
        val week = (ChronoUnit.DAYS.between(start, LocalDate.now()) / 7).toInt().coerceIn(0, total - 1) + 1
        val f = week.toDouble() / total
        val phase = when { f <= 0.27 -> "Grundlage"; f <= 0.64 -> "Aufbau"; f <= 0.91 -> "Steigern"; else -> "Halten" }
        return Triple(week, total, phase)
    }

    val PHASES = listOf(
        "Grundlage" to "3 bis 4 lockere Einheiten in Zone 2, einmal Kraft für den ganzen Körper.",
        "Aufbau" to "4 Einheiten, davon ein Intervalltraining. Umfang steigt um 10 % pro Woche.",
        "Steigern" to "Lange Einheit am Wochenende, zweimal Kraft pro Woche.",
        "Halten" to "Umfang runter, Ergebnis stabilisieren, Gewohnheiten festigen.",
    )

    fun week(goal: Goal, data: AppData): List<Item> {
        val (w, _, phase) = weekInfo(goal)
        val f = 1.0 + 0.1 * (w - 1).coerceAtMost(8)
        val runMin = (30 * f).roundToInt()
        val longKm = goal.sport?.let { s -> (Plan.milestones(s, data.workouts).firstOrNull { !it.done }?.have ?: 5.0) } ?: 5.0
        val longText = if (goal.type == "Meilenstein" && goal.sport != null) "${goal.sport} ${(longKm * (1 + 0.1 * w)).coerceAtMost(goal.target).de(1)} km" else "Radfahren ${(45 * f).roundToInt()} min"
        val intervals = if (phase == "Grundlage") null else "Intervalle ${6 + w.coerceAtMost(6)} × 1 min"
        // Deine Favoriten bestimmen die Sportarten: Ausdauer, Kraft und – wenn vorhanden – ein Spielsport
        val favs = data.settings.favorites.mapNotNull { sportDef(it) }
        val endurance = favs.filter { it.kind in setOf("run", "ride", "walk", "swim", "water", "xc", "skate") }.map { it.name }
        val main = endurance.firstOrNull() ?: "Laufen"
        val second = endurance.getOrNull(1) ?: if (main == "Radfahren") "Laufen" else "Radfahren"
        val strength = favs.firstOrNull { it.kind == "gym" }?.name ?: "Krafttraining"
        val game = favs.firstOrNull { it.kind in setOf("game", "racket", "fight", "climb") }?.name
        val calm = favs.firstOrNull { it.kind == "mind" }?.name
        val longSport = if (goal.sport != null && goal.type == "Meilenstein") goal.sport else second
        val longLabel = if (goal.type == "Meilenstein" && goal.sport != null) longText else "$second ${(45 * f).roundToInt()} min"
        val base = mutableListOf(
            Item(DayOfWeek.MONDAY, main, "$main $runMin min", "locker, Zone 2"),
            Item(DayOfWeek.WEDNESDAY, strength, "$strength 45 min", "Ganzkörper"),
            Item(DayOfWeek.FRIDAY, if (intervals != null) "Intervalle" else (game ?: "Gehen"), intervals ?: "${game ?: "Gehen"} ${if (game != null) 60 else 45} min", if (intervals != null) "hart, mit Pausen" else if (game != null) "Spiel statt Pflicht" else "locker"),
            Item(DayOfWeek.SUNDAY, longSport, longLabel, "lange Einheit"),
            Item(DayOfWeek.TUESDAY, game ?: calm ?: "Gehen", "${game ?: calm ?: "Gehen"} ${if (game != null) 60 else 30} min", if (game != null) "zählt als Ausdauer mit Tempowechseln" else "optional"),
            Item(DayOfWeek.SATURDAY, calm ?: strength, "${calm ?: strength} 30 min", if (calm != null) "Beweglichkeit und Erholung" else if (phase == "Steigern") "zweite Krafteinheit" else "Rumpf"),
        )
        val chosen = base.take(goal.daysPerWeek.coerceIn(2, 6)).sortedBy { it.day.value }.toMutableList()
        // Anpassung an die Tagesform
        val form = data.days[today()]?.form
        val todayDow = LocalDate.now().dayOfWeek
        val i = chosen.indexOfFirst { it.day == todayDow && it.sport == "Intervalle" }
        if (i >= 0 && form != null && form < 70) chosen[i] = chosen[i].copy(sport = "Laufen", text = "Lockerer Lauf 30 min", sub = "Tagesform $form: Intervalle verschoben")
        return chosen
    }

    fun dayName(d: DayOfWeek): String = d.getDisplayName(TextStyle.SHORT, Locale.GERMANY).trimEnd('.')
    fun weekKey(): String { val d = LocalDate.now(); return d.minusDays(d.dayOfWeek.value - 1L).toString() }
}

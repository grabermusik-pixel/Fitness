package com.grabermusik.fitness

import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlin.math.roundToInt

/** Serien, Abzeichen und Monats-Challenges (wie Apple-Watch-Abzeichen). */
object Badges {
    data class Streak(val name: String, val days: Int, val best: Int, val unit: String, val todayOpen: Boolean)

    /** Aktuelle Serie (ab heute bzw. gestern) und beste Serie aus einer Liste von Ja/Nein-Werten, neuester zuerst. */
    private fun series(vals: List<Boolean?>, open: Boolean = true): Pair<Int, Int> {
        // open: heute kann noch gelingen (Schritte). Bei der Bettzeit steht das Ergebnis schon fest – dann bricht „nein“ die Serie sofort
        var cur = 0; var i = if (vals.firstOrNull() == true || (!open && vals.firstOrNull() == false)) 0 else 1
        while (i < vals.size && vals[i] == true) { cur++; i++ }
        var best = 0; var c = 0
        vals.forEach { v -> if (v == true) { c++; best = maxOf(best, c) } else c = 0 }
        return cur to maxOf(best, cur)
    }
    private fun run(d: AppData, ok: (String) -> Boolean?, back: Int = 400, open: Boolean = true) = series((0..back).map { ok(dateMinus(today(), it.toLong())) }, open)

    fun streaks(d0: AppData): List<Streak> {
        val d = Situ.stored(d0)
        val goal = Daily.base(d, "Schritte")
        val (wake, bed) = Rhythm.wakeBed(d)
        val out = mutableListOf<Streak>()
        run(d, { k -> d.days[k]?.steps?.let { it >= goal } }).let { (c, b) -> out += Streak("Schrittziel", c, b, "Tage", (d.day(today()).steps ?: 0) < goal) }
        run(d, { k -> d.days[k]?.let { Situ.bed(it) }?.let { abs(it - bed) <= 0.5 } }, open = false).let { (c, b) -> out += Streak("Regelmäßig ins Bett", c, b, "Nächte", false) }
        run(d, { k -> if (d.journal.containsKey(dateMinus(k, 1))) true else if (k == today()) null else false }).let { (c, b) -> out += Streak("Tagebuch", c, b, "Tage", false) }
        // Wochen mit mindestens 2 Trainings
        val (wcur, wbest) = series((0..52).map { w -> val end = System.currentTimeMillis() - w * 7 * 86_400_000L; d.workouts.count { it.start in (end - 7 * 86_400_000L) until end } >= 2 })
        out += Streak("Aktive Wochen", wcur, wbest, "Wochen", false)
        return out.filter { it.best > 0 || it.days > 0 }
    }

    data class Badge(val id: String, val title: String, val text: String, val progress: Double, val earned: String?)
    fun all(d0: AppData): List<Badge> {
        val d = Situ.stored(d0)
        val e = Eff(d.settings, d)
        val days = (0L..365L).map { d.day(dateMinus(today(), it)) }
        val st = streaks(d).associateBy { it.name }
        fun b(id: String, title: String, text: String, prog: Double) = Badge(id, title, text, prog.coerceIn(0.0, 1.0), d.badges[id] ?: if (prog >= 1) today() else null)
        val weekSteps = (0..51).maxOf { w -> (0..6).sumOf { i -> days.getOrNull(w * 7 + i)?.steps ?: 0L } }
        val strength = d.workouts.count { it.sport.contains("Kraft") }
        val maxZ = (0..51).maxOf { w -> (0..6).sumOf { i -> days.getOrNull(w * 7 + i)?.let { Activity.zoneMinutes(it)?.toDouble() } ?: 0.0 } }   // gleiche Zählung wie überall
        val goodNights = days.windowed(7).maxOfOrNull { w -> w.count { (it.sleepScore ?: 0) >= 85 } } ?: 0
        val early = days.windowed(7).maxOfOrNull { w -> w.count { (it.wakeH ?: 12.0) in 3.0..6.5 && (e.sleep(it) ?: 0.0) >= 180 } } ?: 0
        val calm = days.any { (it.stressNet ?: 99.0) < 15 && (it.recoveryMin ?: 0.0) > 120 }
        return listOf(
            b("serie7", "Erste Serie", "7 Tage hintereinander das Schrittziel", (st["Schrittziel"]?.best ?: 0) / 7.0),
            b("serie30", "Monatsserie", "30 Tage hintereinander das Schrittziel", (st["Schrittziel"]?.best ?: 0) / 30.0),
            b("100k", "100.000 Schritte", "100.000 Schritte in einer Woche", weekSteps / 100000.0),
            b("topform", "Topform", "Tagesform von 90 oder mehr", (days.maxOfOrNull { it.form ?: 0 } ?: 0) / 90.0),
            b("schlafmeister", "Schlafmeister", "7 Nächte in einer Woche mit Schlafwert ab 85", goodNights / 7.0),
            b("regelmaessig", "Uhrwerk", "14 Nächte hintereinander zur gewohnten Zeit ins Bett", (st["Regelmäßig ins Bett"]?.best ?: 0) / 14.0),
            b("frueh", "Frühaufsteher", "5 Mal in einer Woche vor 6:30 aufgestanden", early / 5.0),
            b("ausdauer", "Ausdauerwoche", "150 Aktivzonen-Minuten in einer Woche", maxZ / 150.0),
            b("kraft", "Kraftpaket", "20 Krafttrainings", strength / 20.0),
            b("tagebuch", "Selbstkenner", "30 Tage Tagebuch", d.journal.size / 30.0),
            b("ruhepol", "Ruhepol", "Ein Tag mit unter 15 Minuten Stress und über 2 Stunden Erholung", if (calm) 1.0 else 0.0),
            b("aktivwochen", "Dranbleiber", "8 Wochen in Folge mindestens 2 Trainings", (st["Aktive Wochen"]?.best ?: 0) / 8.0),
        ).sortedWith(compareBy({ it.earned == null }, { -it.progress }))
    }

    data class Challenge(val title: String, val text: String, val have: Double, val target: Double, val unit: String)
    /** Monats-Challenge: abwechselnd, Ziel aus deinem Vormonat plus 10 %. */
    fun challenge(d: AppData): Challenge {
        val ym = YearMonth.now(); val prev = ym.minusMonths(1)
        fun days(m: YearMonth) = (1..m.lengthOfMonth()).map { d.day(m.atDay(it).toString()) }
        fun inMonth(m: YearMonth) = d.workouts.filter { val dt = java.time.Instant.ofEpochMilli(it.start).atZone(java.time.ZoneId.systemDefault()).toLocalDate(); YearMonth.from(dt) == m }
        return when (ym.monthValue % 3) {
            0 -> { val last = days(prev).sumOf { (it.distanceM ?: 0.0) / 1000 }; val t = ((last * 1.1).coerceAtLeast(100.0) / 10).roundToInt() * 10.0
                Challenge("${t.roundToInt()} km im ${ym.month.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.GERMANY)}", "Alle Strecken zu Fuß, laufend und auf dem Rad", days(ym).sumOf { (it.distanceM ?: 0.0) / 1000 }, t, "km") }
            1 -> { val last = inMonth(prev).size; val t = (last * 1.1).roundToInt().coerceAtLeast(12).toDouble()
                Challenge("${t.roundToInt()} Trainings", "Jedes Training zählt, egal welche Sportart", inMonth(ym).size.toDouble(), t, "Trainings") }
            else -> { val goal = Daily.base(d, "Schlaf"); val e = Eff(d.settings, d); val t = (ym.lengthOfMonth() * 0.6).roundToInt().toDouble()
                Challenge("$t Nächte Schlafziel".replace(".0", ""), "Nächte mit mindestens ${hm(goal)} Std. Schlaf", days(ym).count { (e.sleep(it) ?: 0.0) >= goal }.toDouble(), t, "Nächte") }
        }
    }

    /** Neue Abzeichen dauerhaft speichern; gibt die neu erreichten zurück. */
    fun update(store: Store): List<Badge> {
        val d = store.value
        val fresh = all(d).filter { it.progress >= 1 && it.id !in d.badges }
        if (fresh.isNotEmpty()) store.update { it.copy(badges = it.badges + fresh.associate { b -> b.id to today() }) }
        return fresh
    }
}

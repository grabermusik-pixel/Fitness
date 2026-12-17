package com.grabermusik.fitness

import java.time.LocalDate
import kotlin.math.roundToInt

/** Stressbewältigung wie bei Oura: Stress tagsüber, kumulativer Stress (Woche) und Resilienz (14 Tage). */
object StressLogic {
    val LEVELS = listOf("Ruhe", "Entspannt", "Angespannt", "Stress")
    val CUM = listOf("Gering", "Mäßig", "Hoch")
    val RES = listOf("Gering", "Ausreichend", "Durchschnittlich", "Stark", "Hervorragend")

    private fun day(d: AppData, date: LocalDate) = d.day(date.toString())

    /** Letzte bekannte Stufe des Tages und wann sie gemessen wurde. */
    fun now(d: AppData): Pair<Int, Int>? {
        val c = day(d, LocalDate.now()).stressCurve
        val i = c.indexOfLast { it >= 0 }; if (i < 0) return null
        return c[i] to i
    }

    // ---------------- Resilienz: Erholung nachts, Erholung tagsüber, Stressbelastung tagsüber über 14 Tage
    data class Factor(val name: String, val score: Int, val label: String)
    data class Resilience(val score: Int, val level: Int, val factors: List<Factor>)
    fun resilience(d: AppData, end: LocalDate = LocalDate.now()): Resilience? {
        val days = (0L..13L).map { day(d, end.minusDays(it)) }
        val withDay = days.filter { it.stressMin != null }
        if (withDay.size < 4) return null
        val night = days.mapNotNull { x -> listOfNotNull(x.form?.toDouble(), x.sleepScore?.toDouble()).takeIf { it.isNotEmpty() }?.average() }.takeIf { it.isNotEmpty() }?.average() ?: 70.0
        // Erholung tagsüber wie bei Oura: zählt in Minuten echter Ruhe (rund 2 Stunden am Tag = sehr gut)
        // Erholung tagsüber: schon wenig echte Ruhe zählt (Oura wertet ~15 Min. noch durchschnittlich), 90 Min. = sehr gut
        val recDay = withDay.map { (40.0 + (it.recoveryMin ?: 0.0) / 90.0 * 60).coerceAtMost(100.0) }.average()
        val load = withDay.map { it.stressMin!! }.average()
        val loadScore = (100 - load / 1.5).coerceIn(0.0, 100.0)
        val score = (night * 0.4 + recDay * 0.35 + loadScore * 0.25).roundToInt().coerceIn(0, 100)
        val own = when { score >= 82 -> 4; score >= 70 -> 3; score >= 58 -> 2; score >= 45 -> 1; else -> 0 }  // Grenzen auch in der Kurve
        // Mit Oura-Verbindung gilt Ouras Stufe (die Faktoren bleiben zur Erklärung)
        val level = days.firstNotNullOfOrNull { it.oResilience } ?: own
        fun lab(x: Double) = when { x >= 80 -> "Optimal"; x >= 65 -> "Gut"; x >= 50 -> "Mittelmäßig"; else -> "Luft nach oben" }
        val loadLabel = when { load < 45 -> "Gering"; load < 100 -> "Mäßig"; else -> "Hoch" }
        return Resilience(score, level, listOf(
            Factor("Erholung nachts", night.roundToInt(), lab(night)),
            Factor("Erholung tagsüber", recDay.roundToInt(), lab(recDay)),
            Factor("Stressbelastung tagsüber", loadScore.roundToInt(), loadLabel)))
    }
    /** Resilienz der letzten Tage für die Kurve */
    fun resilienceTrend(d: AppData, n: Int = 30): List<Int?> = (n - 1 downTo 0).map { resilience(d, LocalDate.now().minusDays(it.toLong()))?.score }

    // ---------------- Kumulativer Stress: wie stark Stress sich über eine Woche anstaut
    fun cumulativeScore(d: AppData, weekEnd: LocalDate): Int? {
        val e = Eff(d.settings, d)
        val wk = (0L..6L).map { day(d, weekEnd.minusDays(it)) }
        val stress = wk.mapNotNull { it.stressMin }
        if (stress.size < 3) return null
        val base = (7L..41L).map { day(d, weekEnd.minusDays(it)) }
        val rhrW = wk.mapNotNull { e.rhr(it) }.takeIf { it.isNotEmpty() }?.average()
        val rhrB = base.mapNotNull { e.rhr(it) }.takeIf { it.size >= 5 }?.average()
        val sleepW = wk.mapNotNull { it.sleepScore?.toDouble() }.takeIf { it.isNotEmpty() }?.average() ?: 75.0
        var s = stress.average() / 1.8                                   // 90 min Stress am Tag ≈ 50
        if (rhrW != null && rhrB != null) s += (rhrW - rhrB) * 6         // Ruhepuls über der Basis staut an
        s += (75 - sleepW).coerceAtLeast(0.0) * 0.8                      // schlechter Schlaf baut nicht ab
        s -= (wk.mapNotNull { it.recoveryMin }.takeIf { it.isNotEmpty() }?.average() ?: 0.0) / 6
        return s.roundToInt().coerceIn(0, 100)
    }
    fun cumulativeLevel(score: Int) = when { score >= 65 -> 2; score >= 40 -> 1; else -> 0 }
    /** Wöchentliche Werte der letzten Wochen für die Kurve */
    fun cumulativeTrend(d: AppData, weeks: Int = 16): List<Int?> = (weeks - 1 downTo 0).map { cumulativeScore(d, LocalDate.now().minusWeeks(it.toLong())) }

    // ---------------- Überschrift wie „In Bestform · Frisch und munter“
    data class Verdict(val tag: String, val title: String, val text: String)
    fun verdict(d: AppData): Verdict? {
        val cum = cumulativeScore(d, LocalDate.now()) ?: return null
        val res = resilience(d)
        val cl = cumulativeLevel(cum); val rl = res?.level ?: 2
        val rising = resilienceTrend(d, 8).filterNotNull().let { it.size >= 4 && it.last() > it.first() }
        return when {
            cl == 0 && rl >= 2 -> Verdict("IN BESTFORM", "Frisch und munter", "Dein kumulativer Stress ist gering" + (if (rising) " und deine Resilienz steigt" else " und deine Resilienz ist ${RES[rl].lowercase()}") + ". Du gehst gut mit Stress um.")
            cl == 0 -> Verdict("AUSGEGLICHEN", "Ruhige Phase", "Wenig angestauter Stress. Deine Resilienz ist noch ${RES[rl].lowercase()} – mehr Erholung tagsüber stärkt sie.")
            cl == 1 && rl >= 2 -> Verdict("IM GLEICHGEWICHT", "Gut abgefedert", "Etwas Stress staut sich an, aber deine Resilienz fängt ihn auf. Plane bewusst Pausen ein.")
            cl == 1 -> Verdict("ACHTUNG", "Stress baut sich auf", "Mäßiger Stress trifft auf wenig Reserven. Früher schlafen und kurze Atemübungen helfen.")
            else -> Verdict("ÜBERLASTET", "Zeit für Erholung", "Viel angestauter Stress diese Woche. Nimm Tempo raus, gönn dir Schlaf und ruhige Abende.")
        }
    }
}

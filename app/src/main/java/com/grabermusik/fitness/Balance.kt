package com.grabermusik.fitness

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Ausgleich: Der kommende Tag antwortet auf den vergangenen. Anstrengend heißt dabei nicht „über Zahl X“,
 * sondern „mehr als bei dir üblich“ – und wie viel es zählt, lernt die App daraus, wie deine nächste Nacht (HRV, Ruhepuls)
 * bisher auf Belastung und auf Stress reagiert hat.
 */
object Balance {
    /** Gelernte Wirkung je Einheit „mehr als üblich“. n = ausgewertete Tag-Nacht-Paare, drop = Tagesform nach anstrengenden Tagen gegenüber den übrigen. */
    data class Learned(val body: Double, val stress: Double, val lag: Double, val n: Int, val drop: Double?, val hardN: Int)
    /** level: 2 sehr anstrengend, 1 anstrengend, 0 normal, −1 ruhig */
    data class State(val load: Double, val level: Int, val body: Double, val stress: Double, val strain: Double?, val usualStrain: Double?, val stressMin: Double?, val usualStress: Double?)

    // Startwerte, bis genug eigene Nächte da sind: Belastung wirkt etwas stärker als Stress, vorgestern noch zu einem Drittel
    private val PRIOR = doubleArrayOf(0.35, 0.22, 0.12)
    private const val TRUST = 25.0    // so viele Tage „Erfahrung“ stecken in den Startwerten

    private fun known(x: Day) = Brain.watchWorn(x) || (x.trimpAll ?: 0.0) > 0
    private class Z(val z: Double, val v: Double, val usual: Double)
    private fun z(d: AppData, k: String, floor: Double, f: (Day) -> Double?): Z? {
        val v = d.days[k]?.takeIf { known(it) }?.let(f) ?: return null
        val h = (1L..28L).mapNotNull { n -> d.days[dateMinus(k, n)]?.takeIf { known(it) }?.let(f) }
        if (h.size < 7) return null
        val m = h.average(); val sd = sqrt(h.sumOf { (it - m) * (it - m) } / h.size)
        return Z(((v - m) / maxOf(sd, floor)).coerceIn(-2.5, 3.0), v, m)
    }
    private fun strainZ(d: AppData, k: String) = z(d, k, 1.5) { Insights.strain(it.trimpAll) }
    private fun kcalZ(d: AppData, k: String) = z(d, k, 80.0) { it.activeKcal }
    private fun stressZ(d: AppData, k: String) = z(d, k, 20.0) { it.stressNet }
    private fun bodyZ(d: AppData, k: String): Double? = listOfNotNull(strainZ(d, k)?.z, kcalZ(d, k)?.z).takeIf { it.isNotEmpty() }?.average()

    @Volatile private var memo: Pair<Map<String, Day>, Learned>? = null
    fun learn(d0: AppData): Learned {
        val d = Situ.stored(d0)
        memo?.let { if (it.first === d.days || it.first == d.days) return it.second }
        val e = Eff(d.settings, d); val t = today()
        // Antwort der Nacht: HRV hoch und Ruhepuls tief heißt gut erholt – unabhängig von der Punkteformel der App
        val hrv = (0L..120L).associate { dateMinus(t, it).let { k -> k to d.days[k]?.let { x -> e.hrv(x) } } }; val rhr = (0L..120L).associate { dateMinus(t, it).let { k -> k to d.days[k]?.let { x -> e.rhr(x) } } }
        fun rel(m: Map<String, Double?>, k: String, floor: Double): Double? { val v = m[k] ?: return null; val h = (1L..28L).mapNotNull { m[dateMinus(k, it)] }; if (h.size < 7) return null
            val a = h.average(); return ((v - a) / maxOf(sqrt(h.sumOf { (it - a) * (it - a) } / h.size), floor)).coerceIn(-3.0, 3.0) }
        val body = (1L..121L).associate { dateMinus(t, it).let { k -> k to bodyZ(d, k) } }
        val xs = mutableListOf<DoubleArray>(); val ys = mutableListOf<Double>(); val hard = mutableListOf<Double>(); val other = mutableListOf<Double>()
        for (n in 0L..118L) { val night = dateMinus(t, n); val k = dateMinus(night, 1)
            if (Situ.sickDay(d, night) || Situ.nightPending(d, night)) continue
            val b = body[k] ?: continue; val s = stressZ(d, k)?.z ?: 0.0; val b2 = body[dateMinus(k, 1)] ?: 0.0
            d.days[night]?.form?.let { f -> if (maxOf(b, s) >= 1.0) hard += f.toDouble() else other += f.toDouble() }
            val r = listOfNotNull(rel(hrv, night, 4.0), rel(rhr, night, 1.5)?.let { -it }).takeIf { it.isNotEmpty() }?.average() ?: continue
            xs += doubleArrayOf(b, s, b2); ys += -r }
        // Ausgleichsrechnung, die bei den Startwerten beginnt und mit jedem Tag mehr dir folgt
        val a = Array(3) { i -> DoubleArray(4) { j -> if (j < 3) xs.sumOf { it[i] * it[j] } + (if (i == j) TRUST else 0.0) else xs.indices.sumOf { xs[it][i] * ys[it] } + TRUST * PRIOR[i] } }
        for (i in 0..2) { val p = a[i][i]; for (j in i..3) a[i][j] /= p; for (r in 0..2) if (r != i) { val q = a[r][i]; for (j in i..3) a[r][j] -= q * a[i][j] } }
        fun w(i: Int, hi: Double) = a[i][3].let { if (it.isFinite()) it else PRIOR[i] }.coerceIn(0.05, hi)
        val out = Learned(w(0, 0.8), w(1, 0.8), w(2, 0.4), xs.size, if (hard.size >= 5 && other.size >= 10) hard.average() - other.average() else null, hard.size)
        memo = d.days to out
        return out
    }

    /** Wie der Tag vor [date] im Vergleich zu deinem Üblichen war. null = nicht genug gemessen, dann ändert sich nichts. */
    fun state(d0: AppData, date0: String = today()): State? {
        // läuft der Tag nach Mitternacht weiter, ist der „Vortag“ der Tag vor dem laufenden
        val date = if (d0.day(date0).carry) dateMinus(date0, 1) else date0
        val d = Situ.stored(d0); val k = dateMinus(date, 1)
        val b = bodyZ(d, k); val sz = stressZ(d, k); if (b == null && sz == null) return null
        val l = learn(d); val st = strainZ(d, k)
        val load = (l.body * (b ?: 0.0) + l.stress * (sz?.z ?: 0.0) + l.lag * (bodyZ(d, dateMinus(k, 1)) ?: 0.0)) / PRIOR[0]
        val lv = when { load >= 1.4 -> 2; load >= 0.7 -> 1; load <= -0.7 -> -1; else -> 0 }
        return State(load, lv, b ?: 0.0, sz?.z ?: 0.0, st?.v, st?.usual, sz?.v, sz?.usual)
    }

    /** Darf es nach einem ruhigen Tag mehr sein? Nur wenn der Körper bereit ist – Ruhe wegen Krankheit ist kein Freibrief. */
    private fun ready(d: AppData, date: String): Boolean { val c = if (d.day(date).carry) dateMinus(date, 1) else date
        return (d.day(date).form ?: 0) >= 70 && Scores.monitor(d, date).level == 0 &&
            // Nach einer vollen Woche oder solange die Erholung noch läuft, gibt ein einzelner ruhiger Tag kein grünes Licht
            (date != today() || Insights.status(d).let { it.recoveryH < 12 && it.name !in setOf("Viel trainiert", "Überlastung", "Angestrengt") }) && (0L..2L).none { Situ.sickDay(d, dateMinus(c, it)) } }
    fun level(d: AppData, date: String = today()): Int { if (!d.settings.adaptGoals) return 0; val l = state(d, date)?.level ?: return 0; return if (l < 0 && !ready(d, date)) 0 else l }
    fun factor(d: AppData, date: String = today()) = when (level(d, date)) { 2 -> 0.8; 1 -> 0.9; -1 -> 1.1; else -> 1.0 }

    fun text(d: AppData, date: String = today()): String? {
        val lv = level(d, date); if (lv == 0) return null; val s = state(d, date) ?: return null
        val st = s.stressMin != null && s.usualStress != null && s.stress > 0.7 && s.stress >= s.body
        val num = if (st) "${s.stressMin!!.roundToInt()} min Stress, sonst ${s.usualStress!!.roundToInt()}" else if (s.strain != null && s.usualStrain != null && s.strain.de(0) != s.usualStrain.de(0)) "Belastung ${s.strain.de(1)}, sonst ${s.usualStrain.de(1)}" else null
        val day = if (date == today()) "Gestern" else "Der Vortag"
        return if (lv > 0) "$day war ${if (lv == 2) "sehr " else ""}anstrengend${num?.let { " ($it)" } ?: ""} – ${if (date == today()) "heute" else "danach"} ruhiger"
        else "$day war ruhig${num?.takeIf { !st }?.let { " ($it)" } ?: ""} und du bist erholt – ${if (date == today()) "heute" else "danach"} darf es mehr sein"
    }

    /** Was die App über deine Erholung gelernt hat, in Worten. */
    fun insight(d: AppData): String {
        val l = learn(d)
        if (l.n < 14) return "Ich lerne noch, wie du auf anstrengende Tage reagierst (${l.n} von 14 Tagen). Bis dahin gelten vorsichtige Startwerte."
        val who = when { l.stress > l.body * 1.3 -> "Stress belastet deine nächste Nacht stärker als Training."; l.body > l.stress * 1.8 -> "Training belastet deine nächste Nacht stärker als Stress."; else -> "Training und Stress belasten deine nächste Nacht ähnlich stark." }
        val lag = if (l.lag > 0.2) " Harte Tage spürst du oft noch zwei Tage später." else ""
        val drop = l.drop?.let { if (it <= -2) " Nach anstrengenden Tagen liegt deine Tagesform im Schnitt ${abs(it).roundToInt()} Punkte niedriger." else if (it >= 2) " Deine Tagesform hält auch nach anstrengenden Tagen gut mit." else " Deine Tagesform ändert sich nach anstrengenden Tagen kaum." } ?: ""
        return who + lag + drop + " Gelernt aus ${l.n} Tagen."
    }
}

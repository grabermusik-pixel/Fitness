package com.grabermusik.fitness

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Die Analyse-Engine der App: verknüpft alle Werte miteinander und lernt aus deinen eigenen Tagen.
 *
 *  1. Lernen  – für jeden Zielwert (Tagesform, Schlafwert, HRV, Ruhepuls, Tiefschlaf) ein eigenes Modell:
 *               Was am Tag passiert ist (Belastung, Stress, Bettzeit, Tagschlaf, Tags …) → Wirkung am nächsten Morgen.
 *               Ein Zusammenhang zählt nur, wenn das Modell neue Tage besser vorhersagt als der bloße Durchschnitt.
 *  2. Erklären – was den heutigen Wert bewegt hat (Beitrag jedes Auslösers in Punkten) und welche Muster zusammenpassen
 *               (z. B. Temperatur hoch + Ruhepuls hoch + HRV tief = der Körper kämpft mit etwas).
 *  3. Vorhersagen – Tagesform morgen und was daran drehen würde. Jede Vorhersage wird gespeichert und später
 *               mit dem echten Wert verglichen: die Engine prüft sich selbst.
 *  4. Datenqualität – Tage ohne Uhr gelten nicht als „faul“: fehlende Messungen werden als fehlend behandelt.
 *
 * Alles läuft auf dem Handy, ohne Internet. Es ist keine Sprach-KI, sondern lernende Statistik über deine Daten.
 */
object Brain {
    class Var(val name: String, val unit: String, val watch: Boolean = false, val binary: Boolean = false, val f: (AppData, Day, Day) -> Double?)
    class Target(val name: String, val unit: String, val higherIsBetter: Boolean, val f: (AppData, Day) -> Double?)

    private val zone: ZoneId get() = ZoneId.systemDefault()
    /** Wurde die Uhr an dem Tag getragen? Sonst sind Schritte, Belastung und Stress keine Null, sondern unbekannt. */
    fun watchWorn(d: Day) = d.hourHr.count { it > 0 } >= 5 || d.hourSteps.count { it > 0 } >= 4
    private fun lateBed(n: Day): Double? = Situ.bed(n)?.minus(23.0)
    private fun eveningWorkout(a: AppData, d: Day): Double {
        val day = LocalDate.parse(d.date)
        return if (a.workouts.any { w -> val z = Instant.ofEpochMilli(w.start + (w.durationMin * 60000).toLong()).atZone(zone); z.toLocalDate() == day && z.hour >= 19 && w.durationMin >= 15 }) 1.0 else 0.0
    }

    val VARS: List<Var> = listOf(
        Var("Belastung", "Punkte", watch = true) { _, d, _ -> Insights.strain(d.trimpAll) },
        Var("Aktive Kalorien", "100 kcal") { _, d, _ -> d.activeKcal?.div(100) },
        Var("Schritte", "1.000", watch = true) { _, d, _ -> d.steps?.div(1000.0) },
        Var("Stress tagsüber", "Std.", watch = true) { _, d, _ -> d.stressNet?.div(60) },
        Var("Erholung tagsüber", "Std.", watch = true) { _, d, _ -> d.recoveryMin?.div(60) },
        Var("Späte Bettzeit", "Std.") { _, _, n -> lateBed(n) },
        Var("Tagschlaf", "30 Min.") { a, d, _ -> Daily.napTotal(a, d.date) / 30.0 },
        Var("Training am Abend", "ja", binary = true) { a, d, _ -> maxOf(eveningWorkout(a, d), if ("Training am Abend" in a.journal[d.date].orEmpty()) 1.0 else 0.0) },
    ) + Insights.HABITS.filter { it != "Training am Abend" && it != "Nickerchen" }.map { h ->
        // Tags: nur Tage mit Tagebuch-Eintrag zählen als „nein“ – sonst unbekannt
        Var(h, "ja", binary = true) { a, d, _ -> a.journal[d.date]?.let { if (h in it) 1.0 else 0.0 } }
    }

    val TARGETS: List<Target> = listOf(
        Target("Tagesform", "Punkte", true) { _, n -> n.form?.toDouble() },
        Target("Schlafwert", "Punkte", true) { _, n -> n.sleepScore?.toDouble() },
        Target("HRV", "ms", true) { a, n -> Eff(a.settings, a).hrv(n) },
        Target("Ruhepuls", "Schläge", false) { a, n -> Eff(a.settings, a).rhr(n) },
        Target("Tiefschlaf", "Min.", true) { a, n -> Eff(a.settings, a).deep(n) },
    )

    data class Link(val cause: String, val target: String, val effect: Double, val unit: String, val perText: String, val good: Boolean, val n: Int)
    class Fit(val target: Target, val vars: List<Var>, val coef: DoubleArray, val mean: DoubleArray, val sd: DoubleArray, val b: Double,
              val n: Int, val maeModel: Double, val maeBase: Double) {
        /** Das Modell taugt nur, wenn es neue Tage besser trifft als der Durchschnitt */
        val ok get() = maeModel < maeBase * 0.97
        val skill get() = if (maeBase > 0) (1 - maeModel / maeBase).coerceIn(0.0, 1.0) else 0.0
    }

    private fun solve(A: Array<DoubleArray>, b: DoubleArray): DoubleArray {
        val n = b.size; val m = Array(n) { i -> A[i].copyOf() + b[i] }
        for (c in 0 until n) {
            var p = c; for (r in c + 1 until n) if (abs(m[r][c]) > abs(m[p][c])) p = r
            val t = m[c]; m[c] = m[p]; m[p] = t
            if (abs(m[c][c]) < 1e-12) continue
            for (r in 0 until n) if (r != c) { val f = m[r][c] / m[c][c]; for (q in c..n) m[r][q] -= f * m[c][q] }
        }
        return DoubleArray(n) { if (abs(m[it][it]) < 1e-12) 0.0 else m[it][n] / m[it][it] }
    }

    private fun raw(a: AppData, v: Var, d: Day, n: Day): Double? = if (v.watch && !watchWorn(d)) null else v.f(a, d, n)?.takeIf { it.isFinite() }

    fun fit(a: AppData, t: Target, days: Int = 150): Fit? {
        val rows = mutableListOf<Pair<List<Double?>, Double>>()
        var dd = LocalDate.now().minusDays(days.toLong())
        while (dd.isBefore(LocalDate.now())) {
            val d = a.days[dd.toString()]; val n = a.days[dd.plusDays(1).toString()]; dd = dd.plusDays(1)
            if (d == null || n == null) continue
            // durchgemachte Nächte sind Ausreißer mit gesetzten Werten – daraus soll die Analyse keine Zusammenhänge lernen
            if (n.date in a.noSleep || d.date in a.noSleep) continue
            val y = t.f(a, n)?.takeIf { it.isFinite() } ?: continue
            val x = VARS.map { raw(a, it, d, n) }
            if (x.count { it != null } >= 3) rows += x to y
        }
        if (rows.size < 21) return null
        val keep = VARS.indices.filter { j -> val v = rows.mapNotNull { it.first[j] }
            v.size >= maxOf(10.0, rows.size * 0.3) && (if (VARS[j].binary) v.count { it > 0.5 } >= 3 && v.count { it < 0.5 } >= 3 else (v.max() - v.min()) > 1e-6) }
        if (keep.isEmpty()) return null
        val k = keep.size; val vs = keep.map { VARS[it] }
        val mean = DoubleArray(k) { j -> rows.mapNotNull { it.first[keep[j]] }.average() }
        val sd = DoubleArray(k) { j -> val v = rows.mapNotNull { it.first[keep[j]] }; sqrt(v.sumOf { (it - mean[j]) * (it - mean[j]) } / v.size).coerceAtLeast(1e-6) }
        val X = rows.map { r -> DoubleArray(k) { j -> r.first[keep[j]]?.let { (it - mean[j]) / sd[j] } ?: 0.0 } }   // fehlend = Durchschnitt
        val Y = rows.map { it.second }
        fun train(nn: Int): Pair<DoubleArray, Double> {
            val ym = Y.take(nn).average(); val A = Array(k) { DoubleArray(k) }; val b = DoubleArray(k)
            for (i in 0 until nn) for (p in 0 until k) { b[p] += X[i][p] * (Y[i] - ym); for (q in 0 until k) A[p][q] += X[i][p] * X[i][q] }
            for (p in 0 until k) A[p][p] += 4.0 + k
            return solve(A, b) to ym
        }
        // Prüfen auf dem jüngsten Viertel, das beim Lernen nicht benutzt wird
        val cut = (rows.size * 0.75).toInt()
        val (w0, y0) = train(cut)
        val test = cut until rows.size
        val maeM = test.map { i -> abs(y0 + (0 until k).sumOf { X[i][it] * w0[it] } - Y[i]) }.average()
        val maeB = test.map { i -> abs(y0 - Y[i]) }.average()
        val (w, ym) = train(rows.size)
        return Fit(t, vs, w, mean, sd, ym, rows.size, maeM, maeB)
    }

    /** Gelernte Zusammenhänge: Ursache → Wirkung am nächsten Morgen, stärkste zuerst */
    fun links(a: AppData, fits: List<Fit>): List<Link> = fits.filter { it.ok }.flatMap { f ->
        f.vars.indices.mapNotNull { j ->
            val v = f.vars[j]
            // Wirkung: bei Tags „ja statt nein“, sonst eine typische Schwankung des Auslösers
            val eff = if (v.binary) f.coef[j] / f.sd[j] else f.coef[j]
            val min = when (f.target.name) { "Tiefschlaf" -> 4.0; "HRV" -> 1.5; "Ruhepuls" -> 0.8; else -> 1.5 }
            if (abs(eff) < min) null
            else Link(v.name, f.target.name, eff, f.target.unit, if (v.binary) "an Tagen damit" else if (v.name == "Späte Bettzeit") "je ${dur(f.sd[j] * 60)} später" else "bei ${show(v, f.sd[j])} mehr", (eff > 0) == f.target.higherIsBetter, f.n)
        }
    }.sortedByDescending { abs(it.effect) / when (it.target) { "Tiefschlaf" -> 4.0; "Ruhepuls" -> 0.8; else -> 1.5 } }

    private fun fmt(v: Double) = if (abs(v) >= 10) v.roundToInt().toString() else ((v * 10).roundToInt() / 10.0).toString().replace('.', ',')

    /** Wert in lesbarer Einheit: „30 min“ statt „1,0 30 Min.“, „7.300“ statt „7,3 1.000“ */
    private fun show(v: Var, x: Double) = when (v.unit) { "30 Min." -> dur(x * 30); "1.000" -> "${(x * 1000 / 100).roundToInt() * 100}".toInt().de() + " Schritte"; "100 kcal" -> "${(x * 100).roundToInt().de()} kcal"; "Std." -> if (v.name == "Späte Bettzeit") Insights.clock(x + 23) + " Uhr" else dur(x * 60); else -> "${fmt(x)} ${v.unit}" }

    data class Driver(val name: String, val points: Double, val value: String)
    /** Was hat den heutigen Wert bewegt? Beitrag jedes Auslösers von gestern, in Einheiten des Zielwerts. */
    fun drivers(a: AppData, f: Fit, date: String = today()): List<Driver> {
        val n = a.day(date); val d = a.day(dateMinus(date, 1))
        return f.vars.indices.mapNotNull { j -> val v = f.vars[j]; val x = raw(a, v, d, n) ?: return@mapNotNull null
            val pts = (x - f.mean[j]) / f.sd[j] * f.coef[j]
            if (abs(pts) < 0.8) null else Driver(v.name, pts, if (v.binary) (if (x > 0.5) "ja" else "nein") else "${show(v, x)} (üblich ${show(v, f.mean[j])})")
        }.sortedByDescending { abs(it.points) }
    }

    // ---------------- Muster erkennen: mehrere Werte gemeinsam deuten
    data class Finding(val title: String, val text: String, val evidence: List<String>, val level: Int, val route: String? = null)   // level 2 wichtig, 1 Hinweis, 0 gut

    private fun z(v: Double?, hist: List<Double>): Double? {
        if (v == null || hist.size < 7) return null
        val m = hist.average(); val s = sqrt(hist.sumOf { (it - m) * (it - m) } / hist.size).coerceAtLeast(1e-6)
        return (v - m) / s
    }
    private fun hist(a: AppData, date: String, f: (Day) -> Double?) = (1L..30L).mapNotNull { a.days[dateMinus(date, it)]?.let(f)?.takeIf { v -> v.isFinite() } }

    fun findings(a: AppData, links: List<Link>, date: String = today()): List<Finding> {
        val e = Eff(a.settings, a); val t = a.day(date); val y = a.day(dateMinus(date, 1))
        val out = mutableListOf<Finding>()
        val hrv = e.hrv(t); val rhr = e.rhr(t); val resp = e.resp(t)
        val zh = z(hrv, hist(a, date) { e.hrv(it) }); val zr = z(rhr, hist(a, date) { e.rhr(it) }); val zp = z(resp, hist(a, date) { e.resp(it) })
        val temp = t.tempDev
        val yStrain = if (watchWorn(y)) Insights.strain(y.trimpAll) else null
        val zs = z(yStrain, hist(a, dateMinus(date, 1)) { d -> if (watchWorn(d)) Insights.strain(d.trimpAll) else null })
        val zst = z(if (watchWorn(y)) y.stressNet else null, hist(a, dateMinus(date, 1)) { d -> if (watchWorn(d)) d.stressNet else null })
        fun n1(v: Double) = ((v * 10).roundToInt() / 10.0).toString().replace('.', ',')
        fun ev(name: String, v: Double?, unit: String, zz: Double?) = if (v == null || zz == null) null else "$name ${if (unit == "/min") n1(v) else v.roundToInt().toString()} $unit, ${if (zz >= 2) "deutlich höher als" else if (zz >= 0.7) "höher als" else if (zz <= -2) "deutlich niedriger als" else if (zz <= -0.7) "niedriger als" else "wie"} üblich"

        // 1) Körper kämpft mit etwas: Temperatur + Herz/Atmung zeigen gemeinsam in dieselbe Richtung
        val body = listOf((zr ?: 0.0) >= 1.0, (zh ?: 0.0) <= -1.0, (zp ?: 0.0) >= 1.0).count { it }
        // Die Stufe kommt vom Health Radar, damit beide dasselbe sagen – hier wird nur erklärt, woran es liegt
        val radar = Scores.monitor(a, date).level
        val warm = if (temp != null && temp >= 0.4) (1L..6L).takeWhile { (a.days[dateMinus(date, it)]?.tempDev ?: 0.0) >= 0.4 }.count() + 1 else 0
        val evid = listOfNotNull(temp?.let { "Temperatur ${if (it >= 0) "+" else "−"}${n1(abs(it))} °C" }, ev("Ruhepuls", rhr, "bpm", zr), ev("HRV", hrv, "ms", zh), ev("Atmung", resp, "/min", zp))
        when {
            radar >= 2 && temp != null && temp >= 0.3 && body >= 1 ->
                out += Finding("Dein Körper arbeitet gegen etwas", "Erhöhte Temperatur zusammen mit ${if (body >= 2) "mehreren auffälligen Nachtwerten" else "einem auffälligen Nachtwert"} – das Muster passt zu einem Infekt oder starker Belastung. Heute schonen, viel trinken, früh schlafen.", evid, 2, "monitor")
            radar >= 2 && warm >= 3 ->
                out += Finding("Temperatur seit $warm Nächten erhöht", "Puls, HRV und Atmung sind noch unauffällig, aber die Temperatur bleibt oben. Das spricht dafür, dass dein Körper mit etwas beschäftigt ist – ruhig angehen, bis sie wieder sinkt.", evid, 2, "monitor")
            radar >= 2 && warm >= 1 ->
                out += Finding("Temperatur deutlich erhöht", "Puls, HRV und Atmung sind noch unauffällig. So eine Abweichung ist trotzdem ein klares Zeichen – heute ruhig angehen und beobachten, ob sie morgen wieder sinkt.", evid, 2, "monitor")
            warm >= 1 ->
                out += Finding(if (body >= 1) "Temperatur leicht erhöht" else "Temperatur erhöht, sonst ruhig", (if (body >= 1) "Ein Nachtwert weicht ebenfalls leicht ab. " else "Puls, HRV und Atmung sind unauffällig. ") + "Oft steckt ein warmes Schlafzimmer, Alkohol oder ein spätes Essen dahinter – beobachten.", evid, 1, "monitor")
            temp == null && radar >= 1 && body < 2 ->
                out += Finding("Temperatur von heute fehlt noch", "Gestern war sie erhöht. Bis der neue Wert da ist, gilt der Befund weiter.", evid, radar, "monitor")
            radar >= 1 || body >= 2 ->
                out += Finding("Nachtwerte auffällig", "Mehrere Werte weichen gleichzeitig von deinem Üblichen ab" + (if (temp != null && temp < 0.3) ", ohne erhöhte Temperatur. Das spricht eher für Belastung oder Stress als für einen Infekt." else ". Heute ruhiger angehen."), evid, maxOf(1, radar), if (radar >= 1) "monitor" else "form")
        }

        // 2) Training wirkt nach
        if ((zs ?: 0.0) >= 1.0 && ((zh ?: 0.0) <= -0.7 || (zr ?: 0.0) >= 0.7))
            out += Finding("Das Training von gestern wirkt nach", "Gestern war die Belastung deutlich höher als üblich, heute Nacht hat dein Körper daran gearbeitet. Ein lockerer Tag hilft der Anpassung.",
                listOfNotNull(yStrain?.let { "Belastung gestern ${n1(it)} Punkte" }, ev("HRV", hrv, "ms", zh), ev("Ruhepuls", rhr, "bpm", zr)), 1, "belastung")

        // 3) Gewohnheiten von gestern, deren Wirkung bei dir gelernt ist
        val tagsY = a.journal[y.date].orEmpty()
        links.filter { it.cause in tagsY && !it.good && it.target in setOf("Tagesform", "HRV", "Schlafwert") }.groupBy { it.cause }.entries.take(2).forEach { (c, ls) ->
            out += Finding("„$c“ gestern", "Bei dir hat das messbare Folgen am nächsten Morgen.", ls.map { "${it.target}: ${if (it.effect > 0) "+" else "−"}${fmt(abs(it.effect))} ${it.unit} ${it.perText} (aus ${it.n} Tagen)" }, 1, "brain") }

        // 4) Später Abend
        val late = lateBed(t); val usual = hist(a, date) { lateBed(it) }
        if (late != null && usual.size >= 7 && late - usual.average() >= 1.0 && (t.sleepScore ?: 100) < 75)
            out += Finding("Später ins Bett als sonst", "Du bist rund ${n1(late - usual.average())} Std. später eingeschlafen als üblich – das drückt den Schlafwert.",
                listOf("Eingeschlafen ${Insights.clock(t.bedH ?: 0.0)}, üblich ${Insights.clock(usual.average() + 23)}", "Schlafwert ${t.sleepScore}"), 1, "schlaf")

        // 5) Stress nimmt den Schlaf mit
        if ((zst ?: 0.0) >= 1.0 && (t.sleepScore ?: 100) < 75)
            out += Finding("Der Stress von gestern steckt im Schlaf", "Gestern gab es deutlich mehr Stress als üblich, die Nacht war unruhiger. Eine Atemübung am Abend hilft beim Herunterfahren.",
                listOfNotNull(y.stressNet?.let { "Stress gestern ${it.roundToInt()} Min." }, "Schlafwert ${t.sleepScore}"), 1, "atem")

        // 5b) Langzeit-Stress über vier Wochen
        if (date >= dateMinus(today(), 1)) Daily.longStress(a)?.takeIf { it.level == 2 }?.let { ls ->
            out += Finding("Stress sammelt sich an", ls.text, ls.parts.map { it.first + ": " + it.second }, 1, "stress") }

        // 6) Schlafdefizit über mehrere Tage
        Daily.sleepDebt(a, date)?.let { (label, min, _) -> if (min >= 120)
            out += Finding("Schlaf fehlt seit Tagen", "Über die letzten zwei Wochen fehlen dir ${hm(min)} Std. Schlaf ($label). Das zieht Tagesform und Energie nach unten.", listOf("Schlafdefizit ${hm(min)} Std."), 1, "schlaf") }

        // 7) Gut erholt
        if (out.none { it.level >= 1 } && (zh ?: 0.0) >= 0.7 && (zr ?: 0.0) <= 0.0)
            out += Finding("Gut erholt", "HRV über deinem Üblichen und ein ruhiger Puls – ein guter Tag für Training oder Anspruchsvolles.", listOfNotNull(ev("HRV", hrv, "ms", zh), ev("Ruhepuls", rhr, "bpm", zr)), 0, "form")

        // 8) Einbruch ohne erkennbaren Auslöser → nachfragen statt raten
        val avg = (1L..7L).mapNotNull { a.days[dateMinus(date, it)]?.form }.takeIf { it.size >= 4 }?.average()
        if (out.none { it.level >= 1 } && avg != null && t.form != null && avg - t.form >= 8)
            out += Finding("Tagesform tiefer – Auslöser unklar", "In den Messwerten finde ich keinen klaren Grund. Markiere, was gestern anders war, dann lerne ich den Zusammenhang.",
                listOf("Tagesform ${t.form}, Ø 7 Tage ${avg.roundToInt()}"), 1, "heute")
        if (out.isEmpty()) out += Finding("Alles im üblichen Rahmen", "Keine auffälligen Muster in deinen Werten.", emptyList(), 0)
        return out.sortedByDescending { it.level }
    }

    // ---------------- Vorhersage für morgen + was daran dreht
    data class Lever(val text: String, val delta: Double)
    data class Tomorrow(val form: Int, val levers: List<Lever>, val basis: String)
    fun tomorrow(a: AppData, f: Fit): Tomorrow? {
        if (f.target.name != "Tagesform" || !f.ok) return null
        val d = a.day(today()); val yN = a.day(today())   // Bettzeit von heute Nacht noch unbekannt → übliche Bettzeit
        var y = f.b; var known = 0
        // Mittags ist der Tag noch nicht vorbei: Was sich über den Tag ansammelt (Schritte, Belastung, Stress …), wird bis zum Abend
        // mit deinem üblichen Tempo ergänzt – sonst sieht jeder Vormittag wie ein Ruhetag aus
        val now = java.time.LocalTime.now().let { it.hour + it.minute / 60.0 }; val wake = (d.wakeH ?: 7.0).coerceIn(0.0, 20.0)
        val done = if (d.carry) 1.0 else ((now - wake) / (maxOf(22.0, wake + 12).coerceAtMost(24.0) - wake)).coerceIn(0.0, 1.0)
        f.vars.indices.forEach { j -> val v = f.vars[j]
            val x0 = if (v.name == "Späte Bettzeit" || (v.name == "Training am Abend" && done < 0.95 && (v.f(a, d, yN) ?: 0.0) < 0.5)) null else raw(a, v, d, yN)
            val x = if (x0 != null && !v.binary && v.name != "Tagschlaf") x0 + f.mean[j] * (1 - done) else x0
            if (x != null) { y += (x - f.mean[j]) / f.sd[j] * f.coef[j]; known++ } }
        val lev = f.vars.indices.mapNotNull { j -> val v = f.vars[j]; val per = f.coef[j] / f.sd[j]
            when {
                v.name == "Späte Bettzeit" && abs(per) >= 1 -> Lever("1 Std. früher ins Bett", -per)
                v.name == "Belastung" && abs(per * 4) >= 1 -> Lever("Training mit +4 Punkten Belastung", per * 4)
                v.binary && abs(per) >= 1.5 && a.journal[today()].orEmpty().none { it == v.name } -> Lever(v.name, per)
                else -> null
            } }.sortedByDescending { abs(it.delta) }.take(4)
        return Tomorrow(y.roundToInt().coerceIn(0, 100), lev, "$known von ${f.vars.size} Auslösern von heute bekannt")
    }

    /** Vorhersage speichern und später mit dem echten Wert vergleichen – die Engine prüft sich selbst. */
    fun logPrediction(a: AppData): AppData {
        val f = fit(a, TARGETS[0]) ?: return a
        val p = tomorrow(a, f) ?: return a
        val key = LocalDate.now().plusDays(1).toString()
        if (a.brainLog[key] == p.form) return a
        return a.copy(brainLog = (a.brainLog + (key to p.form)).entries.sortedBy { it.key }.takeLast(90).associate { it.key to it.value })
    }
    data class Accuracy(val n: Int, val mae: Double, val naive: Double)
    fun accuracy(a: AppData): Accuracy? {
        val pairs = a.brainLog.mapNotNull { (k, p) -> if (k >= today()) null else a.days[k]?.form?.let { act -> Triple(p, act, a.days[dateMinus(k, 1)]?.form) } }
        if (pairs.size < 5) return null
        // Vergleich: „morgen wie heute“ als einfachste Vorhersage
        return Accuracy(pairs.size, pairs.map { abs(it.first - it.second).toDouble() }.average(), pairs.mapNotNull { it.third?.let { y -> abs(y - it.second).toDouble() } }.takeIf { it.isNotEmpty() }?.average() ?: 0.0)
    }

    // ---------------- Datenqualität
    data class Quality(val text: String, val ok: Boolean)
    fun quality(a: AppData): List<Quality> {
        val last30 = (1L..30L).mapNotNull { a.days[dateMinus(today(), it)] }
        val worn = last30.count { watchWorn(it) }
        val temp = last30.count { it.tempDev != null }
        val tags = (1L..30L).count { a.journal[dateMinus(today(), it)] != null }
        val nights = last30.count { it.sleepScore != null }
        return listOf(
            Quality("Uhr getragen an $worn von ${last30.size} Tagen" + if (worn < last30.size * 0.6) " – Belastung, Schritte und Stress zählen nur an diesen Tagen" else "", worn >= last30.size * 0.6),
            Quality("Nächte mit Schlafwert: $nights von ${last30.size}", nights >= last30.size * 0.8),
            Quality("Körpertemperatur in $temp von ${last30.size} Nächten", temp >= last30.size * 0.6),
            Quality("Tagebuch an $tags von 30 Tagen" + if (tags < 10) " – je öfter du markierst, desto genauer werden die Zusammenhänge" else "", tags >= 10),
        )
    }

    class Report(val findings: List<Finding>, val links: List<Link>, val drivers: List<Driver>, val tomorrow: Tomorrow?, val fits: List<Fit>, val accuracy: Accuracy?, val quality: List<Quality>)
    fun analyze(a: AppData): Report {
        // Läuft der Tag nach Mitternacht weiter, geht es noch um gestern – und gestern darf nicht doppelt in den Daten stehen
        val s = Situ.stored(a); val dt = Situ.currentDate(a)
        val fits = TARGETS.mapNotNull { try { fit(s, it) } catch (_: Exception) { null } }
        val ls = links(s, fits)
        val form = fits.firstOrNull { it.target.name == "Tagesform" }
        return Report(findings(s, ls, dt), ls, form?.takeIf { it.ok }?.let { drivers(s, it, dt) }.orEmpty(), form?.let { tomorrow(a, it) }, fits, accuracy(a), quality(a))
    }
}

package com.grabermusik.fitness

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Lernende Auswertung direkt auf dem Handy:
 * 1. Ridge-Regression: welche deiner Verhaltensweisen die Tagesform und den Schlaf am nächsten Tag verändern.
 * 2. Vorhersage der Tagesform für morgen, je nach heutiger Belastung.
 * 3. Gewichtstrend per Regression mit Prognose zum Ziel.
 * 4. Empfehlungen, deren Reihenfolge aus deinem Feedback (👍/👎) lernt.
 */
object Coach {
    // ---------------- Merkmale eines Tages (Verhalten am Tag d, Wirkung am Morgen d+1)
    data class Feature(val name: String, val unit: String, val f: (AppData, Day, Day) -> Double?)

    private val BASE = listOf(
        // Tage ohne Uhr sind unbekannt, nicht „keine Belastung“
        Feature("Belastung", "Punkte", { _, d, _ -> if (Brain.watchWorn(d)) Insights.strain(d.trimpAll) else null }),
        Feature("Stress tagsüber", "Std.", { _, d, _ -> if (Brain.watchWorn(d)) d.stressNet?.div(60) else null }),
        Feature("Schritte", "1.000", { _, d, _ -> if (Brain.watchWorn(d)) d.steps?.div(1000.0) else null }),
        Feature("Späte Bettzeit", "Std.", { _, _, n -> Situ.bed(n)?.minus(23.0) }),
        Feature("Schlafdauer", "Std.", { a, _, n -> Eff(a.settings, a).sleep(n)?.div(60) }),
    )
    private fun habitFeatures() = Insights.HABITS.map { h -> Feature(h, "ja", { a, d, _ -> a.journal[d.date]?.let { if (h in it) 1.0 else 0.0 } }) }

    data class Effect(val name: String, val perUnit: Double, val unit: String, val impact: Double)
    data class Model(val target: String, val n: Int, val r2: Double, val mae: Double?, val effects: List<Effect>, val coef: DoubleArray, val mean: DoubleArray, val sd: DoubleArray, val intercept: Double, val feats: List<Feature>)

    /** Ridge-Regression mit standardisierten Merkmalen, gelöst über die Normalgleichungen. */
    fun train(data: AppData, target: String = "Tagesform", days: Int = 120, holdout: Int = 0): Model? {
        val feats = (BASE + habitFeatures())
        val rows = mutableListOf<Pair<DoubleArray, Double>>()
        val start = LocalDate.now().minusDays(days.toLong())
        var dd = start
        while (dd.isBefore(LocalDate.now())) {
            val d = data.day(dd.toString()); val n = data.day(dd.plusDays(1).toString())
            val y = (if (target == "Tagesform") n.form else n.sleepScore)?.toDouble()
            dd = dd.plusDays(1)
            if (y == null || n.date in data.noSleep || d.date in data.noSleep) continue
            val x = feats.map { it.f(data, d, n) }
            if (x.take(BASE.size).count { it != null } < 2) continue
            rows += x.map { it ?: Double.NaN }.toDoubleArray() to y
        }
        if (rows.size < 14) return null
        // Merkmale ohne Varianz oder mit zu wenigen Werten weglassen
        val keep = feats.indices.filter { j ->
            val v = rows.map { it.first[j] }.filter { !it.isNaN() }
            v.size >= rows.size * 0.5 && v.size >= 8 && (feats[j].unit != "ja" || (v.count { it > 0.5 } >= 4 && v.count { it < 0.5 } >= 4)) && (v.maxOrNull()!! - v.minOrNull()!!) > 1e-6
        }
        if (keep.isEmpty()) return null
        val fs = keep.map { feats[it] }
        val k = keep.size
        val mean = DoubleArray(k) { j -> rows.map { it.first[keep[j]] }.filter { !it.isNaN() }.average() }
        val sd = DoubleArray(k) { j -> val v = rows.map { it.first[keep[j]] }.filter { !it.isNaN() }; sqrt(v.sumOf { (it - mean[j]) * (it - mean[j]) } / v.size).coerceAtLeast(1e-6) }
        // fehlende Werte = Mittelwert (also 0 nach Standardisierung)
        val X = rows.map { r -> DoubleArray(k) { j -> val v = r.first[keep[j]]; if (v.isNaN()) 0.0 else (v - mean[j]) / sd[j] } }
        val Y = rows.map { it.second }
        val trainN = (X.size - holdout).coerceAtLeast(10)
        fun fit(nn: Int): Pair<DoubleArray, Double> {
            val ym = Y.take(nn).average()
            val A = Array(k) { DoubleArray(k) }; val b = DoubleArray(k)
            for (i in 0 until nn) for (a in 0 until k) { b[a] += X[i][a] * (Y[i] - ym); for (c in 0 until k) A[a][c] += X[i][a] * X[i][c] }
            val lambda = 3.0 + k  // stärkere Glättung bei vielen Merkmalen
            for (a in 0 until k) A[a][a] += lambda
            return solve(A, b) to ym
        }
        val (w, ym) = fit(trainN)
        fun pred(x: DoubleArray, ww: DoubleArray, yy: Double) = yy + x.indices.sumOf { x[it] * ww[it] }
        val mae = if (holdout > 0 && X.size > trainN) (trainN until X.size).map { abs(pred(X[it], w, ym) - Y[it]) }.average() else null
        val (wAll, ymAll) = if (holdout > 0) fit(X.size) else w to ym
        val ssTot = Y.sumOf { (it - ymAll) * (it - ymAll) }
        val ssRes = X.indices.sumOf { val e = Y[it] - pred(X[it], wAll, ymAll); e * e }
        val r2 = if (ssTot > 0) (1 - ssRes / ssTot).coerceIn(0.0, 1.0) else 0.0
        val eff = fs.indices.map { j ->
            val per = wAll[j] / sd[j]
            val impact = if (fs[j].unit == "ja") per else wAll[j]  // Gewohnheit: ja gegen nein; sonst: eine typische Schwankung
            Effect(fs[j].name, per, fs[j].unit, impact)
        }.filter { abs(it.impact) >= 0.5 }.sortedByDescending { abs(it.impact) }
        return Model(target, X.size, r2, mae, eff, wAll, mean, sd, ymAll, fs)
    }

    private fun solve(A: Array<DoubleArray>, b: DoubleArray): DoubleArray {
        val n = b.size; val M = Array(n) { i -> A[i].copyOf() + b[i] }
        for (c in 0 until n) {
            var p = c; for (r in c + 1 until n) if (abs(M[r][c]) > abs(M[p][c])) p = r
            val t = M[c]; M[c] = M[p]; M[p] = t
            if (abs(M[c][c]) < 1e-12) continue
            for (r in 0 until n) if (r != c) { val f = M[r][c] / M[c][c]; for (q in c..n) M[r][q] -= f * M[c][q] }
        }
        return DoubleArray(n) { if (abs(M[it][it]) < 1e-12) 0.0 else M[it][n] / M[it][it] }
    }

    /** Vorhersage der Tagesform für morgen bei verschiedenen Belastungen heute. */
    fun forecast(data: AppData, m: Model): List<Pair<Double, Int>> {
        val d = data.day(today()); val n = data.day(dateMinus(today(), 1)).let { Day(LocalDate.now().plusDays(1).toString(), bedH = it.bedH, sleepMin = Eff(data.settings, data).sleep(data.day(today()))) }
        return listOf(4.0, 8.0, 12.0, 16.0).map { s ->
            val x = DoubleArray(m.feats.size) { j ->
                val raw = if (m.feats[j].name == "Belastung") s else m.feats[j].f(data, d, n)
                if (raw == null) 0.0 else (raw - m.mean[j]) / m.sd[j]
            }
            s to (m.intercept + x.indices.sumOf { x[it] * m.coef[it] }).roundToInt().coerceIn(0, 100)
        }
    }

    /** Wie die heutige Belastung die Tagesform morgen verschiebt, gegenüber einem üblichen Tag. null = kein spürbarer Zusammenhang gelernt.
     *  Die Vorhersage selbst kommt nur aus der Analyse – zwei verschiedene Zahlen für morgen wären verwirrend. */
    fun loadEffect(m: Model): List<Pair<Int, Int>>? { val j = m.feats.indexOfFirst { it.name == "Belastung" }; if (j < 0) return null
        val l = listOf(4, 8, 12, 16).map { it to ((it - m.mean[j]) / m.sd[j] * m.coef[j]).roundToInt() }
        return l.takeIf { x -> x.maxOf { it.second } - x.minOf { it.second } >= 2 } }

    // ---------------- Gewichtstrend
    data class Trend(val perWeek: Double, val now: Double, val etaDays: Int?, val text: String)
    fun weightTrend(data: AppData): Trend? {
        val e = Eff(data.settings, data)
        val pts = (0L..41L).mapNotNull { n -> e.weight(data.day(dateMinus(today(), n)))?.let { -n.toDouble() to it } }
        // Aus wenigen Tagen lässt sich kein Tempo je Woche ablesen: ein halbes Kilo Wasser sähe dann aus wie zwei Kilo pro Woche
        if (pts.size < 4 || pts.maxOf { it.first } - pts.minOf { it.first } < 10) return null
        val mx = pts.map { it.first }.average(); val my = pts.map { it.second }.average()
        val slope = pts.sumOf { (it.first - mx) * (it.second - my) } / pts.sumOf { (it.first - mx) * (it.first - mx) }.coerceAtLeast(1e-6)
        val now = my + slope * (0 - mx)
        val goal = data.goal?.takeIf { it.type == "Gewicht" }?.target
        val eta = if (goal != null && slope != 0.0 && (goal - now) / slope > 0) ((goal - now) / slope).roundToInt() else null
        val pw = slope * 7
        val text = when {
            goal == null -> if (abs(pw) < 0.1) "Gewicht stabil." else "Trend ${if (pw > 0) "+" else "−"}${abs(pw).de(2)} kg pro Woche."
            abs(goal - now) < 0.3 -> "Zielgewicht erreicht – jetzt halten."
            abs(pw) < 0.05 -> "Gewicht stabil. Bis zu deinem Ziel fehlen ${abs(goal - now).de(1)} kg."
            eta != null && eta > 730 -> "Du bewegst dich langsam in Richtung ${goal.de(1)} kg (${if (pw > 0) "+" else "−"}${abs(pw).de(2)} kg/Woche)."
            eta != null -> "Bei diesem Tempo erreichst du ${goal.de(1)} kg in etwa ${(eta / 7.0).roundToInt().coerceAtLeast(1).let { if (it == 1) "1 Woche" else "$it Wochen" }} (${LocalDate.now().plusDays(eta.toLong()).let { "${it.dayOfMonth}.${it.monthValue}.${it.year}" }})."
            else -> "Der Trend geht gerade vom Ziel weg (${if (pw > 0) "+" else "−"}${abs(pw).de(2)} kg/Woche)."
        }
        return Trend(pw, now, eta, text)
    }

    // ---------------- Empfehlungen
    data class Rec(val id: String, val title: String, val text: String, val why: String, val base: Double, val route: String? = null)

    fun recommendations(data: AppData): List<Rec> {
        val out = mutableListOf<Rec>()
        val t = data.day(today())
        val st = Insights.status(data)
        val tg = Insights.strainTarget(data, t.form)
        val model = train(data)
        // Spricht etwas für Schonung, empfiehlt die App nicht gleichzeitig mehr Training
        val tired = st.name in setOf("Überlastung", "Angestrengt"); val radar = Scores.monitor(data, today()).level
        val calm = calmToday(data)
        // Training
        when (st.name) {
            "Überlastung", "Angestrengt" -> out += Rec("ruhetag", "Heute Ruhetag oder locker", "Deine Belastung liegt deutlich über dem Gewohnten. Spaziergang statt Training.", "Trainingszustand: ${st.name}", 0.95, "belastung")
            "Viel trainiert" -> out += Rec("ruhetag", if (t.form != null && t.form >= 70) "Viel trainiert, aber gut erholt" else "Viel trainiert", st.text, "Trainingszustand: Viel trainiert", 0.6, "belastung")
            "Abbau" -> if (!calm) out += Rec("mehrtraining", "Eine Einheit mehr diese Woche", "Du trainierst weniger als sonst. 30 Minuten locker reichen, um die Form zu halten.", "Trainingszustand: Abbau", 0.6, "belastung")
            else -> {}
        }
        if (!tired && radar == 0 && Balance.level(data) <= 0 && Scores.adaptation(data, today()))
            out += Rec("anpassung", "Dein Körper passt sich an", "HRV und Ruhepuls liegen beide unter deinem Schnitt. Sinkt der Ruhepuls mit, ist das meist Anpassung an das Training und keine Erschöpfung. Fühlst du dich gut, kannst du normal trainieren.", "HRV und Ruhepuls der letzten 3 Nächte", 0.7, "belastung")
        val s = Insights.strain(t.trimpAll) ?: 0.0
        Balance.level(data).takeIf { it > 0 }?.let { lv -> out += Rec("ausgleich", if (lv == 2) "Heute bewusst ruhig" else "Heute einen Gang runter", "${Balance.text(data)}. Lockere Bewegung statt hartem Training.", Balance.insight(data), if (lv == 2) 0.9 else 0.72, "belastung") }
        if (s < tg.low && !tired && radar == 0 && Balance.level(data) <= 0 && java.time.LocalTime.now().hour < 20) out += Rec("ziel-belastung", "Belastungsziel heute: ${tg.low.roundToInt()}–${tg.high.roundToInt()}", tg.text + ". Bisher ${s.de(1)}.", "Aus Tagesform und Vortag", 0.55, "belastung")
        if (st.focus.isNotEmpty() && st.focus[0] < 0.5) out += Rec("zone2", "Mehr lockere Ausdauer", "Weniger als die Hälfte deines Trainings war locker. Plane eine ruhige Einheit in Zone 2 ein.", "Belastungsfokus der letzten 4 Wochen", 0.45, "belastung")
        // Befund: Rumpfstabilität, solange sie diese Woche noch zu kurz kam
        Care.active(data).firstOrNull()?.takeIf { radar < 2 && "Rücken" !in Findings.spared(data) }?.let { r -> val since = dateMinus(today(), 6)
            val n = data.gymLog.filter { it.date >= since && it.key.removePrefix("k:") in Care.STABLE }.map { it.date }.distinct().size
            if (n < 3) out += Rec("ruecken", "10 Minuten für einen stabilen Rumpf", "Vierfüßlerstand, Brücke und Unterarmstütz, je 2 Sätze. Diese Woche ${if (n == 0) "noch nicht gemacht" else "an $n von 3 Tagen gemacht"}.", "Dein Befund: ${r.name}", 0.74, "studio") }
        // Schlaf
        Insights.bedtime(data)?.let { b ->
            out += Rec("bett", "Heute zwischen ${Insights.clock(b.from)} und ${Insights.clock(b.to)} schlafen", SleepLearn.tonight(data)?.reason ?: "Für ${hm(b.need)} Std. Schlaf bis ${Insights.clock(b.wake)}.", "Gelernt aus deinen Nächten und Aufstehzeiten", if (b.debt >= 120) 0.85 else 0.55, "schlaf")
        }
        // Gelerntes aus dem Modell: schädlichste Gewohnheit
        model?.effects?.filter { it.unit == "ja" && it.impact < -2 && it.name in AVOIDABLE }?.take(2)?.forEach { e ->
            out += Rec("gewohnheit-${e.name}", "${e.name} meiden", "An Tagen mit „${e.name}“ liegt deine Tagesform danach im Schnitt ${abs(e.impact).roundToInt()} Punkte niedriger.", "Gelernt aus ${model.n} Tagen", 0.7 + (abs(e.impact) / 40).coerceAtMost(0.25), "coach")
        }
        model?.effects?.firstOrNull { it.name == "Späte Bettzeit" && it.perUnit < -1.5 }?.let { e ->
            out += Rec("frueher", "Früher schlafen lohnt sich bei dir", "Jede Stunde später kostet dich etwa ${abs(e.perUnit).roundToInt()} Punkte Tagesform.", "Gelernt aus ${model.n} Tagen", 0.65)
        }
        // Schlaf: gelernte Erkenntnisse mit Vorschlag
        SleepLearn.findings(data).filter { it.tip != null }.take(2).forEach { f ->
            out += Rec("schlaf-${f.title}", f.tip!!, f.text, "Schlafanalyse · ${f.title}", 0.6 + (f.strength / 40).coerceAtMost(0.3), "schlaf")
        }
        // Stress
        val sx = Insights.stress(data)
        if ((sx.stressMin ?: 0.0) > 60 && (sx.stressMin ?: 0.0) > (sx.recoveryMin ?: 0.0)) out += Rec("atmen", "5 Minuten Atemübung", "Heute schon ${sx.stressMin!!.roundToInt()} Minuten Stress. Ruhiges Atmen senkt den Puls messbar.", "Stress tagsüber", 0.75, "atem:Entspannen")
        if (sx.cumulative == "Hoch") out += Rec("erholungswoche", "Eine ruhigere Woche einplanen", sx.cumulativeText, "Kumulativer Stress: ${sx.cumulative}", 0.8, "stress")
        // Körper
        val body = Body.latest(data, 60)
        body["Viszerales Fett"]?.second?.let { if (it >= 10) out += Rec("viszeral", "Bauchfett senken", "Viszerales Fett ${it.de(1)}. Regelmäßige Ausdauer in Zone 2 wirkt hier am stärksten.", "Fitdays-Waage", 0.6, "koerper") }
        Body.recomp(data)?.takeIf { it.lean < -0.5 && it.fat < 0 }?.let { out += Rec("muskeln", "Muskeln schützen", it.text, "Fettmasse und fettfreie Masse der letzten 4 Wochen", 0.7, "koerper") }
        weightTrend(data)?.let { tr -> data.goal?.takeIf { it.type == "Gewicht" }?.let { g -> if (tr.etaDays == null && abs(tr.perWeek) >= 0.05 && abs(g.target - tr.now) >= 0.3) out += Rec("gewicht", "Gewichtsziel aus dem Blick", tr.text, "Regression über 6 Wochen", 0.6, "koerper") } }
        // Biologisches Alter: größter Hebel
        Insights.bioAge(data)?.parts?.firstOrNull { it.years > 0.8 }?.let { p ->
            out += Rec("bio-${p.name}", "Größter Hebel: ${p.name}", "${p.name} (${p.value}) macht dich biologisch etwa ${p.years.de(1)} Jahre älter.", "Biologisches Alter", 0.5, "bioalter")
        }
        if (data.journal[dateMinus(today(), 1)] == null) out += Rec("tagebuch", "Tagebuch für gestern ausfüllen", "Je mehr Tage eingetragen sind, desto genauer lernt die App, was dir guttut.", "Lernt aus deinen Einträgen", 0.4, "tagebuch")
        // Feedback: 👍 hebt, 👎 senkt die Rangfolge dieser Art von Empfehlung
        return out.distinctBy { it.id }.sortedByDescending { score(data, it) }
    }

    /** Gewohnheiten, die du selbst in der Hand hast. „Auftritt meiden“ oder „Krank meiden“ wäre kein sinnvoller Rat. */
    val AVOIDABLE = setOf("Alkohol", "Koffein nach 14 Uhr", "Spät gegessen", "Bildschirm im Bett", "Training am Abend", "Sauna")
    /** Heute eher schonen? Eine Stelle für alle Empfehlungen, damit sie sich nicht widersprechen. */
    fun calmToday(d: AppData): Boolean = (d.day(today()).form ?: 100) < 55 || Scores.monitor(d, today()).level >= 1 || Balance.level(d) > 0 ||
        Insights.status(d).name in setOf("Überlastung", "Angestrengt") || (Care.active(d).isNotEmpty() && "Rückenschmerzen" in d.symptoms[today()].orEmpty())
    /** Heute schon trainiert? Ein Zielbereich ab 0 (Ruhetag) gilt nicht von selbst als Training. */
    fun trainedToday(d: AppData): Boolean { val t = d.day(today()); val tg = Insights.strainTarget(d, t.form)
        return (t.activeMin ?: 0.0) >= 15 || (tg.low > 0 && (Insights.strain(t.trimpAll) ?: 0.0) >= tg.low) }

    fun kind(r: Rec) = r.id.substringBefore('-')
    fun score(data: AppData, r: Rec): Double {
        val fb = (data.recFeedback[kind(r)] ?: 0).toDouble()
        val boost = if (kind(r) in (FOCUS[data.settings.coachFocus] ?: emptySet())) 1.5 else 1.0
        return r.base * boost * (2 / (1 + exp(-fb * 0.6)))
    }

    // ---------------- Briefing: das Wichtigste für genau jetzt
    /** level 2 = dringend (Warnung), 1 = jetzt handeln, 0 = alles gut, nur Einordnung. */
    data class Brief(val kicker: String, val title: String, val text: String, val action: String?, val route: String?, val level: Int)

    fun briefing(d: AppData): Brief {
        val now = java.time.LocalTime.now(); val h = now.hour + now.minute / 60.0
        val t = d.day(today())
        // 1. Warnungen gehen immer vor
        Symptoms.warning(d)?.let { return Brief("Frühwarnung", "Muster wie vor „${it.symptom}“", it.text, "Ansehen", "beschwerden", 2) }
        val mon = Scores.monitor(d, today())
        if (mon.level >= 2) return Brief("Monitor", "Dein Körper kämpft mit etwas", (if (mon.signals.count { it.bad > 1.5 } >= 2) "Mehrere Werte weichen deutlich ab" else "Deine Körpertemperatur ist deutlich oder seit Tagen erhöht") + (mon.looksLike?.let { if (it.startsWith("Möglicher Grund")) ". $it" else " – ähnlich wie bei „$it“" } ?: "") + ". Heute kein hartes Training, viel trinken, früh schlafen.", "Werte ansehen", "monitor", 2)
        val st = Insights.status(d)
        if (st.name == "Überlastung") return Brief("Training", "Du bist überlastet", st.text, "Belastung ansehen", "belastung", 2)
        if (d.trip != null && Jetlag.active(d.trip)) Jetlag.plan(d, d.trip).firstOrNull { it.day == Jetlag.dayIndex(d.trip) }?.let { return Brief("Jetlag-Plan", "Ins Bett ${it.bed}, aufstehen ${it.wake}", "${it.light}. ${it.avoid}.", "Plan öffnen", "jetlag", 1) }

        val goal = Daily.goal(d, "Schritte")
        val steps = (t.steps ?: 0).toDouble()
        val tg = Insights.strainTarget(d, t.form)
        val strain = Insights.strain(t.trimpAll) ?: 0.0
        val bed = Insights.bedtime(d)
        val run = RunCoach.today(d)
        val trained = trainedToday(d)

        // 2. Abend: Schlaf
        val hh = if (h < 4) h + 24 else h; val bf = bed?.let { if (it.from < 12) it.from + 24 else it.from } ?: 0.0; val bt = bed?.let { if (it.to < 12) it.to + 24 else it.to } ?: 0.0
        if (bed != null && hh >= bf - 1.5) {
            val late = hh > bt
            return Brief("Abend", if (late) "Zeit fürs Bett" else "Schlafen zwischen ${Insights.clock(bed.from)} und ${Insights.clock(bed.to)}",
                (SleepLearn.tonight(d)?.reason ?: "Für ${hm(bed.need)} Std. Schlaf bis ${Insights.clock(bed.wake)}.") + if (d.journal[today()] == null && h >= 20) " Trag vorher kurz dein Tagebuch ein." else "", "Schlaf ansehen", "schlaf", if (late) 1 else 0)
        }
        // 3. Morgen: Einordnung der Nacht und Plan für den Tag
        val wake = t.wakeH ?: 7.0
        if (h < wake + 3.5 && t.form != null) {
            val head = when { t.form >= 85 -> "Starker Tag: Tagesform ${t.form}"; t.form >= 70 -> "Guter Tag: Tagesform ${t.form}"; t.form >= 55 -> "Ruhiger angehen: Tagesform ${t.form}"; else -> "Erholungstag: Tagesform ${t.form}" }
            val plan = when {
                t.form < 55 -> "Heute nur leichte Bewegung."
                run != null -> "Geplant: ${run.title}."
                else -> "Belastungsziel ${tg.low.roundToInt()}–${tg.high.roundToInt()}."
            }.let { x -> Balance.text(d)?.takeIf { t.form >= 55 }?.let { "$it. $x" } ?: x }
            val sleepTxt = t.sleepScore?.let { "Schlafwert $it" + (Eff(d.settings, d).sleep(t)?.let { m -> " nach ${hm(m)} Std." } ?: ".") } ?: ""
            return Brief("Guten Morgen", head, listOf(sleepTxt, plan).filter { it.isNotBlank() }.joinToString(" "), if (run != null && t.form >= 55) "Zum Lauf-Coach" else "Warum?", if (run != null && t.form >= 55) "laufcoach" else "form", if (t.form < 55) 1 else 0)
        }
        // 4. Tagsüber: Stress, Bewegung, Training
        if ((t.stressNet ?: 0.0) > 90 && (t.stressNet ?: 0.0) > (t.recoveryMin ?: 0.0) * 1.5)
            return Brief("Jetzt", "Kurz durchatmen", "Schon ${t.stressNet!!.roundToInt()} Minuten Stress heute, kaum Erholung. Drei Minuten ruhiges Atmen senken den Puls.", "Atemübung", "atem:Entspannen", 1)
        val exp = Rhythm.expectedNow(d)
        val prof = Rhythm.profileFor(d)
        if (exp != null && prof != null && steps < exp * 0.7 * Daily.factor(d).coerceAtMost(1.0) && steps < goal && h in 11.0..20.0) {
            val miss = (goal - steps).roundToInt()
            return Brief("Bewegung", "${(exp - steps).roundToInt().de()} Schritte hinter deinem üblichen Stand", "Bis zum Ziel fehlen ${miss.de()}. Ein Spaziergang von ${(miss / 110).coerceIn(10, 90)} Minuten holt das auf.", "Tagesrhythmus", "rhythmus", 1)
        }
        if (!trained && (t.form ?: 0) >= 70 && !calmToday(d) && h in 15.0..19.5 && java.time.LocalDate.now().dayOfWeek.value != d.settings.restDay)
            return Brief("Training", run?.title ?: "Gutes Fenster für Training", "Tagesform ${t.form}. Ziel heute: Belastung ${tg.low.roundToInt()}–${tg.high.roundToInt()}, bisher ${strain.de(1)}. Starte auf der Uhr.", "Training", if (run != null) "laufcoach" else "training", 1)
        if (steps >= goal) return Brief("Heute", "Schrittziel geschafft", "${steps.roundToInt().de()} Schritte." + (if (trained) " Training ist auch erledigt – der Rest des Tages gehört der Erholung." else ""), null, null, 0)
        // 5. Sonst: die wichtigste Empfehlung oder ein ruhiges „alles im Plan“
        recommendations(d).firstOrNull { score(d, it) >= 0.7 }?.let { return Brief("Empfehlung", it.title, it.text, if (it.route != null) "Öffnen" else null, it.route, 1) }
        return Brief("Heute", "Alles im Plan", "${steps.roundToInt().de()} von ${goal.roundToInt().de()} Schritten" + (if (trained) ", Training erledigt." else ", Belastung ${strain.de(1)} von ${tg.low.roundToInt()}–${tg.high.roundToInt()}."), null, null, 0)
    }

    /** Dein Fokus bestimmt, welche Empfehlungen der Coach nach vorn holt. */
    val FOCUS = linkedMapOf(
        "Besser schlafen" to setOf("bett", "schlaf", "frueher", "gewohnheit", "tagebuch"),
        "Fitter werden" to setOf("ziel", "zone2", "mehrtraining", "ruhetag", "bio"),
        "Abnehmen" to setOf("gewicht", "viszeral", "muskeln", "ziel"),
        "Stress senken" to setOf("atmen", "erholungswoche", "bett", "schlaf"),
        "Länger gesund" to setOf("bio", "viszeral", "zone2", "schlaf"),
    )

    // ---------------- Tagesplan: der Coach legt den Tag zurecht
    data class PlanItem(val hour: Double, val title: String, val text: String, val route: String? = null)
    fun dayPlan(d: AppData): List<PlanItem> {
        val out = mutableListOf<PlanItem>()
        val t = d.day(today())
        val (wake, usualBed) = Rhythm.wakeBed(d)
        val bed = Insights.bedtime(d)
        val bedH = (bed?.from ?: usualBed).let { if (it < 12) it + 24 else it }
        val form = t.form
        val tg = Insights.strainTarget(d, form)
        val run = RunCoach.today(d)
        val rest = java.time.LocalDate.now().dayOfWeek.value == d.settings.restDay
        val prof = Rhythm.profileFor(d)
        prof?.let { p -> Rhythm.sitting(p, wake, usualBed)?.let { out += PlanItem(it.from + 0.5, "Bewegungspause", "Zwischen ${it.from} und ${it.to} Uhr sitzt du meist lange. Steh einmal pro Stunde auf.", "rhythmus") } }
        // Trainingszeit: später Nachmittag, mindestens 3 Stunden vor dem Schlafen
        val trainH = minOf(17.5, bedH - 4)
        if (form != null && form < 55) out += PlanItem(trainH, "Erholung statt Training", "Tagesform $form. 30 Minuten spazieren, mehr nicht.", "form")
        else if (rest) out += PlanItem(trainH, "Ruhetag", "Heute ist dein Ruhetag. Lockere Bewegung ist willkommen.")
        else if (trainedToday(d)) { }      // schon erledigt: kein zweites Training vorschlagen
        else if (tg.high <= 6 || (calmToday(d) && run == null)) out += PlanItem(trainH, "Locker bleiben", tg.text + ". Spazieren oder lockeres Radfahren reicht.", "belastung")
        else out += PlanItem(trainH, run?.title ?: "Training", (run?.text ?: "Belastungsziel ${tg.low.roundToInt()}–${tg.high.roundToInt()}. ${tg.text}.") + " Start auf der Uhr.", if (run != null) "laufcoach" else "training")
        out += PlanItem(bedH - 9, "Letzter Kaffee", "Koffein wirkt bis zu 9 Stunden nach.")
        out += PlanItem(bedH - 3, "Letzte große Mahlzeit", "Danach nur noch leicht essen – das hilft dem Tiefschlaf.")
        out += PlanItem(bedH - 1, "Runterfahren", "Licht dimmen, Handy weglegen" + if (d.journal[today()] == null) ", vorher kurz das Tagebuch ausfüllen." else ".", "tagebuch")
        out += PlanItem(bedH, "Schlafen", bed?.let { "Zwischen ${Insights.clock(it.from)} und ${Insights.clock(it.to)} für ${hm(it.need)} Std. bis ${Insights.clock(it.wake)}." } ?: "Zur gewohnten Zeit ins Bett.", "schlaf")
        return out.filter { it.hour > wake }.sortedBy { it.hour }
    }

    /** Was dir heute hilft und was dich bremst – aus den Bausteinen deiner Werte und deinem Tagebuch. */
    data class Factor(val name: String, val text: String, val good: Boolean)
    fun factors(d: AppData): List<Factor> {
        val r = Scores.compute(d, today())
        val out = mutableListOf<Factor>()
        (r.formParts + r.sleepParts).filter { it.weight > 0 }.distinctBy { it.name }.forEach {
            if (it.score >= 85) out += Factor(it.name, it.value, true) else if (it.score < 60) out += Factor(it.name, it.value, false)
        }
        // nur was du gestern wirklich gemacht hast, wirkt heute
        val did = Situ.stored(d).journal[dateMinus(Situ.currentDate(d), 1)].orEmpty()
        Insights.effects(d).filter { it.habit in did }.forEach { e -> val v = e.sleep ?: e.form ?: return@forEach
            if (abs(v) >= 3) out += Factor(e.habit, "${if (v > 0) "+" else "−"}${abs(v).roundToInt()} Punkte an Tagen damit", v > 0) }
        return out
    }

    /** Kurze Zusammenfassung des Tages – für die Coach-Taste auf dem Zifferblatt. */
    fun summary(d: AppData): List<String> {
        val t = d.day(today()); val out = mutableListOf<String>()
        val h = java.time.LocalTime.now().let { it.hour + it.minute / 60.0 }
        t.form?.let { out += "Tagesform $it – ${if (it >= 85) "sehr gut" else if (it >= 70) "gut" else if (it >= 55) "mittel" else "schwach"}." }
        // wichtigstes Muster des Tages aus der Analyse
        try { Brain.analyze(d).findings.firstOrNull { it.level >= 1 }?.let { out += it.title + ". " + it.text } } catch (e: Exception) { }
        t.sleepScore?.let { out += "Schlaf $it" + (t.sleepMin?.let { m -> ", ${hm(m)} Stunden" } ?: "") + "." }
        t.energy?.let { out += "Energie $it Prozent." }
        val g = Daily.goal(d, "Schritte")
        t.steps?.let { s -> out += if (s >= g) "Schrittziel erreicht: ${s.toInt().de()}." else "${s.toInt().de()} Schritte, es fehlen ${(g - s).roundToInt().de()}." }
        Insights.strain(t.trimpAll)?.let { s -> val tg = Insights.strainTarget(d, t.form)
            out += "Belastung ${s.de(1)}, Ziel ${tg.low.roundToInt()} bis ${tg.high.roundToInt()}" + (if (s > tg.high + 1) " – genug für heute." else if (s < tg.low) " – da geht noch etwas." else " – im Ziel.") }
        t.stressNet?.let { if (it > 60) out += "${it.roundToInt()} Minuten Stress, ${(t.recoveryMin ?: 0.0).roundToInt()} Minuten Erholung." }
        try { dayPlan(d).firstOrNull { it.hour >= h }?.let { out += "Als Nächstes um ${Insights.clock(it.hour)}: ${it.title}." } } catch (e: Exception) { }
        if (out.isEmpty()) out += "Noch keine Werte für heute."
        return out
    }
}

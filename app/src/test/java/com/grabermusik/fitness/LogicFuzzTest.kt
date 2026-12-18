package com.grabermusik.fitness

import com.grabermusik.fitness.ui.goalVals
import com.grabermusik.fitness.ui.goalProgress
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

/** Spielt alle Berechnungen mit zufälligen, lückenhaften und extremen Daten durch. */
class LogicFuzzTest {
    private val problems = mutableListOf<String>()

    private fun <T> chk(name: String, seed: Int, f: () -> T): T? = try {
        val r = f()
        val s = r.toString()
        if (s.contains("NaN") || s.contains("Infinity")) problems += "[$seed] $name liefert NaN/Infinity: ${s.take(300)}"
        r
    } catch (e: Throwable) {
        problems += "[$seed] $name stürzt ab: ${e::class.simpleName}: ${e.message?.take(160)} @ ${e.stackTrace.firstOrNull { it.className.contains("grabermusik") }}"
        null
    }

    private fun <T> Random.maybe(p: Double = 0.75, f: () -> T): T? = if (nextDouble() < p) f() else null

    private fun day(r: Random, date: LocalDate, mode: Int): Day {
        val full = mode == 0; val sparse = mode == 1; val extreme = mode == 2
        val p = if (sparse) 0.25 else if (full) 1.0 else 0.7
        fun d(lo: Double, hi: Double) = if (extreme && r.nextDouble() < 0.2) listOf(0.0, hi * 3, -1.0).random(r) else lo + r.nextDouble() * (hi - lo)
        val curveLen = if (extreme) listOf(0, 96, 50).random(r) else 96
        return Day(
            date = date.toString(),
            steps = r.maybe(p) { d(0.0, 25000.0).toLong().coerceAtLeast(0) },
            distanceM = r.maybe(p) { d(0.0, 20000.0) },
            activeKcal = r.maybe(p) { d(0.0, 1500.0) },
            totalKcal = r.maybe(p) { d(1500.0, 4000.0) },
            floors = r.maybe(p) { d(0.0, 40.0) },
            activeMin = r.maybe(p) { d(0.0, 180.0) },
            sleepMin = r.maybe(p) { d(200.0, 600.0) },
            deepMin = r.maybe(p) { d(0.0, 150.0) },
            remMin = r.maybe(p) { d(0.0, 150.0) },
            awakeMin = r.maybe(p) { d(0.0, 120.0) },
            inBedMin = r.maybe(p) { d(250.0, 700.0) },
            wakeUps = r.maybe(p) { r.nextInt(0, 30) },
            sleepMid = r.maybe(p) { d(1.0, 6.0) },
            napMin = r.maybe(0.2) { d(10.0, 150.0) },
            latencyMin = r.maybe(p) { d(0.0, 60.0) },
            restingHr = r.maybe(p) { d(40.0, 80.0) },
            hrv = r.maybe(p) { d(15.0, 120.0) },
            resp = r.maybe(p) { d(10.0, 20.0) },
            weight = r.maybe(p * 0.3) { d(60.0, 110.0) },
            bodyFat = r.maybe(p * 0.3) { d(8.0, 35.0) },
            tempDev = r.maybe(p) { d(-1.5, 1.5) },
            trimp = r.maybe(p) { d(0.0, 400.0) },
            zoneMin = if (r.nextDouble() < p) List(if (extreme) r.nextInt(0, 7) else 5) { d(0.0, 90.0) } else emptyList(),
            stressMin = r.maybe(p) { d(0.0, 400.0) },
            recoveryMin = r.maybe(p) { d(0.0, 400.0) },
            wakeH = r.maybe(p) { d(4.0, 12.0) },
            bedH = r.maybe(p) { listOf(d(21.0, 24.0), d(0.0, 3.0)).random(r) },
            vo2 = r.maybe(p * 0.2) { d(25.0, 60.0) },
            bpSys = r.maybe(0.05) { d(100.0, 160.0) }, bpDia = r.maybe(0.05) { d(60.0, 100.0) },
            hourSteps = if (r.nextDouble() < p) List(if (extreme) listOf(0, 24, 12).random(r) else 24) { r.nextInt(0, 3000) } else emptyList(),
            spo2 = r.maybe(p) { d(88.0, 100.0) },
            stressCurve = if (r.nextDouble() < p) List(curveLen) { r.nextInt(-1, 4) } else emptyList(),
            stressAfterMin = r.maybe(p) { d(0.0, 60.0) },
            hrMin = r.maybe(p) { d(40.0, 60.0) }, hrMax = r.maybe(p) { d(100.0, 190.0) },
            hourHr = if (r.nextDouble() < p) List(if (extreme) listOf(0, 24, 5).random(r) else 24) { if (r.nextDouble() < 0.2) 0.0 else d(50.0, 150.0) } else emptyList(),
            hyp = r.maybe(p) { (1..r.nextInt(1, 110)).map { "WRLD".random(r) }.joinToString("") },
            nightHr = if (r.nextDouble() < p) List(r.nextInt(0, 110)) { r.nextInt(0, 90) } else emptyList(),
            napGuess = r.maybe(0.1) { "15:45–17:10" }, napGuessMin = r.maybe(0.1) { d(20.0, 120.0) },
            hourLoad = if (r.nextDouble() < p) List(24) { d(0.0, 40.0) } else emptyList(),
            hourStress = if (r.nextDouble() < p) List(24) { d(0.0, 60.0) } else emptyList(),
            hourRec = if (r.nextDouble() < p) List(24) { d(0.0, 60.0) } else emptyList(),
            hrDay = r.maybe(p) { d(55.0, 90.0) }, hrNight = r.maybe(p) { d(45.0, 70.0) },
            comp = if (r.nextDouble() < 0.1) mapOf("Fettfreie Masse" to d(50.0, 80.0), "Grundumsatz" to d(1400.0, 2200.0)) else emptyMap(),
        )
    }

    private fun data(seed: Int): AppData {
        val r = Random(seed)
        val mode = seed % 4
        val n = listOf(0, 1, 3, 10, 40, 120).random(r)
        val today = LocalDate.now()
        val days = (0 until n).associate { i -> val dt = today.minusDays(i.toLong()); dt.toString() to day(r, dt, mode) }
            .filter { r.nextDouble() > (if (mode == 1) 0.4 else 0.05) }
        val zone = ZoneId.systemDefault()
        val sports = listOf("Laufen", "Radfahren", "Krafttraining", "Schwimmen", "Gehen", "Intervalle", "E-Bike", "Yoga")
        val workouts = (0 until r.nextInt(0, 40)).map { i ->
            val st = today.minusDays(r.nextLong(0, 60)).atStartOfDay(zone).plusMinutes(r.nextLong(0, 1440)).toInstant().toEpochMilli()
            Workout(id = if (r.nextBoolean()) "hc-$i" else "w$i", sport = sports.random(r), start = st, durationMin = listOf(0.0, 5.0, 30.0, 75.0, 240.0).random(r),
                distanceKm = r.maybe { r.nextDouble() * 30 }, kcal = r.maybe { r.nextDouble() * 900 }, avgHr = r.maybe { 90 + r.nextDouble() * 80 },
                maxHr = r.maybe { 120 + r.nextDouble() * 80 }, source = listOf("Oura", "Pixel Watch (Fitbit)", "Eigene Eingabe").random(r),
                zoneMin = if (r.nextBoolean()) List(5) { r.nextDouble() * 20 } else emptyList())
        }
        val settings = Settings(birthYear = listOf(0, 1985, 2001).random(r), heightCm = listOf(0, 180).random(r), sex = listOf("", "m", "w").random(r),
            adaptGoals = r.nextBoolean(), restDay = r.nextInt(0, 8), coachFocus = listOf("", "Schlaf", "Stress", "Fitness").random(r),
            goals = if (r.nextDouble() < 0.2) emptyMap() else DEFAULT_GOALS + mapOf("Schritte" to listOf(0.0, 8000.0, 10000.0).random(r)))
        val goal = when (r.nextInt(0, 5)) {
            0 -> null
            1 -> Goal("Gewicht", "Zielgewicht", 75.0, "kg", r.maybe { 82.0 }, today.minusDays(20).toString(), today.plusDays(50).toString(), 4)
            2 -> Goal("Körperfett", "Körperfett", 15.0, "%", null, today.toString(), today.plusDays(1).toString(), 3)
            3 -> Goal("Meilenstein", "10 km", 10.0, "km", 3.0, today.minusDays(100).toString(), today.minusDays(1).toString(), 5, "Laufen")
            else -> Goal("Eigenes", "", 0.0, "Wiederholungen", null, "", "", 0)
        }
        val measures = if (r.nextBoolean()) (0 until 5).map { Measure(today.minusDays(it * 7L).toString(), weight = 80.0 - it, bodyFat = r.maybe { 20.0 }) } else emptyList()
        return AppData(days = days, workouts = workouts, measures = measures, settings = settings, goal = goal,
            manualNaps = if (r.nextDouble() < 0.3) mapOf(today.toString() to listOf("13:00–13:40", "23:30–00:10", "kaputt", "–", "25:00–26:00")) else emptyMap(),
            napOk = if (r.nextBoolean()) mapOf(today.toString() to true) else emptyMap(),
            journal = if (r.nextBoolean()) mapOf(today.minusDays(1).toString() to listOf("Alkohol", "Spät gegessen")) else emptyMap())
    }

    private fun inRange(name: String, seed: Int, v: Int?, lo: Int = 0, hi: Int = 100) { if (v != null && v !in lo..hi) problems += "[$seed] $name außerhalb $lo..$hi: $v" }

    @Test fun alleBerechnungen() {
        for (seed in 0 until 1500) {
            val raw = data(seed)
            val d = chk("Scores.recomputeAll", seed) { Scores.recomputeAll(raw) } ?: raw
            d.days.values.forEach { x -> inRange("Tagesform ${x.date}", seed, x.form); inRange("Schlafwert ${x.date}", seed, x.sleepScore); inRange("Energie ${x.date}", seed, x.energy) }
            val t = today(); val y = dateMinus(t, 1)
            chk("Scores.recomputeRecent", seed) { Scores.recomputeRecent(d) }
            chk("Scores.compute", seed) { Scores.compute(d, t) }?.let { inRange("compute.form", seed, it.form); inRange("compute.sleep", seed, it.sleep); inRange("compute.energy", seed, it.energy)
                (it.formParts + it.sleepParts + it.energyParts).forEach { c -> inRange("Beitrag ${c.name}", seed, c.score) } }
            chk("Scores.monitor", seed) { Scores.monitor(d, t) }
            chk("Scores.pendingQuestion", seed) { Scores.pendingQuestion(d) }
            chk("Scores.learned", seed) { Scores.learned(d) }
            chk("Insights.status", seed) { Insights.status(d) }
            chk("Insights.stress", seed) { Insights.stress(d) }
            chk("Insights.bioAge", seed) { Insights.bioAge(d) }
            chk("Insights.bedtime", seed) { Insights.bedtime(d) }?.let { b -> if (b.from !in 20.0..28.5) problems += "[$seed] Schlafenszeit seltsam: ${b.from}" }
            chk("Insights.effects", seed) { Insights.effects(d) }
            chk("Insights.energyBank", seed) { Insights.energyBank(d.day(t), 80.0, true) }
            chk("Coach.train", seed) { Coach.train(d, "Tagesform", holdout = 7) }?.let { m -> chk("Coach.forecast", seed) { Coach.forecast(d, m) } }
            chk("Coach.train Schlaf", seed) { Coach.train(d, "Schlafwert", holdout = 7) }
            chk("Coach.weightTrend", seed) { Coach.weightTrend(d) }
            chk("Coach.recommendations", seed) { Coach.recommendations(d) }
            chk("Coach.briefing", seed) { Coach.briefing(d) }
            chk("Coach.dayPlan", seed) { Coach.dayPlan(d) }
            chk("Coach.factors", seed) { Coach.factors(d) }
            chk("Coach.summary", seed) { Coach.summary(d) }
            // Analyse-Engine und gelernte Rechnung
            chk("Brain.analyze", seed) { Brain.analyze(d) }?.let { rp ->
                rp.tomorrow?.let { inRange("Vorhersage morgen", seed, it.form) }
                rp.links.forEach { l -> if (!l.effect.isFinite()) problems += "[$seed] Zusammenhang nicht endlich: ${l.cause} → ${l.target}" }
                rp.drivers.forEach { x -> if (!x.points.isFinite()) problems += "[$seed] Treiber nicht endlich: ${x.name}" }
                rp.fits.forEach { ft -> if (ft.coef.any { !it.isFinite() } || !ft.b.isFinite()) problems += "[$seed] Modell nicht endlich: ${ft.target.name}" }
            }
            chk("Brain.logPrediction", seed) { Brain.logPrediction(d) }
            chk("Brain.accuracy", seed) { Brain.accuracy(d) }
            // Oura-Werte dazu: gelernte Rechnung darf nie aus dem Bereich laufen
            val withOura = d.copy(days = d.days.mapValues { (k, v) -> v.copy(ouraReadiness = 40 + (k.hashCode().mod(55)), ouraSleep = 45 + (k.hashCode().mod(50))) })
            listOf("form", "sleep").forEach { key -> chk("Model.fit $key", seed) { Model.fit(withOura, key) }?.let { m ->
                if (m.beta.values.any { !it.isFinite() || it < 0 } || !m.b.isFinite()) problems += "[$seed] Gelernte Rechnung ungültig ($key)"
                val r = Scores.compute(withOura, t, raw = true)
                Model.predict(m, if (key == "form") r.formParts else r.sleepParts)?.let { inRange("Gelernte Rechnung $key", seed, it) } } }
            chk("Model.update", seed) { Model.update(withOura) }
            for (dt in listOf(t, y)) {
                chk("Daily.factor", seed) { Daily.factor(d, dt) }
                chk("Daily.kcalTarget", seed) { Daily.kcalTarget(d, dt) }?.let { if (it <= 0) problems += "[$seed] Kalorienziel <= 0: $it" }
                chk("Daily.targetText", seed) { Daily.targetText(d, dt) }
                chk("Daily.activityScore", seed) { Daily.activityScore(d, dt) }?.let { (s, parts) -> inRange("Aktivitätsbewertung", seed, s); parts.forEach { inRange("Aktivität ${it.name}", seed, it.score) } }
                chk("Daily.cardioEffort", seed) { Daily.cardioEffort(d, dt) }
                chk("Daily.innerClock", seed) { Daily.innerClock(d, dt) }
                chk("Daily.regularity", seed) { Daily.regularity(d, dt) }
                chk("Daily.sleepDebt", seed) { Daily.sleepDebt(d, dt) }
                chk("Daily.breathing", seed) { Daily.breathing(d, dt) }
                chk("Daily.dayStress", seed) { Daily.dayStress(d, dt) }
                chk("Daily.currentHr", seed) { Daily.currentHr(d, dt) }
                chk("goalVals", seed) { goalVals(d, dt) }?.forEach { g -> if (g.goal <= 0) problems += "[$seed] Ziel ${g.name} <= 0" }
                chk("Daily.napInfo", seed) { Daily.napInfo(d, dt) }?.let { (m, h) -> if (m < 0 || m > 1440 || (h != null && h !in 0..23)) problems += "[$seed] Tagschlaf unmöglich: $m / $h" }
            }
            chk("Daily.cardioAge", seed) { Daily.cardioAge(d) }
            chk("Daily.areas", seed) { Daily.areas(d) }?.forEach { a -> if (a.pos !in 0f..1f) problems += "[$seed] Bereich ${a.key} außerhalb der Skala: ${a.pos}" }
            chk("Daily.areas 30", seed) { Daily.areas(d, 30) }
            chk("Daily.habits", seed) { Daily.habits(d) }
            chk("StressLogic.now", seed) { StressLogic.now(d) }
            chk("StressLogic.resilience", seed) { StressLogic.resilience(d) }?.let { inRange("Resilienz", seed, it.score) }
            chk("StressLogic.resilienceTrend", seed) { StressLogic.resilienceTrend(d) }
            chk("StressLogic.cumulativeScore", seed) { StressLogic.cumulativeScore(d, LocalDate.now()) }?.let { inRange("Kumulativ", seed, it) }
            chk("StressLogic.cumulativeTrend", seed) { StressLogic.cumulativeTrend(d) }
            chk("StressLogic.verdict", seed) { StressLogic.verdict(d) }
            d.days.values.forEach { x -> chk("Activity.zoneMinutes", seed) { Activity.zoneMinutes(x) }; chk("Activity.hourly", seed) { Activity.hourly(x) } }
            chk("Activity.cardioWeek", seed) { Activity.cardioWeek(d) }
            chk("Activity.trainingDays", seed) { Activity.trainingDays(d) }
            chk("Activity.runKmWeek", seed) { Activity.runKmWeek(d) }
            chk("Activity.records", seed) { Activity.records(d) }
            chk("Activity.sources", seed) { Activity.sources(d) }
            chk("WorkoutMerge.dedupe", seed) { WorkoutMerge.dedupe(d.workouts) }?.let { m ->
                if (m.size > d.workouts.size) problems += "[$seed] dedupe vergrößert die Liste"
                (0L..3L).forEach { i -> chk("WorkoutMerge.activeMin", seed) { WorkoutMerge.activeMin(m, LocalDate.now().minusDays(i)) }?.let { v -> if (v < 0 || v > 1440) problems += "[$seed] aktive Minuten unmöglich: $v" } } }
            chk("Rhythm.profileFor", seed) { Rhythm.profileFor(d) }
            chk("Rhythm.expectedNow", seed) { Rhythm.expectedNow(d) }
            chk("Rhythm.wakeBed", seed) { Rhythm.wakeBed(d) }
            chk("Rhythm.insights", seed) { Rhythm.insights(d) }
            chk("SleepLearn.nights", seed) { SleepLearn.nights(d) }
            chk("SleepLearn.tonight", seed) { SleepLearn.tonight(d) }
            chk("SleepLearn.findings", seed) { SleepLearn.findings(d) }
            chk("Review.week", seed) { Review.week(d, 0) }; chk("Review.week 1", seed) { Review.week(d, 1) }
            chk("Badges.streaks", seed) { Badges.streaks(d) }; chk("Badges.all", seed) { Badges.all(d) }; chk("Badges.challenge", seed) { Badges.challenge(d) }
            chk("Heart.compute", seed) { Heart.compute(d) }?.let { inRange("Herz", seed, it.score) }
            chk("Body.latest", seed) { Body.latest(d) }; chk("Body.recomp", seed) { Body.recomp(d) }
            chk("Symptoms.patterns", seed) { Symptoms.patterns(d) }; chk("Symptoms.warning", seed) { Symptoms.warning(d) }
            chk("RunCoach.week", seed) { RunCoach.week(d) }; chk("RunCoach.today", seed) { RunCoach.today(d) }
            chk("mySports", seed) { mySports(d) }
            d.goal?.let { g -> chk("goalProgress", seed) { goalProgress(g, d) } }
            d.goal?.let { g -> chk("Plan.week", seed) { Plan.week(g, d) }; chk("Plan.weekInfo", seed) { Plan.weekInfo(g) }; chk("Plan.check", seed) { Plan.check(g, 80.0) }; chk("Plan.check null", seed) { Plan.check(g, null) } }
            mySports(d).forEach { s -> chk("Plan.milestones $s", seed) { Plan.milestones(s, d.workouts) } }
            chk("WearSync.state", seed) { WearSync.state(d) }?.let { w -> listOf(w.stepsGoal, w.kcalGoal, w.activeGoal, w.floorsGoal, w.distGoal, w.sleepGoal).forEach { if (it <= 0) problems += "[$seed] Uhr-Ziel <= 0" } }
            chk("Calibrate.fit", seed) { Calibrate.fit(d) }
            listOf("Warum ist meine Tagesform so?", "Wie war meine Woche?", "Bin ich überlastet?", "Was beeinflusst meinen Schlaf?", "stress", "schritte", "gewicht", "", "xyz", "Wie ist mein Ruhepuls?", "Wann soll ich schlafen?")
                .forEach { q -> chk("Ask.answer '$q'", seed) { Ask.answer(q, d) } }
        }
        val uniq = problems.groupBy { it.substringAfter("] ").substringBefore(":") }.map { (k, v) -> "${v.size}× $k → ${v.first()}" }
        java.io.File("build/fuzz-report.txt").writeText(if (uniq.isEmpty()) "OK – keine Probleme in 1500 Datensätzen\n" else uniq.joinToString("\n"))
        assertTrue(uniq.joinToString("\n"), uniq.isEmpty())
    }
}

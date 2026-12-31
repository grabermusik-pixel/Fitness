package com.grabermusik.fitness

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Begleiter über den Tag: stündlich prüfen, ob ein Hinweis hilft.
 * Lernt pro Hinweisart, ob du danach wirklich in Bewegung kommst, und meldet sich bei wirkungslosen Arten seltener.
 */
object Nudges {
    const val MAX_PER_DAY = 2
    private const val GAP_MS = 4 * 3600_000L          // Mindestabstand zwischen zwei Hinweisen
    const val PAUSE_DAYS = 14                         // „Seltener“ schaltet eine Art so lange stumm
    val NAMES = mapOf(
        "sitzen" to "Bewegungspause", "tempo" to "Schrittziel in Reichweite", "training" to "Trainingsfenster",
        "stress" to "Atempause", "geschafft" to "Ziel erreicht", "erholung" to "Erholungstag", "abend" to "Abendrunde",
        "ruecken" to "Rumpf stärken", "schlaf" to "Schlaf nachholen", "woche" to "Wochenziel", "bestwert" to "Bester Tag", "erkenntnis" to "Gelernt über dich", "waage" to "Wiegen",
    )
    /** So viele Tage liegen mindestens zwischen zwei Hinweisen derselben Art */
    private val EVERY = mapOf("sitzen" to 3, "tempo" to 3, "abend" to 4, "training" to 2, "stress" to 2, "erholung" to 2, "geschafft" to 3,
        "ruecken" to 3, "schlaf" to 3, "woche" to 3, "bestwert" to 7, "erkenntnis" to 7, "waage" to 7)
    /** Hinweise rund ums Gehen: zusammen höchstens einer am Tag */
    private val STEPS = setOf("sitzen", "tempo", "abend", "bestwert")
    private val MOVE = STEPS + "training"
    data class C(val type: String, val title: String, val text: String, val route: String, val prio: Double)
    private fun dayOf(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()

    /** Darf diese Art jetzt kommen? Reagierst du selten darauf, verdoppelt sich der Abstand. */
    fun due(d: AppData, type: String, nowMs: Long): Boolean {
        if ((d.nudgePause[type] ?: 0L) > nowMs) return false
        val last = d.nudges.filter { it.type == type }.maxOfOrNull { it.time } ?: return true
        val (r, n) = rate(d, type)
        val gap = (EVERY[type] ?: 3) * (if (n >= 4 && r < 0.35) 2 else 1)
        return java.time.temporal.ChronoUnit.DAYS.between(dayOf(last), dayOf(nowMs)) >= gap
    }
    /** Lag in den Stunden [from]..[to] ein Tagschlaf? Dann ist „kaum bewegt“ kein Sitzen. */
    fun napIn(t: Day, from: Int, to: Int, own: List<String> = emptyList()): Boolean = (listOfNotNull(t.napText, t.oNapText, t.napGuess) + own).flatMap { Regex("(\\d{1,2}):\\d{2}\\s*[–-]\\s*(\\d{1,2}):\\d{2}").findAll(it).toList() }
        .any { m -> val a = m.groupValues[1].toInt(); val b = m.groupValues[2].toInt(); a <= to && b >= from }

    /** Trefferquote einer Hinweisart (Laplace-geglättet). */
    fun rate(d: AppData, type: String): Pair<Double, Int> {
        val l = d.nudges.filter { it.type == type && it.hit != null }
        return (l.count { it.hit == true } + 1.0) / (l.size + 2.0) to l.size
    }

    suspend fun run(ctx: Context) {
        val store = Store.get(ctx)
        val lastHour = HealthRepo(ctx).quick(store) ?: return
        store.update { Scores.recomputeRecent(it, 2) }
        var d = store.value
        val now = LocalDateTime.now(); val h = now.hour
        val t = d.day(today()); val steps = t.steps ?: 0
        val nowMs = System.currentTimeMillis()

        // 1. Wirkung früherer Hinweise bewerten: mindestens 500 Schritte (bzw. Training) innerhalb von 45–150 Minuten
        store.update { a -> a.copy(nudges = a.nudges.map { n ->
            // nur bei Bewegungshinweisen sagen Schritte etwas über die Wirkung
            if (n.hit != null || n.type !in MOVE || nowMs - n.time < 45 * 60_000) n
            else if (nowMs - n.time > 150 * 60_000 || LocalDate.now().toString() != java.time.Instant.ofEpochMilli(n.time).atZone(ZoneId.systemDefault()).toLocalDate().toString())
                n.copy(hit = (a.day(today()).steps ?: 0) - n.steps >= 500)
            else if ((a.day(today()).steps ?: 0) - n.steps >= 500) n.copy(hit = true) else n
        }.takeLast(300)) }
        d = store.value

        weekly(ctx, store)
        Badges.update(store).forEach { b -> Engine.notify(ctx, 4700 + b.id.hashCode() % 90, "Neues Abzeichen: ${b.title}", b.text, "abzeichen") }
        checkIns(ctx, store, h)
        // Nur auf Wunsch: abends an die Stimmung erinnern
        val moodKey = "stimmung-${today()}"
        if (h in 18..20 && store.value.settings.notif["Stimmung"] == true && Mood.of(store.value, today()).isEmpty() && moodKey !in store.value.notified) {
            Engine.notify(ctx, 4695, "Wie war dein Tag?", "Ein Tipp genügt, um deine Stimmung festzuhalten.", "stimmungneu")
            store.update { it.copy(notified = (it.notified + moodKey).takeLast(60)) }
        }
        d = store.value
        if (d.settings.notif["Bewegungshinweise"] == false) return
        // Wache Zeit aus deinem Rhythmus statt fester Uhrzeiten
        val (wake, bed) = Rhythm.wakeBed(d)
        if (h < (wake + 1.5).toInt().coerceIn(6, 11) || h >= (bed - 1.5).toInt().coerceIn(19, 23)) return
        val pick = choose(d, h, lastHour.toInt(), nowMs) ?: return
        Engine.notify(ctx, 5000 + pick.type.hashCode() % 500, pick.title, pick.text, pick.route, pick.type)
        store.update { it.copy(nudges = (it.nudges + NudgeLog(nowMs, pick.type, steps, if (pick.type == "geschafft") true else null)).takeLast(300)) }
    }

    /** Der eine Hinweis, der jetzt am meisten bringt – oder keiner. */
    fun choose(d: AppData, h: Int, lastHour: Int, nowMs: Long = System.currentTimeMillis()): C? {
        val todays = d.nudges.filter { dayOf(it.time) == dayOf(nowMs) }
        if (todays.size >= MAX_PER_DAY || todays.any { nowMs - it.time < GAP_MS }) return null
        val lastType = d.nudges.maxByOrNull { it.time }?.type
        return candidates(d, h, lastHour).filter { due(d, it.type, nowMs) }
            .filterNot { c -> c.type in STEPS && todays.any { it.type in STEPS } }
            .maxByOrNull { c -> val (hr, hn) = Rhythm.nudgeHourRate(d, h); c.prio * (if (c.type == lastType) 0.6 else 1.0) * (if (hn >= 4 && c.type in MOVE) 0.5 + hr else 1.0) }
    }

    fun candidates(d: AppData, h: Int, lastHour: Int): List<C> {
        val t = d.day(today()); val steps = t.steps ?: 0L; val c = mutableListOf<C>()
        val goal = Daily.goal(d, "Schritte"); val tg = Insights.strainTarget(d, t.form); val strain = Insights.strain(t.trimpAll) ?: 0.0
        val restDay = LocalDate.now().dayOfWeek.value == d.settings.restDay
        // Zeigt das Health Radar etwas oder war der Vortag hart, treibt die App nicht zu mehr Bewegung an; auch nicht während eines Auftritts
        val radar = Scores.monitor(d, today()).level; val calm = Coach.calmToday(d); val trained = Coach.trainedToday(d)
        val gigNow = Situ.has(d, today(), Situ.GIG) && h >= 19
        // Ganz ohne Schritte heißt fast immer „Uhr abgelegt“, nicht „still gesessen“
        val worn = (maxOf(0, h - 3)..h).sumOf { t.hourSteps.getOrElse(it) { 0 } } > 0 && steps >= 100
        val push = worn && radar < 2 && !gigNow

        if (steps >= goal) c += C("geschafft", "Schrittziel geschafft", "${steps.de()} Schritte. Damit hast du dein Ziel für heute erreicht.", "tagesziele", 1.6)
        if (h in 9..10 && (t.form ?: 100) < 60) c += C("erholung", "Heute auf Erholung setzen", "Tagesform ${t.form}. Leichte Bewegung ja, hartes Training lieber morgen.", "form", 1.5)
        // Wirklich lange gesessen: drei volle Stunden, kein Tagschlaf dabei, nicht am Abend
        if (push && Balance.level(d) < 2 && h in 11..18 && steps < goal && lastHour < 150 && t.hourSteps.size == 24 && (h - 3 until h).all { t.hourSteps[it] < 150 } && !napIn(t, h - 3, h, d.manualNaps[today()].orEmpty()))
            c += C("sitzen", "Seit drei Stunden kaum bewegt", "Kurz aufstehen und ein paar Minuten bewegen reicht schon.", "tagesziele", 0.9)
        // Nur wenn das Ziel noch gut zu schaffen ist
        val miss = (goal - steps).roundToInt()
        if (push && !calm && h in 16..18 && miss in 500..3500) c += C("tempo", "Dein Schrittziel ist nah", "Es fehlen noch ${miss.de()} Schritte, das sind rund ${(miss / 110).coerceAtLeast(5)} Minuten zügiges Gehen.", "tagesziele", 0.9)
        if (push && h in 19..20 && miss in 500..3000) c += C("abend", "Abendrunde?", "Dir fehlen ${miss.de()} Schritte. Ein Spaziergang nach dem Essen hilft auch beim Schlafen.", "tagesziele", 0.8)
        if (!calm && !trained && !restDay && h in 16..18 && (t.form ?: 0) >= 70 && strain < tg.low - 2)
            c += C("training", "Gutes Trainingsfenster", "Tagesform ${t.form}. Ziel heute: Belastung ${tg.low.roundToInt()}–${tg.high.roundToInt()}, bisher ${strain.de(1)}.", "training", 1.1)
        if (!gigNow && (t.stressNet ?: 0.0) > 90 && (t.stressNet ?: 0.0) > (t.recoveryMin ?: 0.0) * 1.5)
            c += C("stress", "Kurze Atempause?", "Schon ${t.stressNet!!.roundToInt()} Minuten Stress heute. 3 Minuten ruhiges Atmen senken den Puls.", "atem:Entspannen", 1.2)

        // Befund: Rumpfübungen, solange sie diese Woche zu kurz kamen
        Care.active(d).firstOrNull()?.takeIf { radar < 2 && h in 10..19 && !gigNow && "Rücken" !in Findings.spared(d) }?.let {
            val done = d.gymLog.filter { g -> g.date >= dateMinus(today(), 6) && g.key.removePrefix("k:") in Care.STABLE }.map { g -> g.date }.distinct()
            if (done.size < 3 && today() !in done) c += C("ruecken", "Zehn Minuten für deinen Rücken", "Vierfüßlerstand, Brücke und Unterarmstütz. Diese Woche ${if (done.isEmpty()) "noch nicht gemacht" else "an ${done.size} von 3 Tagen gemacht"}.", "studio", 1.3) }
        // Spürbares Schlafdefizit: am Abend die passende Zeit nennen
        val debt = Daily.sleepDebt(d)?.second ?: 0.0
        if (h in 19..21 && debt >= 90 && !gigNow) Insights.bedtime(d)?.let { b -> c += C("schlaf", "Heute Schlaf nachholen", "Dir fehlen gerade ${dur(debt)}. Gut wäre, zwischen ${Insights.clock(b.from)} und ${Insights.clock(b.to)} einzuschlafen.", "schlaf", 1.3) }
        // Wochenziel in Reichweite
        d.goal?.let { g -> val mon = LocalDate.now().with(java.time.temporal.TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)); val dow = LocalDate.now().dayOfWeek.value
            val done = d.workouts.filter { it.durationMin >= 10 }.map { dayOf(it.start) }.filter { it >= mon }.distinct().size; val left = g.daysPerWeek - done
            if (dow in 4..7 && left in 1..2 && left <= 8 - dow && !trained && !calm && !restDay && h in 10..17)
                c += C("woche", if (left == 1) "Noch eine Einheit bis zum Wochenziel" else "Noch zwei Einheiten bis zum Wochenziel", "$done von ${g.daysPerWeek} Trainingstagen hast du schon. Heute passt es von deiner Tagesform.", "plan", 1.2) }
        // Bester Tag seit einem Monat in Reichweite
        val past = (1L..30L).mapNotNull { d.days[dateMinus(today(), it)]?.steps }; val top = past.maxOrNull() ?: 0L
        if (push && !calm && h in 16..20 && past.size >= 14 && top >= 8000 && steps < top && top - steps <= 2000)
            c += C("bestwert", "Fast dein bester Tag seit einem Monat", "Noch ${(top - steps + 1).de()} Schritte, dann hast du ${top.de()} übertroffen.", "aktivitaet", 1.4)
        // Etwas, das die App über dich gelernt hat – jede Woche ein anderes
        if (h in 17..19) Insights.effects(d).filter { abs(it.form ?: 0.0) >= 3 || abs(it.hrv ?: 0.0) >= 4 }.sortedBy { it.habit }.takeIf { it.isNotEmpty() }?.let { l ->
            val e = l[LocalDate.now().get(java.time.temporal.IsoFields.WEEK_OF_WEEK_BASED_YEAR) % l.size]; val v = e.form?.takeIf { abs(it) >= 3 }
            c += C("erkenntnis", "Gelernt: ${e.habit}", (if (v != null) "Am Tag danach liegt deine Tagesform im Schnitt ${abs(v).roundToInt()} Punkte ${if (v > 0) "höher" else "niedriger"}" else "In der Nacht darauf liegt deine HRV im Schnitt ${abs(e.hrv!!).roundToInt()} ms ${if (e.hrv > 0) "höher" else "niedriger"}") + " (aus ${e.n} Tagen).", "tagebuch", 0.8) }
        // Lange nicht gewogen – nur wer sich sonst wiegt
        val ew = Eff(d.settings, d); val wd = (0L..60L).filter { ew.weight(d.day(dateMinus(today(), it))) != null }
        if (h in 7..11 && wd.size >= 3 && wd.first() >= 8) c += C("waage", "Mal wieder wiegen?", "Die letzte Messung ist ${wd.first()} Tage her. Morgens nüchtern lässt sie sich am besten vergleichen.", "koerper", 0.7)
        return c
    }

    /** Der Coach meldet sich von selbst: morgens mit dem Plan, mittags mit dem Zwischenstand, abends zum Abschluss. */
    private fun checkIns(ctx: Context, store: Store, h: Int) {
        val d = store.value
        if (d.settings.notif["Coach-Check-ins"] == false) return
        val t = d.day(today())
        fun once(key: String, title: String, text: String, route: String) {
            val k = "$key-${today()}"
            if (k in store.value.notified) return
            Engine.notify(ctx, 4600 + key.hashCode() % 90, title, text, route)
            store.update { it.copy(notified = (it.notified + k).takeLast(60)) }
        }
        val wake = (t.wakeH ?: 7.0)
        val bed = Insights.bedtime(d)
        val tg = Insights.strainTarget(d, t.form)
        if (t.form != null && h >= wake.toInt() + 1 && h < 12) {
            val b = Coach.briefing(d)
            once("ci-morgen", b.title, b.text, b.route ?: "form")
        } else if (h in 13..14 && t.form != null && ((t.stressNet ?: 0.0) > 60 || (t.energy ?: 100) < 35)) {   // sonst gibt es mittags nichts zu melden
            val s = Insights.strain(t.trimpAll) ?: 0.0
            once("ci-mittag", "Zwischenstand: Energie ${t.energy ?: "–"} %", "Belastung ${s.de(1)} von ${tg.low.roundToInt()}–${tg.high.roundToInt()}." + if ((t.stressNet ?: 0.0) > 60) " Schon ${t.stressNet!!.roundToInt()} min Stress – plane eine Pause ein." else "", "health")
        } else if (bed != null && h >= ((if (bed.from < 12) bed.from + 24 else bed.from) - 2.2).toInt() && h >= 19 && !Situ.has(d, today(), Situ.GIG)) {
            val s = Insights.strain(t.trimpAll) ?: 0.0
            val verdict = when { !Brain.watchWorn(t) && s < tg.low -> "Für heute fehlen Bewegungsdaten der Uhr."; s > tg.high + 1 -> "Viel geleistet – heute zählt die Erholung."; s >= tg.low -> "Belastungsziel erreicht."; else -> "Ruhiger Tag bei der Belastung." }
            once("ci-abend", "Abend-Check-in", "$verdict" + if (d.journal[today()] == null) " Tippe, um kurz dein Tagebuch auszufüllen – so lerne ich dazu." else "", if (d.journal[today()] == null) "tagebuch" else "schlaf")
        }
    }

    /** Sonntagabend Wochenrückblick, Montagmorgen wachsen die Ziele mit. */
    private fun weekly(ctx: Context, store: Store) {
        val now = LocalDateTime.now(); val wk = LocalDate.now().let { it.year * 100 + it.get(java.time.temporal.IsoFields.WEEK_OF_WEEK_BASED_YEAR) }
        val d = store.value
        if (now.dayOfWeek == DayOfWeek.SUNDAY && now.hour >= 18 && "woche-$wk" !in d.notified && d.settings.notif["Wochenrückblick"] != false) {
            val r = Review.week(d, 0)
            Engine.notify(ctx, 4800, "Dein Wochenrückblick", r.headline + " · ${r.better} besser, ${r.worse} schlechter", "woche")
            store.update { it.copy(notified = (it.notified + "woche-$wk").takeLast(50)) }
        }
        if (now.dayOfWeek == DayOfWeek.MONDAY && now.hour >= 6 && "ziele-$wk" !in d.notified) {
            val changes = mutableListOf<String>()
            val goals = d.settings.goals.toMutableMap()
            if (d.settings.notif["Ziele wachsen mit"] != false) listOf("Schritte" to 500.0, "Aktive Minuten" to 5.0, "Aktive Kalorien" to 25.0).forEach { (k, step) ->
                // Ohne eigenes Kalorienziel folgt das Ziel schon deinem Schnitt – hier nicht zusätzlich verschieben und festschreiben
                if (k == "Aktive Kalorien" && !Daily.ownKcalGoal(d)) return@forEach
                val g = Daily.base(d, k)
                val vals = (1L..7L).map { n -> val x = d.day(dateMinus(today(), n)); when (k) { "Schritte" -> x.steps?.toDouble(); "Aktive Minuten" -> x.activeMin; else -> x.activeKcal } }
                if (vals.count { it != null } < 5) return@forEach
                val hit = vals.count { (it ?: 0.0) >= g }
                val ng = when { hit >= 5 -> g + step; hit <= 1 -> (g - step).coerceAtLeast((DEFAULT_GOALS[k] ?: g) * 0.5); else -> g }
                if (ng != g) { goals[k] = ng; changes += "$k: ${g.roundToInt().de()} → ${ng.roundToInt().de()} ($hit von 7 Tagen erreicht)" }
            }
            store.update { it.copy(settings = it.settings.copy(goals = goals), notified = (it.notified + "ziele-$wk").takeLast(50),
                goalLog = (it.goalLog + changes.map { c -> "${today()} · $c" }).takeLast(40)) }
            if (changes.isNotEmpty()) Engine.notify(ctx, 4801, "Deine Ziele wachsen mit", changes.joinToString("\n"), "tagesziele")
        }
    }
}

class NudgeWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result = try { Nudges.run(applicationContext); Result.success() } catch (e: Exception) { Result.success() }
}

/** Wochenrückblick: diese Woche gegen die Woche davor. */
object Review {
    /**
     * dir: 1 = höher ist besser, −1 = niedriger ist besser, 0 = weder noch (Belastung, Gewicht – hängt von deinem Ziel ab).
     * daily: die 7 Tageswerte, ältester zuerst. prev: Vergleichswert der Woche davor (Schnitt bzw. Summe). sum: Wochensumme statt Schnitt.
     */
    data class Line(val name: String, val now: String, val delta: Double?, val unit: String, val dir: Int, val dec: Int,
                    val daily: List<Double?>, val labels: List<String>, val value: Double, val prev: Double?, val sum: Boolean) {
        /** Spürbare Veränderung: mindestens eine Einheit der Anzeige und 2 % des Vorwerts – sonst „gleich geblieben“. */
        val moved: Int get() { val dl = delta ?: return 0; val step = if (dec == 0) 1.0 else 0.1
            return if (kotlin.math.abs(dl) < maxOf(step, kotlin.math.abs(prev ?: 0.0) * 0.02)) 0 else if (dl > 0) 1 else -1 }
        /** 1 besser, −1 schlechter, 0 gleich oder ohne Wertung */
        val verdict: Int get() = moved * dir
    }
    data class Week(val headline: String, val lines: List<Line>, val learned: String?, val focus: String?, val goalChanges: List<String>,
                    val better: Int, val worse: Int, val same: Int)

    fun week(d0: AppData, offsetWeeks: Long): Week {
        val d = Situ.stored(d0)
        val e = Eff(d.settings, d)
        fun days(w: Long) = (6L downTo 0L).map { d.day(dateMinus(today(), it + w * 7)) }
        val a = days(offsetWeeks); val b = days(offsetWeeks + 1)
        val labels = a.map { x -> java.time.LocalDate.parse(x.date).dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.GERMANY).take(2) }
        val zone = java.time.ZoneId.systemDefault()
        fun wk(day: Day) = d.workouts.count { java.time.Instant.ofEpochMilli(it.start).atZone(zone).toLocalDate().toString() == day.date }.toDouble()
        // Der laufende Tag ist bei Tageswerten (Schritte) noch nicht fertig: bis 20 Uhr zählt er nicht in den Schnitt, nur als Balken
        val todayOpen = offsetWeeks == 0L && java.time.LocalTime.now().hour < 20
        fun mk(n: String, f: (Day) -> Double?, unit: String, dir: Int, dec: Int, sum: Boolean = false, partial: Boolean = false): Line? {
            val da = a.map(f); val db = b.map(f)
            val va = (if (partial && todayOpen) da.dropLast(1) else da).filterNotNull().takeIf { it.isNotEmpty() }?.let { if (sum) it.sum() else it.average() } ?: return null
            val vb = db.filterNotNull().takeIf { it.isNotEmpty() }?.let { if (sum) it.sum() else it.average() }
            return Line(n, va.de(dec), vb?.let { va - it }, unit, dir, dec, da, labels, va, vb, sum)
        }
        val lines = listOfNotNull(
            mk("Tagesform", { it.form?.toDouble() }, "", 1, 0),
            mk("Schlafwert", { it.sleepScore?.toDouble() }, "", 1, 0),
            mk("Schlaf", { e.sleep(it)?.div(60) }, "Std.", 1, 1),
            mk("Schritte am Tag", { it.steps?.toDouble() }, "", 1, 0, partial = true),
            mk("Belastung", { Insights.strain(it.trimpAll) }, "", 0, 0, sum = true),
            mk("Trainings", { x -> wk(x) }, "", 1, 0, sum = true)?.takeIf { it.value > 0 || (it.prev ?: 0.0) > 0 },
            mk("Ruhepuls", { e.rhr(it) }, "bpm", -1, 0),
            mk("HRV", { e.hrv(it) }, "ms", 1, 0),
            mk("Gewicht", { e.weight(it) }, "kg", 0, 1),
        )
        val better = lines.count { it.verdict > 0 }; val worse = lines.count { it.verdict < 0 }; val same = lines.count { it.dir != 0 && it.prev != null && it.verdict == 0 }
        val headline = when {
            lines.isEmpty() -> "Noch zu wenige Daten für einen Rückblick."
            better > worse + 1 -> "Starke Woche"
            worse > better + 1 -> "Eine fordernde Woche – Zeit für Erholung"
            else -> "Eine ausgeglichene Woche"
        }
        val m = Coach.train(d)
        val learned = m?.effects?.firstOrNull()?.let { "${it.name} beeinflusst deine Tagesform am stärksten (${if (it.impact >= 0) "+" else "−"}${kotlin.math.abs(it.impact).roundToInt()} Punkte)." }
        val focus = Coach.recommendations(d).firstOrNull()?.title
        return Week(headline, lines, learned, focus, d.goalLog.takeLast(6), better, worse, same)
    }
}

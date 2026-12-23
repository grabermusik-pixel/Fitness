package com.grabermusik.fitness

import kotlin.math.roundToInt
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/** Zustand, den die Uhr anzeigt. Gleiche Felder wie in der Uhr-App. */
@Serializable
data class WatchState(
    val date: String = "",
    val steps: Long = 0, val stepsGoal: Double = 10000.0,
    val kcal: Double = 0.0, val kcalGoal: Double = 650.0,
    val activeMin: Double = 0.0, val activeGoal: Double = 30.0,
    val floors: Double = 0.0, val floorsGoal: Double = 10.0,
    val distKm: Double = 0.0, val distGoal: Double = 7.0,
    val sleepMin: Double = 0.0, val sleepGoal: Double = 480.0,
    val form: Int? = null, val sleepScore: Int? = null, val energy: Int? = null,
    val restingHr: Double? = null, val hrv: Double? = null,
    val weight: Double? = null, val weightGoal: Double? = null,
    val strain: Double? = null, val strainLow: Double = 8.0, val strainHigh: Double = 12.0,
    val favorites: List<String> = emptyList(),
    val runToday: RunSession? = null, val bestDist: Map<String, Double> = emptyMap(), val voice: Boolean = true,
    val stressMin: Double? = null, val recMin: Double? = null, val bedtime: String? = null, val bioAge: Double? = null, val coachTitle: String? = null, val coachText: String? = null, val summary: List<String> = emptyList(), val plan: List<String> = emptyList(), val energyNote: String? = null, val habits: List<String> = emptyList(), val journalToday: List<String>? = null, val bedAt: Long? = null,
    val accent: Long = 0xFFC6F24E, val mode: Int = 0,
    val question: String? = null, val questionText: String? = null,
    val planToday: String? = null, val planNext: String? = null, val planDone: Int = 0, val planTotal: Int = 0,
    val autoPause: Boolean = true, val birthYear: Int = 0,
    val activityScore: Int? = null, val activityParts: List<String> = emptyList(), val hrNow: Int? = null, val hrNowAt: Int? = null, val hrDayMin: Int? = null, val hrDayMax: Int? = null, val kcalTarget: Double? = null,
    val updated: Long = 0,
)

object Engine {
    suspend fun syncAll(ctx: Context): List<String> {
        val store = Store.get(ctx)
        val errs = mutableListOf<String>()
        // Einmalig 120 Tage nachladen, damit kumulativer Stress und Resilienz Monate zeigen
        val backfill = HealthRepo.needsBackfill(ctx)
        val e1 = HealthRepo(ctx).sync(store, if (backfill) 120 else 30)
        errs += e1
        if (backfill && e1.none { it.startsWith("Tagespuls") }) HealthRepo.backfillDone(ctx)
        // Direkte Oura-Verbindung (falls eingerichtet): Temperatur, Stress, Resilienz, Herz-Alter und Ouras eigene Werte.
        // Beim ersten Mal 120 Tage holen und danach alles neu bewerten.
        val ouraFirst = Oura.connected(store.value.settings) && !store.value.settings.ouraFull
        val oErr = Oura.sync(store, if (backfill || ouraFirst) 120 else 14)
        oErr?.let { errs += it }
        if (Oura.connected(store.value.settings)) store.update { Model.update(Calibrate.fit(it)) }
        // Erster Lauf rechnet alles, danach reichen die 30 abgeglichenen Tage
        store.update { Situ.apply(Daily.detectNoSleep(it)) }
        store.update { (if (backfill || (ouraFirst && oErr == null) || it.days.values.none { d -> d.form != null }) Scores.recomputeAll(it) else Scores.recomputeRecent(it, 31)).copy(lastError = errs.firstOrNull()) }
        if (ouraFirst && oErr == null) store.update { it.copy(settings = it.settings.copy(ouraFull = true)) }
        // Analyse: Vorhersage für morgen festhalten (wird später mit dem echten Wert verglichen)
        try { store.update { Brain.logPrediction(it) } } catch (_: Exception) { }
        WearSync.push(ctx)
        notifyIfNeeded(ctx)
        askNap(ctx, store)
        try { BedtimeReminder.schedule(ctx) } catch (_: Exception) { }
        try {
            Jetlag.check(store)?.let { t -> notify(ctx, 4900, "Neue Zeitzone erkannt", "${kotlin.math.abs(t.deltaH).toInt()} Std. ${if (t.deltaH > 0) "nach Osten" else "nach Westen"}. Dein Jetlag-Plan für die nächsten ${Jetlag.daysNeeded(t)} Tage ist bereit.", "jetlag") }
            Symptoms.warning(store.value)?.let { w -> if ("sym-${today()}" !in store.value.notified) { notify(ctx, 4901, "Frühwarnung: Muster wie vor „${w.symptom}“", w.text, "beschwerden"); store.update { it.copy(notified = (it.notified + "sym-${today()}").takeLast(50)) } } }
        } catch (_: Exception) { }
        try { FitnessWidget.refresh(ctx) } catch (_: Exception) { }
        return errs
    }

    /** Schneller Abgleich für heute und gestern: neue Werte holen, alle Scores neu rechnen, Uhr und Widget aktualisieren. */
    suspend fun syncToday(ctx: Context) {
        val store = Store.get(ctx)
        // Health Connect nur lesen, wenn es dort wirklich Neues gibt – spart Akku
        val repo = HealthRepo(ctx)
        // Fehler auch beim schnellen Abgleich anzeigen, sonst bleiben sie unsichtbar
        val errs = (if (repo.hasChanges(ctx)) repo.sync(store, 2) else null).orEmpty().toMutableList()
        // Ouras neue Werte (Tagesform, Temperatur …) auch beim schnellen Abgleich holen – sonst kommen sie erst Stunden später
        if (Oura.connected(store.value.settings) && System.currentTimeMillis() - store.value.settings.ouraSyncedAt > 10 * 60_000L) {
            Oura.sync(store, 3)?.let { errs += it }
        }
        store.update { Scores.recomputeRecent(Situ.apply(Daily.detectNoSleep(it)), 3).let { n -> if (errs.isNotEmpty()) n.copy(lastError = errs.firstOrNull()) else n } }
        WearSync.push(ctx)
        askNap(ctx, store)
        try { BedtimeReminder.schedule(ctx) } catch (_: Exception) { }
        try { FitnessWidget.refresh(ctx) } catch (_: Exception) { }
    }

    fun notifyIfNeeded(ctx: Context) {
        val store = Store.get(ctx); val d = store.value
        val q = Scores.pendingQuestion(d) ?: return
        if ("q-$q" in d.notified || d.settings.notif["Nachfrage"] == false) return
        val m = Scores.monitor(d, q)
        val text = m.signals.filter { kotlin.math.abs(it.z) > 1.5 }.joinToString(" · ") { "${it.name} ${it.value}" }
        notify(ctx, q.hashCode(), if (m.level >= 1) "Deine Werte zeigen Anzeichen von Belastung" else "${tagName(q)} war ungewöhnlich. Was war los?", text.ifBlank { "Tippe, um zu antworten." }, "monitor")
        store.update { it.copy(notified = (it.notified + "q-$q").takeLast(50)) }
    }

    fun tagName(d: String): String = when (d) {
        today() -> "Heute"; dateMinus(today(), 1) -> "Gestern"
        else -> LocalDate.parse(d).dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.GERMANY)
    }

    /** Erkannter Tagschlaf: einmal nachfragen, damit er sofort in Schlafwert und Energie zählt */
    private fun askNap(ctx: Context, store: Store) {
        val k = today(); val t = store.value.day(k); val g = t.napGuess ?: return
        if ((t.napMin ?: 0.0) >= 10 || (t.oNapMin ?: 0.0) >= 10) return   // schon gemessen (Uhr oder Ring) – nicht nachfragen
        val startKey = g.split(",").last().trim().substringBefore('–')
        if (store.value.napOk[k] != null || "nap-$k-$startKey" in store.value.notified) return
        try { notify(ctx, 4902, "Hast du geschlafen? (${g})", "Dein Puls war so ruhig wie im Schlaf. Stimmt das? Zum Anpassen der Zeit hier tippen.", "napfrage:$k", "nap:$k") } catch (_: Exception) { }
        store.update { it.copy(notified = (it.notified + "nap-$k-$startKey").takeLast(50)) }
    }

    fun notify(ctx: Context, id: Int, title: String, text: String, route: String = "monitor", type: String? = null) {
        // Jeder Hinweis erscheint auch auf der Startseite – dort annehmen oder wegklicken
        try { Store.get(ctx).update { d -> d.copy(hints = (d.hints.filter { it.id != id } + HomeHint(id, type, title, text, route, System.currentTimeMillis())).takeLast(6)) } } catch (_: Exception) { }
        if (Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("hinweise", "Hinweise", NotificationManager.IMPORTANCE_DEFAULT))
        val pi = PendingIntent.getActivity(ctx, id, Intent(ctx, MainActivity::class.java).putExtra("route", route), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val b = android.app.Notification.Builder(ctx, "hinweise").setSmallIcon(R.drawable.ic_fg).setContentTitle(title).setContentText(text)
            .setStyle(android.app.Notification.BigTextStyle().bigText(text)).setContentIntent(pi).setAutoCancel(true)
        if (type != null) {
            // Antworten direkt in der Meldung (auch auf der Uhr): der Coach lernt daraus
            fun act(label: String, ans: String, rc: Int) = android.app.Notification.Action.Builder(null as android.graphics.drawable.Icon?, label,
                PendingIntent.getBroadcast(ctx, id * 2 + rc, Intent(ctx, CoachReplyReceiver::class.java).putExtra("id", id).putExtra("type", type).putExtra("ans", ans), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)).build()
            if (type.startsWith("nap:")) b.addAction(act("Stimmt", "ja", 0)).addAction(act("Nicht geschlafen", "nein", 1))
            else b.addAction(act("Mach ich", "ja", 0)).addAction(act("Seltener", "seltener", 1))
            // Sitzen und Stress tippen die Uhr direkt an – dort mit Atemübung
            if (type == "sitzen" || type == "stress") { b.setLocalOnly(true); WearSync.nudge(ctx, type, title, text) }
        }
        nm.notify(id, b.build())
        // Was der Coach gerade sagt, erscheint auch auf dem Zifferblatt
        ctx.getSharedPreferences("coach", Context.MODE_PRIVATE).edit().putString("title", title).putString("text", text).putLong("t", System.currentTimeMillis()).apply()
        WearSync.push(ctx)
    }

    fun schedule(ctx: Context) {
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("sync", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<SyncWorker>(3, TimeUnit.HOURS).build())
        // alle 15 Minuten (kürzer erlaubt Android nicht): Tageswerte und abhängige Scores auffrischen
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("live", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<LiveWorker>(15, TimeUnit.MINUTES).build())
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("hinweise", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<NudgeWorker>(1, TimeUnit.HOURS).build())
    }
}

class LiveWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result = try { Engine.syncToday(applicationContext); Result.success() } catch (e: Exception) { Result.success() }
}

class SyncWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result = try { Engine.syncAll(applicationContext); Backup.run(applicationContext); Result.success() } catch (e: Exception) { Result.retry() }
}

object WearSync {
    fun state(d0: AppData): WatchState {
        val d = Situ.lateView(d0)
        // einmal rechnen statt mehrfach (die Uhr bekommt den Stand oft)
        val act = Daily.activityScore(d); val tgt = Insights.strainTarget(d, d.day(today()).form); val hrc = Daily.currentHr(d); val bed = Insights.bedtime(d)
        val t = d.day(today()); val g = d.settings.goals; val e = Eff(d.settings, d)
        val q = Scores.pendingQuestion(d)
        val plan = d.goal?.let { Plan.week(it, d) }.orEmpty()
        val dow = LocalDate.now().dayOfWeek
        val todayItem = plan.firstOrNull { it.day == dow }
        val next = plan.firstOrNull { it.day.value > dow.value } ?: plan.firstOrNull()
        val wk = Plan.weekKey()
        val weight = (0L..30L).firstNotNullOfOrNull { e.weight(d.day(dateMinus(today(), it))) }
        val brief = try { Coach.briefing(d) } catch (e: Exception) { null }
        return WatchState(
            date = today(), steps = t.steps ?: 0, stepsGoal = Daily.goal(d, "Schritte"),
            kcal = t.activeKcal ?: 0.0, kcalGoal = Daily.goal(d, "Aktive Kalorien"),
            activeMin = t.activeMin ?: 0.0, activeGoal = Daily.goal(d, "Aktive Minuten"),
            floors = t.floors ?: 0.0, floorsGoal = Daily.goal(d, "Etagen"),
            distKm = (t.distanceM ?: 0.0) / 1000, distGoal = Daily.goal(d, "Distanz"),
            sleepMin = (e.sleep(t) ?: 0.0) + Daily.napTotal(d, t.date), sleepGoal = Daily.goal(d, "Schlaf"),
            form = t.form, sleepScore = t.sleepScore, energy = t.energy, restingHr = e.rhr(t), hrv = e.hrv(t),
            weight = weight, weightGoal = d.goal?.takeIf { it.type == "Gewicht" }?.target,
            favorites = (d.settings.favorites + d.workouts.take(30).map { it.sport }).distinct().filter { sportDef(it) != null }.take(10),
            runToday = RunCoach.today(d), bestDist = d.workouts.groupBy { it.sport }.mapValues { e -> e.value.maxOf { it.distanceKm ?: 0.0 } }, voice = d.settings.voice,
            strain = Insights.strain(t.trimpAll), strainLow = tgt.low, strainHigh = tgt.high,
            stressMin = t.stressNet, recMin = t.recoveryMin, bedtime = bed?.let { Insights.clock(it.from) }, bioAge = Insights.bioAge(d)?.age, coachTitle = brief?.title, coachText = brief?.text, summary = try { Coach.summary(d) } catch (e: Exception) { emptyList() },
            plan = try { Coach.dayPlan(d).map { "${Insights.clock(it.hour)} ${it.title}" } } catch (e: Exception) { emptyList() },
            energyNote = try { Scores.compute(d, today()).energyParts.filter { it.value.startsWith("−") }.maxByOrNull { it.score }?.let { "Größter Verbrauch: ${it.name}" } } catch (e: Exception) { null },
            habits = Insights.HABITS.take(9), journalToday = d.journal[Situ.currentDate(d)],
            // läuft der Tag nach Mitternacht weiter, gehört die Schlafenszeit zum Vortag
            bedAt = bed?.let { b -> val f = if (b.from < 12) b.from + 24 else b.from
                java.time.LocalDate.now().minusDays(if (t.carry) 1 else 0).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() + (f * 3_600_000).toLong() },
            accent = accentFor(d), mode = d.settings.mode,
            question = q, questionText = q?.let { "${Engine.tagName(it)} war ungewöhnlich" },
            planToday = todayItem?.text, planNext = next?.let { "${Plan.dayName(it.day)}: ${it.text}" },
            planDone = plan.count { d.planDone["$wk-${it.day.value}"] == true }, planTotal = plan.size,
            autoPause = d.settings.autoPause, birthYear = d.settings.birthYear, updated = System.currentTimeMillis(),
            activityScore = act?.first, activityParts = act?.second.orEmpty().map { "${it.name}|${it.value}|${it.score}" },
            hrNow = hrc?.first, hrNowAt = hrc?.second, hrDayMin = t.hrMin?.roundToInt(), hrDayMax = t.hrMax?.roundToInt(), kcalTarget = Daily.kcalTarget(d),
        )
    }

    fun nudge(ctx: Context, type: String, title: String, text: String) = put(ctx, "/nudge", mapOf("type" to type, "title" to title, "text" to text))
    fun put(ctx: Context, path: String, m: Map<String, String>) {
        try {
            val req = PutDataMapRequest.create(path).apply { m.forEach { (k, v) -> dataMap.putString(k, v) }; dataMap.putLong("t", System.currentTimeMillis()) }.asPutDataRequest().setUrgent()
            Wearable.getDataClient(ctx).putDataItem(req)
        } catch (_: Exception) { }
    }

    fun push(ctx: Context) {
        try {
            val req = PutDataMapRequest.create("/state").apply {
                var st = state(Store.get(ctx).value)
                val say = ctx.getSharedPreferences("coach", Context.MODE_PRIVATE)
                if (System.currentTimeMillis() - say.getLong("t", 0) < 90 * 60_000L) st = st.copy(coachTitle = say.getString("title", null) ?: st.coachTitle, coachText = say.getString("text", null) ?: st.coachText)
                dataMap.putString("json", J.encodeToString(WatchState.serializer(), st))
                dataMap.putLong("t", System.currentTimeMillis())
            }.asPutDataRequest().setUrgent()
            Wearable.getDataClient(ctx).putDataItem(req)
        } catch (_: Exception) { }
    }
}

/** Empfängt Trainings, Gewicht und Antworten von der Uhr. */
class PhoneListener : WearableListenerService() {
    override fun onMessageReceived(e: MessageEvent) {
        val store = Store.get(this)
        val s = String(e.data)
        try {
            when (e.path) {
                "/workout" -> { val w = J.decodeFromString(Workout.serializer(), s); store.update { d -> d.copy(workouts = WorkoutMerge.dedupe(listOf(w) + d.workouts.filter { it.id != w.id })) } }
                "/weight" -> { val m = J.decodeFromString(Measure.serializer(), s); store.update { d -> d.copy(measures = d.measures + m) } }
                "/tag" -> { val t = J.decodeFromString(DayTag.serializer(), s); store.update { d -> d.copy(tags = d.tags.filter { it.date != t.date } + t) } }
                "/ask" -> { WearSync.put(this, "/answer", mapOf("q" to s, "a" to Ask.answer(s, Situ.lateView(store.value)))); return }
                "/journal" -> { val l = s.split("\n"); // nach Mitternacht gehört der Eintrag zum laufenden Tag, nicht zum neuen Kalendertag
                    val day = l.first().let { if (it == today()) Situ.currentDate(Situ.lateView(store.value)) else it }; store.update { d -> d.copy(journal = d.journal + (day to l.drop(1).filter { it.isNotBlank() })) } }
                "/sync" -> runBlocking(Dispatchers.IO) { withTimeoutOrNull(25_000) { Engine.syncAll(this@PhoneListener) } }
                "/battery" -> { val (lv, ch) = s.split("|"); store.update { d -> d.copy(watchBattery = lv.toIntOrNull(), watchCharging = ch == "true", watchBatteryAt = System.currentTimeMillis()) }; return }
            }
            store.update { Scores.recomputeAll(it) }
            WearSync.push(this)
        } catch (_: Exception) { }
    }
}

/** Antwort auf eine Coach-Meldung: „Mach ich“ zählt als Treffer, Wegklicken gilt als gesehen, „Seltener“ schaltet diese Art zwei Wochen stumm. */
class CoachReplyReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        val type = i.getStringExtra("type") ?: return; val ans = i.getStringExtra("ans")
        answer(ctx, i.getIntExtra("id", 0), type, ans)
    }
    companion object {
    /** Gleiche Wirkung, egal ob in der Meldung, auf der Uhr oder auf der Startseite geantwortet wurde. */
    fun answer(ctx: Context, id: Int, type: String?, ans: String?) {
        ctx.getSystemService(NotificationManager::class.java).cancel(id)
        val store = Store.get(ctx)
        store.update { it.copy(hints = it.hints.filter { h -> h.id != id }) }
        if (type == null) return
        // Tagschlaf: „Stimmt“ zählt den Vorschlag, „Nicht geschlafen“ verwirft ihn, „Später“ blendet nur aus
        if (type.startsWith("nap:")) {
            val k = type.substringAfter(':')
            when (ans) { "ja" -> store.update { it.copy(napOk = it.napOk + (k to true)) }; "nein" -> store.update { it.copy(napOk = it.napOk + (k to false)) } }
            // sofort neu rechnen – sonst zählt der bestätigte Tagschlaf erst beim nächsten Abgleich
            store.update { Scores.recomputeRecent(it, 2) }; WearSync.push(ctx)
            return
        }
        store.update { d ->
            val idx = d.nudges.indexOfLast { it.type == type }
            val fb = d.recFeedback + ("antwort-$type" to ((d.recFeedback["antwort-$type"] ?: 0) + if (ans == "ja") 1 else 0))
            // Früher wurde ein weggeklickter Hinweis vergessen – und kam deshalb eine Stunde später wieder
            val pause = if (ans == "seltener") d.nudgePause + (type to System.currentTimeMillis() + Nudges.PAUSE_DAYS * 86_400_000L) else d.nudgePause
            if (idx < 0) d.copy(recFeedback = fb, nudgePause = pause)
            else if (ans == "ja") d.copy(recFeedback = fb, nudges = d.nudges.toMutableList().also { it[idx] = it[idx].copy(hit = true) })
            else d.copy(recFeedback = fb, nudgePause = pause, nudges = d.nudges.toMutableList().also { it[idx] = it[idx].copy(hit = false) })
        }
    }
    }
}

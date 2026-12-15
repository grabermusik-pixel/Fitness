package com.grabermusik.fitness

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
    val stressMin: Double? = null, val recMin: Double? = null, val bedtime: String? = null, val bioAge: Double? = null, val coachTitle: String? = null, val coachText: String? = null, val summary: List<String> = emptyList(),
    val accent: Long = 0xFFC6F24E, val mode: Int = 0,
    val question: String? = null, val questionText: String? = null,
    val planToday: String? = null, val planNext: String? = null, val planDone: Int = 0, val planTotal: Int = 0,
    val autoPause: Boolean = true, val birthYear: Int = 0,
    val updated: Long = 0,
)

object Engine {
    suspend fun syncAll(ctx: Context): List<String> {
        val store = Store.get(ctx)
        val errs = mutableListOf<String>()
        errs += HealthRepo(ctx).sync(store)
        Oura.sync(store)?.let { errs += it }
        // Erster Lauf rechnet alles, danach reichen die 30 abgeglichenen Tage
        store.update { (if (it.days.values.none { d -> d.form != null }) Scores.recomputeAll(it) else Scores.recomputeRecent(it, 31)).copy(lastError = errs.firstOrNull()) }
        WearSync.push(ctx)
        notifyIfNeeded(ctx)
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
        if (repo.hasChanges(ctx)) repo.sync(store, 2)
        store.update { Scores.recomputeRecent(it, 3) }
        WearSync.push(ctx)
        try { BedtimeReminder.schedule(ctx) } catch (_: Exception) { }
        try { FitnessWidget.refresh(ctx) } catch (_: Exception) { }
    }

    fun notifyIfNeeded(ctx: Context) {
        val store = Store.get(ctx); val d = store.value
        val q = Scores.pendingQuestion(d) ?: return
        if ("q-$q" in d.notified || d.settings.notif["Nachfrage"] == false) return
        val m = Scores.monitor(d, q)
        val text = m.signals.filter { kotlin.math.abs(it.z) > 1.5 }.joinToString(" · ") { "${it.name} ${it.value}" }
        notify(ctx, q.hashCode(), if (m.level >= 1) "Deine Werte zeigen Anzeichen von Belastung" else "${tagName(q)} war ungewöhnlich. Was war los?", text.ifBlank { "Tippe, um zu antworten." })
        store.update { it.copy(notified = (it.notified + "q-$q").takeLast(50)) }
    }

    fun tagName(d: String): String = when (d) {
        today() -> "Heute"; dateMinus(today(), 1) -> "Gestern"
        else -> LocalDate.parse(d).dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.GERMANY)
    }

    fun notify(ctx: Context, id: Int, title: String, text: String, route: String = "monitor") {
        if (Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("hinweise", "Hinweise", NotificationManager.IMPORTANCE_DEFAULT))
        val pi = PendingIntent.getActivity(ctx, id, Intent(ctx, MainActivity::class.java).putExtra("route", route), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = android.app.Notification.Builder(ctx, "hinweise").setSmallIcon(R.drawable.ic_fg).setContentTitle(title).setContentText(text)
            .setStyle(android.app.Notification.BigTextStyle().bigText(text)).setContentIntent(pi).setAutoCancel(true).build()
        nm.notify(id, n)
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
    fun state(d: AppData): WatchState {
        val t = d.day(today()); val g = d.settings.goals; val e = Eff(d.settings, d)
        val adapt = if (d.settings.adaptGoals && (t.form ?: 100) < 70) 0.8 else 1.0
        val q = Scores.pendingQuestion(d)
        val plan = d.goal?.let { Plan.week(it, d) }.orEmpty()
        val dow = LocalDate.now().dayOfWeek
        val todayItem = plan.firstOrNull { it.day == dow }
        val next = plan.firstOrNull { it.day.value > dow.value } ?: plan.firstOrNull()
        val wk = Plan.weekKey()
        val weight = (0L..30L).firstNotNullOfOrNull { e.weight(d.day(dateMinus(today(), it))) }
        val brief = try { Coach.briefing(d) } catch (e: Exception) { null }
        return WatchState(
            date = today(), steps = t.steps ?: 0, stepsGoal = (g["Schritte"] ?: 10000.0) * adapt,
            kcal = t.activeKcal ?: 0.0, kcalGoal = (g["Aktive Kalorien"] ?: 650.0) * adapt,
            activeMin = t.activeMin ?: 0.0, activeGoal = (g["Aktive Minuten"] ?: 30.0) * adapt,
            floors = t.floors ?: 0.0, floorsGoal = g["Etagen"] ?: 10.0,
            distKm = (t.distanceM ?: 0.0) / 1000, distGoal = (g["Distanz"] ?: 7.0) * adapt,
            sleepMin = (e.sleep(t) ?: 0.0) + (t.napMin ?: 0.0), sleepGoal = g["Schlaf"] ?: 480.0,
            form = t.form, sleepScore = t.sleepScore, energy = t.energy, restingHr = e.rhr(t), hrv = e.hrv(t),
            weight = weight, weightGoal = d.goal?.takeIf { it.type == "Gewicht" }?.target,
            favorites = (d.settings.favorites + d.workouts.take(30).map { it.sport }).distinct().filter { sportDef(it) != null }.take(10),
            runToday = RunCoach.today(d), bestDist = d.workouts.groupBy { it.sport }.mapValues { e -> e.value.maxOf { it.distanceKm ?: 0.0 } }, voice = d.settings.voice,
            strain = Insights.strain(t.trimp), strainLow = Insights.strainTarget(t.form).low, strainHigh = Insights.strainTarget(t.form).high,
            stressMin = t.stressMin, recMin = t.recoveryMin, bedtime = Insights.bedtime(d)?.let { Insights.clock(it.from) }, bioAge = Insights.bioAge(d)?.age, coachTitle = brief?.title, coachText = brief?.text, summary = try { Coach.summary(d) } catch (e: Exception) { emptyList() },
            accent = accentFor(d), mode = d.settings.mode,
            question = q, questionText = q?.let { "${Engine.tagName(it)} war ungewöhnlich" },
            planToday = todayItem?.text, planNext = next?.let { "${Plan.dayName(it.day)}: ${it.text}" },
            planDone = plan.count { d.planDone["$wk-${it.day.value}"] == true }, planTotal = plan.size,
            autoPause = d.settings.autoPause, birthYear = d.settings.birthYear, updated = System.currentTimeMillis(),
        )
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
                "/workout" -> { val w = J.decodeFromString(Workout.serializer(), s); store.update { d -> d.copy(workouts = (listOf(w) + d.workouts.filter { it.id != w.id }).sortedByDescending { it.start }) } }
                "/weight" -> { val m = J.decodeFromString(Measure.serializer(), s); store.update { d -> d.copy(measures = d.measures + m) } }
                "/tag" -> { val t = J.decodeFromString(DayTag.serializer(), s); store.update { d -> d.copy(tags = d.tags.filter { it.date != t.date } + t) } }
                "/sync" -> runBlocking(Dispatchers.IO) { withTimeoutOrNull(25_000) { Engine.syncAll(this@PhoneListener) } }
            }
            store.update { Scores.recomputeAll(it) }
            WearSync.push(this)
        } catch (_: Exception) { }
    }
}

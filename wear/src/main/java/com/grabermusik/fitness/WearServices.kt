package com.grabermusik.fitness

import kotlinx.coroutines.tasks.await
import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.health.services.client.HealthServices
import androidx.health.services.client.PassiveListenerService
import androidx.health.services.client.data.DataPointContainer
import androidx.health.services.client.data.DataType
import androidx.health.services.client.data.PassiveListenerConfig
import java.time.LocalDate

/** Hält die App während eines Trainings am Leben, auch wenn das Display ausgeht oder du die App verlässt. */
class WorkoutService : Service() {
    override fun onBind(i: Intent?): IBinder? = null
    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel("training", "Laufendes Training", NotificationManager.IMPORTANCE_LOW))
        val pi = PendingIntent.getActivity(this, 0, Intent(this, WearActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, "training").setSmallIcon(R.mipmap.ic_launcher).setContentTitle("Training läuft").setOngoing(true).setContentIntent(pi).build()
        try { startForeground(78, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH) } catch (e: Exception) { stopSelf() }
        return START_STICKY
    }
    companion object {
        @Volatile var active = false
        fun start(c: Context) { active = true; try { c.startForegroundService(Intent(c, WorkoutService::class.java)) } catch (_: Exception) { } }
        fun stop(c: Context) { active = false; try { c.stopService(Intent(c, WorkoutService::class.java)) } catch (_: Exception) { } }
    }
}

/** Die Uhr zählt Schritte, Strecke und Etagen selbst – so stimmen die Anzeigen auch ohne Handy in der Nähe. */
class PassiveService : PassiveListenerService() {
    override fun onNewDataPointsReceived(dataPoints: DataPointContainer) {
        val p = getSharedPreferences("live", Context.MODE_PRIVATE)
        val today = LocalDate.now().toString()
        val e = p.edit()
        if (p.getString("date", "") != today) e.clear().putString("date", today)
        dataPoints.getData(DataType.STEPS_DAILY).lastOrNull()?.let { e.putLong("steps", it.value) }
        dataPoints.getData(DataType.DISTANCE_DAILY).lastOrNull()?.let { e.putFloat("dist", it.value.toFloat()) }
        dataPoints.getData(DataType.FLOORS_DAILY).lastOrNull()?.let { e.putFloat("floors", it.value.toFloat()) }
        e.apply()
        Surfaces.refresh(this)
        try { autoDetect(p.getLong("steps", 0)) } catch (_: Exception) { }
    }

    /** Trainingserkennung: viele Schritte in kurzer Zeit → fragen, ob aufgezeichnet werden soll. */
    private fun autoDetect(steps: Long) {
        val a = getSharedPreferences("auto", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val samples = (a.getString("s", "") ?: "").split(";").mapNotNull { x ->
            val q = x.split(":"); val t = q.getOrNull(0)?.toLongOrNull(); val v = q.getOrNull(1)?.toLongOrNull()
            if (t != null && v != null) t to v else null }
            .filter { now - it.first < 20 * 60_000L && it.second <= steps } + (now to steps)
        a.edit().putString("s", samples.joinToString(";") { "${it.first}:${it.second}" }).apply()
        val ref = samples.filter { now - it.first in 7 * 60_000L..14 * 60_000L }.maxByOrNull { it.first } ?: return
        val perMin = (steps - ref.second) / ((now - ref.first) / 60_000.0)
        if (perMin < 85 || WorkoutService.active || now - a.getLong("asked", 0) < 2 * 3_600_000L) return
        a.edit().putLong("asked", now).apply()
        WatchNotify.show(this, 71, if (perMin > 140) "Läufst du gerade?" else "Unterwegs?", "Seit ${((now - ref.first) / 60_000)} Minuten in Bewegung. Tippe, um das Training aufzuzeichnen.", "sports")
    }
    companion object {
        fun register(c: Context) {
            if (c.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED) return
            try {
                HealthServices.getClient(c).passiveMonitoringClient.setPassiveListenerServiceAsync(PassiveService::class.java,
                    PassiveListenerConfig.builder().setDataTypes(setOf(DataType.STEPS_DAILY, DataType.DISTANCE_DAILY, DataType.FLOORS_DAILY)).build())
            } catch (_: Exception) { }
        }
        /** Handy-Stand mit den eigenen Zählern der Uhr zusammenführen: Es gilt der höhere Wert von heute. */
        fun merge(c: Context, s: WatchState): WatchState {
            val p = c.getSharedPreferences("live", Context.MODE_PRIVATE)
            val today = LocalDate.now().toString()
            if (p.getString("date", "") != today) return s
            val steps = p.getLong("steps", 0); val dist = p.getFloat("dist", 0f) / 1000.0; val floors = p.getFloat("floors", 0f).toDouble()
            return if (s.date == today) s.copy(steps = maxOf(s.steps, steps), distKm = maxOf(s.distKm, dist), floors = maxOf(s.floors, floors))
            // Bis 4 Uhr läuft der Tag weiter (wie auf dem Handy) – nichts zurücksetzen
            else if (java.time.LocalTime.now().hour < 4) s
            // neuer Tag, das Handy hat noch nichts geschickt: Tageszähler beginnen mit den Werten der Uhr, und Werte von gestern
            // (Tagesform, Schlaf, Stress, Belastung, Puls) werden nicht als „heute“ gezeigt, bis das Handy die neuen schickt
            else s.copy(date = today, steps = steps, distKm = dist, floors = floors, kcal = 0.0, activeMin = 0.0,
                form = null, sleepScore = null, sleepMin = 0.0, strain = null, stressMin = null, recMin = null,
                activityScore = null, activityParts = emptyList(), hrNow = null, hrNowAt = null, journalToday = null, question = null, questionText = null)
        }
    }
}

/** Meldungen direkt auf der Uhr, mit Vibration. */
object WatchNotify {
    fun show(c: Context, id: Int, title: String, text: String, screen: String) {
        if (c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val nm = c.getSystemService(android.app.NotificationManager::class.java)
        nm.createNotificationChannel(android.app.NotificationChannel("coach", "Coach", android.app.NotificationManager.IMPORTANCE_HIGH).apply { enableVibration(true); vibrationPattern = longArrayOf(0, 120, 90, 120) })
        val pi = android.app.PendingIntent.getActivity(c, id, android.content.Intent(c, WearActivity::class.java).putExtra("screen", screen).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP),
            android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT)
        nm.notify(id, android.app.Notification.Builder(c, "coach").setSmallIcon(R.mipmap.ic_launcher).setContentTitle(title).setContentText(text)
            .setStyle(android.app.Notification.BigTextStyle().bigText(text)).setContentIntent(pi).setAutoCancel(true).build())
    }
}

/** Empfängt Daten vom Handy auch dann, wenn die App auf der Uhr geschlossen ist: Zifferblatt bleibt aktuell, Hinweise tippen an. */
/** Akkustand der Uhr ans Handy melden (höchstens alle 10 Minuten oder wenn er sich ändert) */
fun sendBattery(c: Context) {
    try {
        val b = c.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED)) ?: return
        val level = b.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1) * 100 / b.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val charging = b.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0) != 0
        val p = c.getSharedPreferences("fitness", Context.MODE_PRIVATE)
        val body = "$level|$charging"
        if (body == p.getString("bat_last", null) && System.currentTimeMillis() - p.getLong("bat_t", 0) < 10 * 60_000L) return
        kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) {
            kotlinx.coroutines.withTimeoutOrNull(5_000) {
                val nodes = com.google.android.gms.wearable.Wearable.getNodeClient(c).connectedNodes.await()
                nodes.forEach { n -> com.google.android.gms.wearable.Wearable.getMessageClient(c).sendMessage(n.id, "/battery", body.toByteArray()).await() }
                p.edit().putString("bat_last", body).putLong("bat_t", System.currentTimeMillis()).apply()
            }
        }
    } catch (_: Exception) { }
}

class WatchListener : com.google.android.gms.wearable.WearableListenerService() {
    override fun onDataChanged(buf: com.google.android.gms.wearable.DataEventBuffer) {
        buf.forEach { e ->
            try {
                if (e.type != com.google.android.gms.wearable.DataEvent.TYPE_CHANGED) return@forEach
                val m = com.google.android.gms.wearable.DataMapItem.fromDataItem(e.dataItem).dataMap
                when (e.dataItem.uri.path) {
                    "/state" -> { m.getString("json")?.let { Link.save(this, it) }; sendBattery(this) }
                    "/nudge" -> if (System.currentTimeMillis() - m.getLong("t") < 10 * 60_000L) {
                        val stress = m.getString("type") == "stress"
                        WatchNotify.show(this, 72, m.getString("title") ?: "Coach", (m.getString("text") ?: "") + if (stress) " Tippe für die Atemübung." else "", if (stress) "atem" else "pager")
                    }
                    "/answer" -> getSharedPreferences("fitness", Context.MODE_PRIVATE).edit().putString("answer", m.getString("a")).putString("answer_q", m.getString("q")).putLong("answer_t", System.currentTimeMillis()).apply()
                }
            } catch (_: Exception) { }
        }
    }
}

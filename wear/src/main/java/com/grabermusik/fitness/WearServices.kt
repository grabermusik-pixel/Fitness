package com.grabermusik.fitness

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
        fun start(c: Context) { try { c.startForegroundService(Intent(c, WorkoutService::class.java)) } catch (_: Exception) { } }
        fun stop(c: Context) { try { c.stopService(Intent(c, WorkoutService::class.java)) } catch (_: Exception) { } }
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
            // neuer Tag, das Handy hat noch nichts geschickt: Tageszähler beginnen mit den Werten der Uhr
            else s.copy(date = today, steps = steps, distKm = dist, floors = floors, kcal = 0.0, activeMin = 0.0)
        }
    }
}

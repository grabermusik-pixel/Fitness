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
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Laufendes Training am Handy. Lebt außerhalb der Oberfläche, damit es mit Bildschirm aus weiterläuft. */
object LiveRun {
    var sport by mutableStateOf<String?>(null)
    var running by mutableStateOf(false)
    var meters by mutableDoubleStateOf(0.0)
    var sets by mutableIntStateOf(0)
    var tick by mutableLongStateOf(0L)        // aktive Zeit in ms, jede Sekunde aktualisiert
    var startedAt = 0L
    private var accumulated = 0L
    private var resumedAt = 0L
    private val handler = Handler(Looper.getMainLooper())
    private var voice: Voice? = null
    private var lastKm = 0; private var lastMin = 0; private var bestSaid = false; private var best = 0.0

    val activeMs get() = accumulated + if (running) System.currentTimeMillis() - resumedAt else 0L

    private val ticker = object : Runnable {
        override fun run() {
            tick = activeMs
            announce()
            handler.postDelayed(this, 1000)
        }
    }

    fun start(ctx: Context, s: String, d: AppData) {
        stop(ctx)
        sport = s; meters = 0.0; sets = 0; accumulated = 0; startedAt = System.currentTimeMillis(); resumedAt = startedAt; running = true; tick = 0
        lastKm = 0; lastMin = 0; bestSaid = false
        best = d.workouts.filter { it.sport == s }.maxOfOrNull { it.distanceKm ?: 0.0 } ?: 0.0
        voice = if (d.settings.voice) Voice(ctx) else null
        handler.post(ticker)
        // GPS-Sportarten laufen als Vordergrunddienst weiter, auch mit Bildschirm aus
        if (s in GPS_SPORTS && ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED)
            try { ctx.startForegroundService(Intent(ctx, TrainingService::class.java)) } catch (_: Exception) { }
    }

    fun toggle() {
        if (running) { accumulated = activeMs; running = false } else { resumedAt = System.currentTimeMillis(); running = true }
        tick = activeMs
    }

    fun stop(ctx: Context) {
        if (running) { accumulated = activeMs; running = false }
        tick = accumulated
        handler.removeCallbacks(ticker)
        voice?.stop(); voice = null
        try { ctx.stopService(Intent(ctx, TrainingService::class.java)) } catch (_: Exception) { }
        sport = null
    }

    private fun announce() {
        val v = voice ?: return; val s = sport ?: return
        if (!running) return
        val km = meters / 1000; val ms = activeMs
        val pace = if (km > 0.05) (ms / 60000.0) / km else null
        val kmh = sportDef(s)?.speed == true
        if (s in GPS_SPORTS && km.toInt() > lastKm) {
            lastKm = km.toInt()
            v.say("Kilometer $lastKm. Zeit ${Voice.timeWords(ms / 1000)}." + (pace?.let { if (kmh) " Schnitt ${(60 / it).toInt()} Kilometer pro Stunde." else " Tempo ${Voice.paceWords(it)}." } ?: ""))
        } else if (s !in GPS_SPORTS && (ms / 300_000).toInt() > lastMin) { lastMin = (ms / 300_000).toInt(); v.say("${lastMin * 5} Minuten." + if (sets > 0) " $sets ${sportDef(s)?.counter ?: "Satz"}." else "") }
        if (!bestSaid && best > 1 && km > best) { bestSaid = true; v.say("Neue Bestmarke: deine längste Strecke beim $s!") }
    }
}

class TrainingService : Service() {
    private var last: Location? = null
    private val listener = LocationListener { loc ->
        if (LiveRun.running && loc.accuracy < 30f) { last?.let { prev -> val dd = prev.distanceTo(loc); if (dd in 2f..100f) LiveRun.meters += dd }; last = loc }
        else if (!LiveRun.running) last = null
    }

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, flags: Int, id: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("training", "Laufendes Training", NotificationManager.IMPORTANCE_LOW))
        val pi = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java).putExtra("route", "live:${LiveRun.sport ?: "Laufen"}"), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = Notification.Builder(this, "training").setSmallIcon(R.drawable.ic_fg).setContentTitle("${LiveRun.sport ?: "Training"} läuft").setContentText("Tippen, um zum Training zurückzukehren").setOngoing(true).setContentIntent(pi).build()
        try {
            if (android.os.Build.VERSION.SDK_INT >= 29) startForeground(77, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION) else startForeground(77, n)
            (getSystemService(Context.LOCATION_SERVICE) as LocationManager).requestLocationUpdates(LocationManager.GPS_PROVIDER, 2000L, 3f, listener, Looper.getMainLooper())
        } catch (e: Exception) { stopSelf() }
        return START_STICKY
    }

    override fun onDestroy() {
        try { (getSystemService(Context.LOCATION_SERVICE) as LocationManager).removeUpdates(listener) } catch (_: Exception) { }
        super.onDestroy()
    }
}

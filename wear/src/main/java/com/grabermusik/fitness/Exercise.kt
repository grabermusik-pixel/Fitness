package com.grabermusik.fitness

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.health.services.client.ExerciseUpdateCallback
import androidx.health.services.client.HealthServices
import androidx.health.services.client.data.Availability
import androidx.health.services.client.data.DataType
import androidx.health.services.client.data.ExerciseConfig
import androidx.health.services.client.data.ExerciseLapSummary
import androidx.health.services.client.data.ExerciseType
import androidx.health.services.client.data.ExerciseUpdate
import kotlinx.coroutines.guava.await
import java.time.Duration
import java.time.Instant

val SPORTS = listOf("Laufen", "Gehen", "Radfahren", "Wandern", "Krafttraining", "Intervalle", "Yoga", "Schwimmen")

fun typeOf(sport: String): ExerciseType = when (sport) {
    "Laufen" -> ExerciseType.RUNNING
    "Gehen" -> ExerciseType.WALKING
    "Radfahren" -> ExerciseType.BIKING
    "Wandern" -> ExerciseType.HIKING
    "Krafttraining" -> ExerciseType.STRENGTH_TRAINING
    "Intervalle" -> ExerciseType.HIGH_INTENSITY_INTERVAL_TRAINING
    "Yoga" -> ExerciseType.YOGA
    "Schwimmen" -> ExerciseType.SWIMMING_POOL
    else -> ExerciseType.WORKOUT
}

/** Misst ein Training mit Health Services: Puls, Distanz, Kalorien, aktive Zeit, Pulszonen. */
class Tracker(ctx: Context) {
    private val client = HealthServices.getClient(ctx).exerciseClient
    var hr by mutableDoubleStateOf(0.0)
    var dist by mutableDoubleStateOf(0.0)
    var kcal by mutableDoubleStateOf(0.0)
    var activeMs by mutableLongStateOf(0L)
    var paused by mutableStateOf(false)
    var running by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var maxHr = 0.0
    var maxHrUser = 185.0
    private var hrSum = 0.0
    private var hrN = 0
    val zoneMs = LongArray(5)
    private var lastT = 0L
    private var cp: ExerciseUpdate.ActiveDurationCheckpoint? = null
    var startedAt = 0L

    val avgHr: Double? get() = if (hrN == 0) null else hrSum / hrN
    fun zone(v: Double): Int = when { v < maxHrUser * 0.6 -> 0; v < maxHrUser * 0.7 -> 1; v < maxHrUser * 0.8 -> 2; v < maxHrUser * 0.9 -> 3; else -> 4 }

    private val cb = object : ExerciseUpdateCallback {
        override fun onExerciseUpdateReceived(update: ExerciseUpdate) {
            update.latestMetrics.getData(DataType.HEART_RATE_BPM).lastOrNull()?.value?.let { v ->
                if (v > 0) {
                    val now = System.currentTimeMillis()
                    if (lastT > 0 && !paused && hr > 0) zoneMs[zone(hr)] += now - lastT
                    lastT = now; hr = v; hrSum += v; hrN++; if (v > maxHr) maxHr = v
                }
            }
            update.latestMetrics.getData(DataType.DISTANCE_TOTAL)?.total?.let { dist = it }
            update.latestMetrics.getData(DataType.CALORIES_TOTAL)?.total?.let { kcal = it }
            update.activeDurationCheckpoint?.let { cp = it }
            val st = update.exerciseStateInfo.state
            paused = st.isPaused
            if (st.isEnded) running = false
        }
        override fun onLapSummaryReceived(lapSummary: ExerciseLapSummary) {}
        override fun onRegistered() {}
        override fun onRegistrationFailed(throwable: Throwable) { error = throwable.message }
        override fun onAvailabilityChanged(dataType: DataType<*, *>, availability: Availability) {}
    }

    fun tick() {
        val c = cp ?: return
        activeMs = c.activeDuration.toMillis() + if (!paused) Duration.between(c.time, Instant.now()).toMillis().coerceAtLeast(0) else 0
    }

    suspend fun start(sport: String, autoPause: Boolean) {
        try {
            val type = typeOf(sport)
            val caps = client.getCapabilitiesAsync().await()
            if (type !in caps.supportedExerciseTypes) { error = "$sport wird von dieser Uhr nicht unterstützt"; return }
            val tc = caps.getExerciseTypeCapabilities(type)
            val wanted: Set<DataType<*, *>> = setOf(DataType.HEART_RATE_BPM, DataType.CALORIES_TOTAL, DataType.DISTANCE_TOTAL)
            val types = wanted.filter { it in tc.supportedDataTypes }.toSet()
            val gps = DataType.LOCATION in tc.supportedDataTypes && sport in setOf("Laufen", "Gehen", "Radfahren", "Wandern")
            val cfg = ExerciseConfig.builder(type)
                .setDataTypes(types)
                .setIsAutoPauseAndResumeEnabled(autoPause && tc.supportsAutoPauseAndResume)
                .setIsGpsEnabled(gps)
                .build()
            client.setUpdateCallback(cb)
            client.startExerciseAsync(cfg).await()
            startedAt = System.currentTimeMillis(); running = true; error = null
        } catch (e: Exception) { error = e.message ?: "Start fehlgeschlagen" }
    }

    suspend fun pause() { try { client.pauseExerciseAsync().await() } catch (_: Exception) { } }
    suspend fun resume() { try { client.resumeExerciseAsync().await() } catch (_: Exception) { } }
    suspend fun end() { try { client.endExerciseAsync().await() } catch (_: Exception) { }; running = false }
}

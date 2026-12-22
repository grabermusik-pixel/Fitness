package com.grabermusik.fitness

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class KiOnDevice {
    @Test fun daten() { val c = InstrumentationRegistry.getInstrumentation().targetContext
        val t = LocalDate.now()
        fun ms(n: Long, h: Int, m: Int) = t.minusDays(n).atTime(h, m).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        fun d(n: Long) = t.minusDays(n).toString()
        val steps = List(24) { if (it in 8..21) 200 + it * 31 % 400 else 0 }
        val a = AppData(settings = Settings(onboarded = true, birthYear = 1985, heightCm = 182, mode = 2), days = (0L..60L).associate { n -> d(n) to Day(d(n), steps = if (n == 0L) 616 else 7000 + n * 311 % 6000, distanceM = 5200.0, floors = 6.0, activeKcal = if (n == 0L) 48.0 else 300.0 + n * 47 % 400, totalKcal = 1900.0 + n * 47 % 700, sleepMin = 400.0 + n * 13 % 70, deepMin = 80.0, remMin = 95.0, inBedMin = 480.0, wakeH = 7.0, bedH = 23.4, restingHr = 52.0 + n % 3, hrv = 55.0 + n % 9, trimp = if (n in 2..3) 210.0 else 20.0 + n * 7 % 50, zoneMin = listOf(20.0, 14.0, 5.0, 0.0, 0.0), hourSteps = steps, hourHr = List(24) { 60.0 + it }, stressMin = 40.0 + n * 9 % 60, recoveryMin = 60.0, weight = if (n % 6 == 0L) 81.0 + n / 30.0 else null) },
            workouts = listOf(Workout("a", "Heimtrainer", ms(0, 0, 5), 33.0, kcal = 210.0, avgHr = 118.0), Workout("b", "Krafttraining", ms(2, 17, 40), 62.0, kcal = 380.0, avgHr = 112.0, sets = 14), Workout("c", "Laufen", ms(4, 18, 10), 41.0, distanceKm = 6.4, kcal = 520.0, avgHr = 148.0), Workout("e", "Gehen", ms(8, 12, 0), 35.0, distanceKm = 2.9)),
            journal = mapOf(d(1) to listOf("Sauna"), d(3) to listOf("Auftritt / lange Nacht")), manualNaps = mapOf(d(1) to listOf("14:00–14:30")))
        Store.get(c).update { Scores.recomputeAll(a) }; Thread.sleep(4000) }
}

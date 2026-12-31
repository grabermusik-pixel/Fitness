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
            moods = (0L..75L).filter { it % 6 != 4L }.flatMap { n -> val g = n % 3 != 1L; listOf(MoodEntry("m$n", ms(n, 9, 10), d(n), if (g) (if (n % 4 == 0L) 5 else 4) else (if (n % 5 == 0L) 1 else 2), if (g) listOf("Zufrieden", "Motiviert") else listOf("Angst", "Gestresst"), if (g) listOf("Musik", "Freunde") else listOf("Zeitdruck", "Arbeit"))) + (if (n % 2 == 0L) listOf(MoodEntry("n$n", ms(n, 0, 20), d(n), 3, listOf("Müde"), listOf("Haushalt"))) else emptyList()) },
            journal = mapOf(d(1) to listOf("Sauna"), d(3) to listOf("Auftritt / lange Nacht")), manualNaps = mapOf(d(1) to listOf("14:00–14:30")))
        // Bericht als Bild und als PDF in den Medienspeicher legen und wie ein Nutzer übernehmen
        val txt = listOf("MRT der Lendenwirbelsäule nativ", "Patient: Max Mustermann", "Ventrolisthese LWK 4/LWK 5, Osteochondrose,", "Bandscheibenvorwölbung.", "Beurteilung: Spondylolyse LWK 4/5 (Grad 2).", "Einengungen der Neuroforamina.")
        fun draw(cv: android.graphics.Canvas) { cv.drawColor(android.graphics.Color.WHITE); val pt = android.graphics.Paint().apply { textSize = 26f; color = android.graphics.Color.BLACK }; txt.forEachIndexed { i, l -> cv.drawText(l, 40f, 80f + i * 44f, pt) } }
        fun put(mime: String, name: String, w: (java.io.OutputStream) -> Unit): android.net.Uri { val v = android.content.ContentValues().apply { put("_display_name", name); put("mime_type", mime) }
            val u = c.contentResolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, v)!!; c.contentResolver.openOutputStream(u)!!.use(w); return u }
        val bmp = android.graphics.Bitmap.createBitmap(600, 400, android.graphics.Bitmap.Config.ARGB_8888).also { draw(android.graphics.Canvas(it)) }
        val img = put("image/png", "b.png") { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        val pdf = put("application/pdf", "b.pdf") { o -> val d2 = android.graphics.pdf.PdfDocument(); val pg = d2.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(600, 400, 1).create()); draw(pg.canvas); d2.finishPage(pg); d2.writeTo(o); d2.close() }
        val files = Findings.import(c, img) + Findings.import(c, pdf)
        val read = kotlinx.coroutines.runBlocking { Findings.read(c, files) }; android.util.Log.i("KITEST", "GELESEN " + read.replace('\n', '|'))
        org.junit.Assert.assertEquals(2, files.size); org.junit.Assert.assertTrue(read, Care.rules(Finding("x", "", report = read)).size == 1 && Care.grade(read) == 2 && Care.narrow(read))
        val g = java.io.File(c.cacheDir, "g.jpg"); org.junit.Assert.assertTrue(Vision.import(c, img, g))
        val find = Finding("f1", d(4), "Rücken", "MRT Lendenwirbelsäule", files, read, "", emptyList())
        Store.get(c).update { Scores.recomputeAll(a.copy(findings = listOf(find))).let { x -> val st = System.currentTimeMillis() - 7_200_000L; val sm = (0 until 33 * 12).map { i -> val m = i / 12.0
                st + i * 5000L to (if (m < 5) 85 + 25 * kotlin.math.sin(m * 3) else if (m < 32) 98 + (m - 5) * 1.4 + 2 * kotlin.math.sin(m * 7) else 120.0 - (m - 32) * 14).toInt() }
                val rad = Pulse.apply(Workout("hc-rad", "Indoor-Rad", st, 33.0, kcal = 139.0, source = "Pixel Watch (Fitbit)"), Pulse.of(sm, st, st + 33 * 60_000L, 69.0, 186.0)!!)
                
                x.copy(workouts = listOf(rad) + x.workouts, settings = x.settings.copy(heightCm = 169), goal = Goal(target = 75.0, startValue = 82.0, startDate = d(20), endDate = t.plusWeeks(12).toString(), daysPerWeek = 4), measures = listOf(Measure(dateMinus(today(), 27), weight = 79.0, comp = mapOf("Gewicht" to 79.0, "Körperfett" to 21.4, "Knochenmasse" to 3.1, "Körperwasser" to 55.9, "Viszerales Fett" to 8.5)),
                    Measure(today(), weight = 78.1, comp = mapOf("Gewicht" to 78.1, "Körperfett" to 21.7, "Knochenmasse" to 3.1, "Körperwasser" to 56.5, "Viszerales Fett" to 8.0))))}.let { x -> x.copy(gymPlan = Gym.plan(x, emptyList(), "Muskelaufbau", 45)) } }; Thread.sleep(4000) }
}

package com.grabermusik.fitness

import android.content.Intent
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class KiOnDevice {
    private val c = InstrumentationRegistry.getInstrumentation().targetContext
    @Test fun a_appStartet() { c.startActivity(Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); Thread.sleep(15000); Log.i("KITEST", "App laeuft") }
    @Test fun b_kiAntwortet() { runBlocking {
        val f = Gemma.file(c); android.system.Os.symlink("/data/local/tmp/m.litertlm", f.path); assertTrue("Modell da ${f.length()}", Gemma.ready(c))
        val d = AppData(days = (0L..30L).associate { n -> val k = dateMinus(today(), n); k to Day(k, steps = if (n == 0L) 900 else 8000 + n * 37, sleepMin = if (n == 0L) 352.0 else 430.0 + n % 5 * 9, restingHr = 52.0 + n % 3, hrv = 55.0 + n % 7, form = 74 + (n % 6).toInt(), sleepScore = 72, energy = 60, wakeH = 7.0, bedH = 23.3) })
        Ki.facts(d, "Wie habe ich geschlafen?").lines().forEach { Log.i("KITEST", "D| $it") }
        for (q in listOf("Wie habe ich geschlafen?", "Was soll ich heute trainieren?")) { val p = Ki.prompt(Ki.facts(d, q), emptyList(), q); val t = System.currentTimeMillis()
            val a = Gemma.stream(c, Ki.SYSTEM, com.google.ai.edge.litertlm.Contents.of(p), 450).toList().joinToString(""); Log.i("KITEST", "F: $q | A: ${Ki.clean(a).replace('\n', ' ')} | seltsam=${Ki.strangeNumbers(Ki.clean(a), p)} | ${System.currentTimeMillis() - t} ms"); assertTrue(a.length > 10) }
        val b = android.graphics.Bitmap.createBitmap(768, 768, android.graphics.Bitmap.Config.ARGB_8888); val cv = android.graphics.Canvas(b); cv.drawColor(android.graphics.Color.GRAY); cv.drawText("LEG PRESS", 120f, 400f, android.graphics.Paint().apply { textSize = 90f; color = android.graphics.Color.WHITE })
        val o = java.io.File(c.cacheDir, "t.jpg"); o.outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it) }
        Log.i("KITEST", "Schild: ${Vision.recognize(o, false)}")
        Log.i("KITEST", "Bild roh: ${Gemma.image(c, "Du erkennst Trainingsgeräte und antwortest nur mit gültigem JSON.", b, "Welches Gerät? Antworte nur mit JSON: {\"name\": Gerätename}")}")
    } }
}

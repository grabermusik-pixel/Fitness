package com.grabermusik.fitness

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.*
import androidx.core.content.FileProvider
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/** Erinnerung 30 Minuten vor der idealen Schlafenszeit. */
object BedtimeReminder {
    fun schedule(ctx: Context) {
        val d = Store.get(ctx).value
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(ctx, 7, Intent(ctx, BedtimeReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        if (d.settings.notif["Schlafenszeit"] == false) { am.cancel(pi); return }
        val b = Insights.bedtime(d) ?: return
        val at = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() + ((b.from - 0.5) * 3_600_000).toLong()   // 30 Minuten vorher
        if (at > System.currentTimeMillis()) am.set(AlarmManager.RTC_WAKEUP, at, pi)
    }
}

class BedtimeReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        val d = Store.get(ctx).value
        val b = Insights.bedtime(d) ?: return
        // Auftritt oder lange Nacht für heute markiert: keine Erinnerung ans Bett, die du ohnehin nicht einhalten kannst
        // (klingelt sie erst nach Mitternacht, gilt die Markierung vom Vortag)
        val evening = if (java.time.LocalTime.now().hour < 4) dateMinus(today(), 1) else today()
        if (Situ.has(d, evening, Situ.GIG)) return
        // erscheint auch auf der Uhr; Antippen startet die 4-7-8-Atemübung
        Engine.notify(ctx, 4711, "Bald Schlafenszeit (${Insights.clock(b.from)})", "Ideal ins Bett zwischen ${Insights.clock(b.from)} und ${Insights.clock(b.to)} – für ${hm(b.need)} Std. Schlaf. Licht dimmen, Bildschirm weg – tippe für eine kurze Atemübung zum Abschalten.", "atem:Einschlafen")
    }
}

/** Teilbare Grafik (Hochformat 1080×1350) für Trainings und Erfolge. */
object ShareCard {
    fun share(ctx: Context, accent: Int, kicker: String, title: String, big: String, unit: String, stats: List<Pair<String, String>>) {
        val w = 1080; val h = 1350
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), Color.parseColor("#101412"), Color.parseColor("#1D2420"), Shader.TileMode.CLAMP) })
        c.drawCircle(w * 0.85f, h * 0.12f, 420f, Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = RadialGradient(w * 0.85f, h * 0.12f, 420f, Color.argb(110, Color.red(accent), Color.green(accent), Color.blue(accent)), Color.TRANSPARENT, Shader.TileMode.CLAMP) })
        val bold = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        fun p(size: Float, color: Int, b: Boolean = false) = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; this.color = color; typeface = if (b) bold else Typeface.DEFAULT }
        var y = 170f
        c.drawText(kicker.uppercase(), 80f, y, p(38f, accent, true).apply { letterSpacing = 0.12f }); y += 100
        c.drawText(title, 80f, y, p(76f, Color.WHITE, true)); y += 300
        val bp = p(260f, Color.WHITE, true)
        c.drawText(big, 70f, y, bp)
        c.drawText(unit, 90f + bp.measureText(big), y, p(70f, Color.parseColor("#9AA39E"), true)); y += 140
        c.drawRoundRect(RectF(80f, y, w - 80f, y + 6f), 3f, 3f, Paint().apply { color = accent }); y += 110
        stats.take(4).chunked(2).forEach { row ->
            row.forEachIndexed { i, (k, v) ->
                val x = 80f + i * 480f
                c.drawText(k, x, y, p(36f, Color.parseColor("#9AA39E")))
                c.drawText(v, x, y + 80f, p(64f, Color.WHITE, true))
            }
            y += 190
        }
        c.drawText("Fitness · ${java.time.LocalDate.now().format(java.time.format.DateTimeFormatter.ofPattern("d. MMMM yyyy", java.util.Locale.GERMANY))}", 80f, h - 80f, p(34f, Color.parseColor("#6E7772")))
        val dir = File(ctx.cacheDir, "teilen").apply { mkdirs() }
        val f = File(dir, "fitness.png"); f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(send, "Teilen").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}

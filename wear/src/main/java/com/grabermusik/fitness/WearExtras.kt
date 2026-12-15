package com.grabermusik.fitness

import android.content.ComponentName
import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.roundToInt

/** Aktualisiert Kacheln und Zifferblatt-Anzeigen, sobald neue Daten vom Handy kommen. */
object Surfaces {
    fun refresh(c: Context) {
        try { TileService.getUpdater(c).requestUpdate(FormTile::class.java) } catch (_: Exception) { }
        try { TileService.getUpdater(c).requestUpdate(GoalsTile::class.java) } catch (_: Exception) { }
        listOf(FormComplication::class.java, EnergyComplication::class.java, StrainComplication::class.java, StepsComplication::class.java, CoachComplication::class.java, NowComplication::class.java).forEach {
            try { ComplicationDataSourceUpdateRequester.create(c, ComponentName(c, it)).requestUpdateAll() } catch (_: Exception) { }
        }
    }
}

private fun de1(v: Double) = String.format(java.util.Locale.GERMANY, "%.1f", v)

@Composable
fun StrainFace(s: WatchState, go: (String) -> Unit) {
    val p = LocalW.current
    val v = ((s.strain ?: 0.0) / 21).toFloat()
    val a = animIn(v)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(6.dp)) {
            val sw = 12.dp.toPx(); val tl = Offset(sw / 2, sw / 2); val sz = Size(size.width - sw, size.height - sw)
            drawArc(p.line, 135f, 270f, false, tl, sz, style = Stroke(sw, cap = StrokeCap.Round))
            drawArc(p.accent.copy(alpha = 0.35f), 135f + (s.strainLow / 21 * 270).toFloat(), ((s.strainHigh - s.strainLow) / 21 * 270).toFloat(), false, tl, sz, style = Stroke(sw, cap = StrokeCap.Butt))
            drawArc(p.blue, 135f, 270f * a, false, tl, sz, style = Stroke(sw, cap = StrokeCap.Round))
        }
        Column(Modifier.fillMaxWidth(0.72f), horizontalAlignment = Alignment.CenterHorizontally) {
            WText("Belastung", 12, FontWeight.SemiBold, p.muted)
            WText(s.strain?.let { de1(it) } ?: "–", 36, FontWeight.Bold)
            WText("Ziel ${s.strainLow.roundToInt()}–${s.strainHigh.roundToInt()}", 13, FontWeight.SemiBold, p.accentText)
            Spacer(Modifier.height(6.dp))
            s.stressMin?.let { WText("Stress ${it.roundToInt()} · Ruhe ${(s.recMin ?: 0.0).roundToInt()} min", 11, color = p.muted, maxLines = 1) }
            s.bedtime?.let { WText("Ins Bett ab $it", 11, color = p.blue) }
            Spacer(Modifier.height(6.dp))
            Box(Modifier.clip(CircleShape).background(p.card).clickable { go("atem") }.padding(horizontal = 14.dp, vertical = 8.dp)) { WText("Atmen", 13, FontWeight.SemiBold) }
        }
    }
}

@Composable
fun BreathWatch(done: () -> Unit) {
    val p = LocalW.current
    val ctx = LocalContext.current
    val modes = listOf("Entspannen" to listOf("Ein" to 4, "Aus" to 6), "Fokus" to listOf("Ein" to 4, "Halten" to 4, "Aus" to 4, "Halten" to 4))
    var mode by remember { mutableStateOf(0) }
    var running by remember { mutableStateOf(false) }
    var phase by remember { mutableStateOf("Bereit") }
    val sc = remember { Animatable(0.55f) }
    LaunchedEffect(running, mode) {
        if (!running) { phase = "Bereit"; sc.animateTo(0.55f, tween(500)); return@LaunchedEffect }
        val end = System.currentTimeMillis() + 60_000L
        while (isActive && System.currentTimeMillis() < end) {
            for ((n, sec) in modes[mode].second) {
                phase = n; vibrate(ctx, if (n == "Ein") 50 else 25)
                val t = when (n) { "Ein" -> 1f; "Aus" -> 0.55f; else -> sc.value }
                if (t != sc.value) sc.animateTo(t, tween(sec * 1000, easing = LinearEasing)) else delay(sec * 1000L)
            }
        }
        running = false; vibrate(ctx, 150); done()
    }
    Box(Modifier.fillMaxSize().clickable { running = !running }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(170.dp).scale(sc.value).clip(CircleShape).background(p.accent.copy(alpha = 0.3f)))
        Box(Modifier.size(120.dp).scale(sc.value).clip(CircleShape).background(p.accent.copy(alpha = 0.6f)))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            WText(phase, 20, FontWeight.Bold)
            if (!running) {
                WText(modes[mode].first, 13, FontWeight.SemiBold, p.accentText, Modifier.clickable { mode = (mode + 1) % modes.size })
                WText("Tippen: 1 Minute", 11, color = p.muted)
            }
        }
    }
}

/** Der Coach auf der Uhr: derselbe Satz wie auf dem Handy. */
@Composable
fun CoachFace(s: WatchState) {
    val p = LocalW.current
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(Modifier.fillMaxWidth(0.74f), horizontalAlignment = Alignment.CenterHorizontally) {
            WText("✦ Coach", 11, FontWeight.SemiBold, p.accentText)
            Spacer(Modifier.height(2.dp))
            WText(s.coachTitle ?: "", 15, FontWeight.Bold, maxLines = 2)
            Spacer(Modifier.height(3.dp))
            WText(s.coachText ?: "", 11, color = p.muted, maxLines = 5)
            s.energy?.let { Spacer(Modifier.height(4.dp)); WText("Energie $it %", 12, FontWeight.SemiBold, p.warn) }
        }
    }
}

/** Tageszusammenfassung des Coachs – öffnet sich über die Coach-Taste auf dem Zifferblatt und wird vorgelesen. */
@Composable
fun SummaryScreen(s: WatchState) {
    val p = LocalW.current; val ctx = LocalContext.current
    val lines = s.summary.ifEmpty { listOf("Noch keine Werte. Öffne die App am Handy.") }
    DisposableEffect(Unit) {
        var tts: android.speech.tts.TextToSpeech? = null
        if (s.voice) tts = android.speech.tts.TextToSpeech(ctx) { ok -> if (ok == android.speech.tts.TextToSpeech.SUCCESS) { tts?.language = java.util.Locale.GERMAN; tts?.speak(lines.joinToString(" "), android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "tag") } }
        onDispose { try { tts?.stop(); tts?.shutdown() } catch (_: Exception) { } }
    }
    androidx.wear.compose.foundation.lazy.ScalingLazyColumn(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        item { WText("✦ Dein Tag", 13, FontWeight.SemiBold, p.accentText) }
        lines.forEach { l -> item { WText(l, 14, modifier = Modifier.fillMaxWidth(0.82f).padding(vertical = 3.dp), maxLines = 4) } }
    }
}

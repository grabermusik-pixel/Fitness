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
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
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
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Aktualisiert Kacheln und Zifferblatt-Anzeigen, sobald neue Daten vom Handy kommen. */
object Surfaces {
    fun refresh(c: Context) {
        try { TileService.getUpdater(c).requestUpdate(FormTile::class.java) } catch (_: Exception) { }
        try { TileService.getUpdater(c).requestUpdate(GoalsTile::class.java) } catch (_: Exception) { }
        listOf(CoachTile::class.java, EnergyTile::class.java, PlanTile::class.java, TodayTile::class.java, MorningTile::class.java).forEach { try { TileService.getUpdater(c).requestUpdate(it) } catch (_: Exception) { } }
        listOf(FormComplication::class.java, EnergyComplication::class.java, StrainComplication::class.java, StepsComplication::class.java, CoachComplication::class.java, NowComplication::class.java, SleepComplication::class.java, SleepTimeComplication::class.java, StressComplication::class.java, RestHrComplication::class.java, HrvComplication::class.java, KcalComplication::class.java, ActivityComplication::class.java, PulseComplication::class.java, ActiveComplication::class.java, DistComplication::class.java, WeightComplication::class.java).forEach {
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
    // Während der Atemübung bleibt der Bildschirm an
    val keepView = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(Unit) { keepView.keepScreenOn = true; onDispose { keepView.keepScreenOn = false } }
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

/** Tageszusammenfassung des Coachs – öffnet sich über die Coach-Taste auf dem Zifferblatt und wird vorgelesen. Fragen per Sprache. */
@Composable
fun SummaryScreen(s: WatchState, go: (String) -> Unit) {
    val p = LocalW.current; val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val lines = s.summary.ifEmpty { listOf("Noch keine Werte. Öffne die App am Handy.") }
    var question by remember { mutableStateOf<String?>(null) }
    var answer by remember { mutableStateOf<String?>(null) }
    val tts = remember { arrayOfNulls<android.speech.tts.TextToSpeech>(1) }
    fun say(t: String) { if (s.voice) try { tts[0]?.speak(t, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "coach") } catch (_: Exception) { } }
    DisposableEffect(Unit) {
        tts[0] = android.speech.tts.TextToSpeech(ctx) { ok -> if (ok == android.speech.tts.TextToSpeech.SUCCESS) { tts[0]?.let { Speech.setup(ctx, it) }; say(Speech.greeting() + " " + lines.joinToString(" ")) } }
        onDispose { try { tts[0]?.stop(); tts[0]?.shutdown() } catch (_: Exception) { } }
    }
    val speech = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { r ->
        val q = r.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (q != null) {
            question = q; answer = null
            val asked = System.currentTimeMillis()
            scope.launch {
                Link.send(ctx, "/ask", q)
                val pr = ctx.getSharedPreferences("fitness", Context.MODE_PRIVATE)
                var n = 0
                while (isActive && n < 40) { delay(500); n++
                    if (pr.getLong("answer_t", 0) >= asked - 2000 && pr.getString("answer_q", "") == q) { answer = pr.getString("answer", ""); say(answer ?: ""); break } }
                if (answer == null) answer = "Keine Antwort vom Handy. Ist es in der Nähe?"
            }
        }
    }
    val crownSt4 = androidx.wear.compose.foundation.lazy.rememberScalingLazyListState()  // Drehkrone scrollt
    androidx.wear.compose.foundation.lazy.ScalingLazyColumn(Modifier.fillMaxSize().crown(crownSt4), state = crownSt4, horizontalAlignment = Alignment.CenterHorizontally) {
        item { WText("✦ Dein Tag", 13, FontWeight.SemiBold, p.accentText) }
        if (question != null) {
            item { WText("„$question“", 12, color = p.muted, modifier = Modifier.fillMaxWidth(0.8f), maxLines = 3) }
            item { WText(answer ?: "Ich schaue nach …", 14, modifier = Modifier.fillMaxWidth(0.82f).padding(vertical = 3.dp), maxLines = 12) }
        } else lines.forEach { l -> item { WText(l, 14, modifier = Modifier.fillMaxWidth(0.82f).padding(vertical = 3.dp), maxLines = 4) } }
        item { CapButton("Frag mich", p.accent, p.onAccent, Modifier.fillMaxWidth(0.7f).padding(top = 4.dp)) {
            try { speech.launch(android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "de-DE")) } catch (_: Exception) { question = "Sprache"; answer = "Spracheingabe ist auf dieser Uhr nicht verfügbar." }
        } }
        item { CapButton(if (s.journalToday == null) "Tagebuch" else "Tagebuch ✓", p.card, p.text, Modifier.fillMaxWidth(0.7f).padding(top = 4.dp)) { go("tagebuch") } }
        item { CapButton("Stimme wählen", p.card, p.text, Modifier.fillMaxWidth(0.7f).padding(top = 4.dp)) { go("stimme") } }
        item { CapButton("Zifferblätter", p.card, p.text, Modifier.fillMaxWidth(0.7f).padding(top = 4.dp)) { go("zifferblaetter") } }
    }
}

/** Tagebuch am Handgelenk: antippen, was heute zutraf. */
@Composable
fun JournalWatch(s: WatchState, done: () -> Unit) {
    val p = LocalW.current; val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var sel by remember { mutableStateOf(s.journalToday.orEmpty().toSet()) }
    val crownSt5 = androidx.wear.compose.foundation.lazy.rememberScalingLazyListState()  // Drehkrone scrollt
    androidx.wear.compose.foundation.lazy.ScalingLazyColumn(Modifier.fillMaxSize().crown(crownSt5), state = crownSt5, horizontalAlignment = Alignment.CenterHorizontally) {
        item { WText("Was war heute?", 13, FontWeight.SemiBold, p.accentText) }
        s.habits.forEach { h -> item {
            val on = h in sel
            CapButton(h, if (on) p.accent else p.card, if (on) p.onAccent else p.text, Modifier.fillMaxWidth(0.86f).padding(vertical = 2.dp)) { sel = if (on) sel - h else sel + h }
        } }
        item { CapButton("Speichern", p.blue, p.onAccent, Modifier.fillMaxWidth(0.7f).padding(top = 6.dp)) {
            scope.launch { Link.send(ctx, "/journal", (listOf(java.time.LocalDate.now().toString()) + sel).joinToString("\n")) }
            vibrate(ctx); done()
        } }
    }
}

/** Stimme des Coachs auswählen: antippen spielt eine Hörprobe. */
@Composable
fun VoiceScreen() {
    val p = LocalW.current; val ctx = LocalContext.current
    var list by remember { mutableStateOf(listOf<android.speech.tts.Voice>()) }
    var name by remember { mutableStateOf(Speech.chosen(ctx)) }
    var rate by remember { mutableStateOf(Speech.rate(ctx)) }
    var pitch by remember { mutableStateOf(Speech.pitch(ctx)) }
    val tts = remember { arrayOfNulls<android.speech.tts.TextToSpeech>(1) }
    fun sample() { tts[0]?.let { Speech.setup(ctx, it); it.speak("${Speech.greeting()} Ich bin dein Coach. Deine Tagesform ist heute gut.", android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "probe") } }
    DisposableEffect(Unit) {
        tts[0] = android.speech.tts.TextToSpeech(ctx) { ok -> if (ok == android.speech.tts.TextToSpeech.SUCCESS) tts[0]?.let { Speech.setup(ctx, it); list = Speech.voices(ctx, it); if (name == null) name = it.voice?.name } }
        onDispose { try { tts[0]?.stop(); tts[0]?.shutdown() } catch (_: Exception) { } }
    }
    val crownSt6 = androidx.wear.compose.foundation.lazy.rememberScalingLazyListState()  // Drehkrone scrollt
    androidx.wear.compose.foundation.lazy.ScalingLazyColumn(Modifier.fillMaxSize().crown(crownSt6), state = crownSt6, horizontalAlignment = Alignment.CenterHorizontally) {
        item { WText("Stimme des Coachs", 13, FontWeight.SemiBold, p.accentText) }
        if (list.isEmpty()) item { WText("Keine deutsche Stimme gefunden. Installiere auf der Uhr „Sprachausgabe von Google“ mit Deutsch.", 12, color = p.muted, modifier = Modifier.fillMaxWidth(0.8f), maxLines = 5) }
        list.forEachIndexed { i, v -> item {
            val on = v.name == name
            CapButton(Speech.label(i, v), if (on) p.accent else p.card, if (on) p.onAccent else p.text, Modifier.fillMaxWidth(0.86f).padding(vertical = 2.dp)) { name = v.name; Speech.save(ctx, name = v.name); sample() }
        } }
        item { WText("Tempo", 12, color = p.muted, modifier = Modifier.padding(top = 6.dp)) }
        item { Row(Modifier.fillMaxWidth(0.9f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("Ruhig" to 0.88f, "Normal" to 0.96f, "Zügig" to 1.08f).forEach { (l, r) -> CapButton(l, if (rate == r) p.accent else p.card, if (rate == r) p.onAccent else p.text, Modifier.weight(1f)) { rate = r; Speech.save(ctx, rate = r); sample() } }
        } }
        item { WText("Tonhöhe", 12, color = p.muted, modifier = Modifier.padding(top = 6.dp)) }
        item { Row(Modifier.fillMaxWidth(0.9f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("Tief" to 0.9f, "Normal" to 1.0f, "Hoch" to 1.1f).forEach { (l, r) -> CapButton(l, if (pitch == r) p.accent else p.card, if (pitch == r) p.onAccent else p.text, Modifier.weight(1f)) { pitch = r; Speech.save(ctx, pitch = r); sample() } }
        } }
    }
}

/** Drehkrone scrollt die Liste (Wear OS: Krone und Lünette). */
@androidx.compose.runtime.Composable
fun Modifier.crown(state: androidx.compose.foundation.gestures.ScrollableState): Modifier {
    val fr = androidx.compose.runtime.remember { androidx.compose.ui.focus.FocusRequester() }
    val sc = androidx.compose.runtime.rememberCoroutineScope()
    androidx.compose.runtime.LaunchedEffect(Unit) { try { fr.requestFocus() } catch (_: Exception) { } }
    return this.onRotaryScrollEvent { e -> sc.launch { state.scrollBy(e.verticalScrollPixels) }; true }.focusRequester(fr).focusable()
}

package com.grabermusik.fitness

import android.Manifest
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.lifecycle.lifecycleScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.input.rotary.onRotaryScrollEvent
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.focusable
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.util.UUID
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Serializable
data class WatchState(
    val date: String = "",
    val steps: Long = 0, val stepsGoal: Double = 10000.0,
    val kcal: Double = 0.0, val kcalGoal: Double = 650.0,
    val activeMin: Double = 0.0, val activeGoal: Double = 30.0,
    val floors: Double = 0.0, val floorsGoal: Double = 10.0,
    val distKm: Double = 0.0, val distGoal: Double = 7.0,
    val sleepMin: Double = 0.0, val sleepGoal: Double = 480.0,
    val form: Int? = null, val sleepScore: Int? = null, val energy: Int? = null,
    val restingHr: Double? = null, val hrv: Double? = null,
    val weight: Double? = null, val weightGoal: Double? = null,
    val strain: Double? = null, val strainLow: Double = 8.0, val strainHigh: Double = 12.0,
    val favorites: List<String> = emptyList(),
    val runToday: RunSession? = null, val bestDist: Map<String, Double> = emptyMap(), val voice: Boolean = true,
    val stressMin: Double? = null, val recMin: Double? = null, val bedtime: String? = null, val bioAge: Double? = null, val coachTitle: String? = null, val coachText: String? = null, val summary: List<String> = emptyList(), val plan: List<String> = emptyList(), val energyNote: String? = null, val habits: List<String> = emptyList(), val journalToday: List<String>? = null, val bedAt: Long? = null,
    val accent: Long = 0xFFC6F24E, val mode: Int = 0,
    val question: String? = null, val questionText: String? = null,
    val planToday: String? = null, val planNext: String? = null, val planDone: Int = 0, val planTotal: Int = 0,
    val autoPause: Boolean = true, val birthYear: Int = 0,
    val activityScore: Int? = null, val activityParts: List<String> = emptyList(), val hrNow: Int? = null, val hrNowAt: Int? = null, val hrDayMin: Int? = null, val hrDayMax: Int? = null, val kcalTarget: Double? = null,
    val updated: Long = 0,
)

@Serializable data class Workout(val id: String, val sport: String, val start: Long, val durationMin: Double, val distanceKm: Double? = null, val kcal: Double? = null, val avgHr: Double? = null, val maxHr: Double? = null, val source: String = "Uhr-App", val rpe: Int? = null, val note: String? = null, val zoneMin: List<Double> = emptyList(), val sets: Int? = null)
@Serializable data class Measure(val date: String, val time: String = "", val weight: Double? = null, val bodyFat: Double? = null, val restingHr: Double? = null, val note: String = "", val source: String = "Uhr")
@Serializable data class DayTag(val date: String, val tags: List<String>, val note: String = "")

val J = Json { ignoreUnknownKeys = true; encodeDefaults = true }

class WPal(val dark: Boolean, val bg: Color, val card: Color, val line: Color, val text: Color, val muted: Color, val accent: Color, val accentText: Color, val onAccent: Color, val blue: Color, val warn: Color, val blue3: Color, val blue2: Color)
fun wpal(s: WatchState): WPal {
    val a = Color(s.accent); val dark = s.mode != 1
    val on = if (a.luminance() > 0.35f) Color(0xFF0D100F) else Color.White
    return if (dark) WPal(true, Color.Black, Color(0xFF252B28), Color(0xFF1E2421), Color(0xFFF2F5F3), Color(0xFF9BA5A0), a, a, on, Color(0xFF7CC4FF), Color(0xFFFF8A5B), Color(0xFFB9E0FF), Color(0xFF3D6E96))
    else WPal(false, Color.White, Color(0xFFE0E6E1), Color(0xFFE0E6E1), Color(0xFF121614), Color(0xFF59645E), a, lerp(a, Color.Black, 0.45f), on, Color(0xFF1F6FB2), Color(0xFFC4501F), Color(0xFF7FB2DD), Color(0xFF7FB2DD))
}
val LocalW = staticCompositionLocalOf { wpal(WatchState()) }

object Link {
    private fun prefs(c: Context) = c.getSharedPreferences("fitness", Context.MODE_PRIVATE)
    fun load(c: Context): WatchState = PassiveService.merge(c, try { J.decodeFromString(WatchState.serializer(), prefs(c).getString("state", null) ?: "{}") } catch (e: Exception) { WatchState() })
    fun save(c: Context, json: String) { prefs(c).edit().putString("state", json).apply(); Surfaces.refresh(c) }
    fun flag(c: Context, k: String) = prefs(c).getBoolean(k, false)
    fun setFlag(c: Context, k: String) = prefs(c).edit().putBoolean(k, true).apply()

    suspend fun send(c: Context, path: String, json: String) {
        val p = prefs(c)
        val queue = (p.getStringSet("queue", emptySet()) ?: emptySet()).toMutableSet()
        queue += "$path|$json"
        try {
            val nodes = Wearable.getNodeClient(c).connectedNodes.await()
            if (nodes.isNotEmpty()) {
                queue.toList().forEach { item ->
                    val pth = item.substringBefore('|'); val body = item.substringAfter('|')
                    nodes.forEach { n -> Wearable.getMessageClient(c).sendMessage(n.id, pth, body.toByteArray()).await() }
                    queue -= item
                }
            }
        } catch (_: Exception) { }
        p.edit().putStringSet("queue", queue).apply()
    }

    suspend fun fetch(c: Context): WatchState? = try {
        val items = Wearable.getDataClient(c).dataItems.await()
        var found: String? = null
        items.forEach { if (it.uri.path == "/state") found = DataMapItem.fromDataItem(it).dataMap.getString("json") }
        items.release()
        found?.also { save(c, it) }?.let { J.decodeFromString(WatchState.serializer(), it) }
    } catch (e: Exception) { null }
}

class WearActivity : ComponentActivity() {
    private var state by mutableStateOf(WatchState())
    private val listener = DataClient.OnDataChangedListener { buf: DataEventBuffer ->
        buf.forEach { e -> if (e.dataItem.uri.path == "/state") DataMapItem.fromDataItem(e.dataItem).dataMap.getString("json")?.let { Link.save(this, it); state = J.decodeFromString(WatchState.serializer(), it) } }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        state = Link.load(this)
        if (checkSelfPermission(android.Manifest.permission.ACTIVITY_RECOGNITION) != android.content.pm.PackageManager.PERMISSION_GRANTED || checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
            try { requestPermissions(arrayOf(android.Manifest.permission.ACTIVITY_RECOGNITION, android.Manifest.permission.POST_NOTIFICATIONS), 1) } catch (_: Exception) { }
        route(intent)

        setContent { WearApp(state) }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        route(intent)
    }

    /** Wohin ein Antippen auf dem Zifferblatt führt */
    private fun route(i: android.content.Intent?) {
        i ?: return
        if (i.getBooleanExtra("summary", false)) { navTo.value = "summary"; return }
        i.getStringExtra("page")?.let { jumpTo.value = it; navTo.value = "pager"; return }
        i.getStringExtra("screen")?.let { navTo.value = it }
    }

    override fun onResume() {
        super.onResume()
        Wearable.getDataClient(this).addListener(listener)
        PassiveService.register(this)
        state = Link.load(this)
        lifecycleScopeLaunch { Link.fetch(this)?.let { state = PassiveService.merge(this, it) }; Link.send(this, "/sync", "{}") }
    }

    override fun onPause() { super.onPause(); Wearable.getDataClient(this).removeListener(listener) }

    private fun lifecycleScopeLaunch(block: suspend () -> Unit) { lifecycleScope.launch { block() } }
}

fun vibrate(c: Context, ms: Long = 60) {
    try {
        val v = c.getSystemService(Vibrator::class.java)
        v?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
    } catch (_: Exception) { }
}

@Composable
fun WText(text: String, size: Int, weight: FontWeight = FontWeight.Normal, color: Color = LocalW.current.text, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Center, maxLines: Int = 2) =
    Text(text, modifier, color = color, fontSize = size.sp, fontWeight = weight, textAlign = align, maxLines = maxLines)

var startScreen = "pager"
/** Seite, auf die der Pager springen soll (vom Zifferblatt aus) */
val jumpTo = mutableStateOf<String?>(null)
/** Bildschirm, der vom Zifferblatt aus geöffnet werden soll */
val navTo = mutableStateOf<String?>(null)

@Composable
fun WearApp(s: WatchState) {
    val pal = wpal(s)
    var screen by remember { mutableStateOf(navTo.value ?: startScreen) }
    val nav by navTo
    LaunchedEffect(nav) { nav?.let { screen = it; navTo.value = null } }
    var sport by remember { mutableStateOf("Laufen") }
    CompositionLocalProvider(LocalW provides pal) {
        MaterialTheme {
            Box(Modifier.fillMaxSize().background(pal.bg)) {
                BackHandler(enabled = screen != "pager" && screen != "run") { screen = if (screen.startsWith("zb:")) "zifferblaetter" else "pager" }
                // vom Zifferblatt geöffnete Seite: Zurück schließt die App, statt in die Übersicht zu springen
                AnimatedContent(screen, transitionSpec = { (fadeIn(tween(220)) + scaleIn(tween(320), 0.92f)) togetherWith fadeOut(tween(120)) }, label = "w") { sc ->
                    when (sc) {
                        "sports" -> SportList(s) { sport = it; screen = "run" }
                        "run" -> RunScreen(s, sport.removePrefix("coach:"), if (sport.startsWith("coach:")) s.runToday else null) { screen = "pager" }
                        "atem" -> BreathWatch { screen = "pager" }
                        "summary" -> SummaryScreen(s) { screen = it }
                        "tagebuch" -> JournalWatch(s) { screen = "pager" }
                        "stimme" -> VoiceScreen()
                        "zifferblaetter" -> FaceGallery { screen = "zb:$it" }
                        else -> if (sc.startsWith("zb:")) FaceEditor(sc.substringAfter(':'))
                            else if (sc.startsWith("info:")) InfoScreen(s, sc.substringAfter(':')) { screen = it }
                            else Pages(s) { screen = it }
                    }
                }
            }
        }
    }
}

@Composable
fun Pages(s: WatchState, go: (String) -> Unit) {
    val pages = buildList { if (s.question != null) add("frage"); add("form"); if (s.coachTitle != null) add("coach"); add("ziele"); add("belastung"); add("plan"); add("gewicht"); add("zb") }
    val st = rememberPagerState(initialPage = jumpTo.value?.let { pages.indexOf(it) }?.takeIf { it >= 0 } ?: if (s.question != null) 1 else 0) { pages.size }
    val jump by jumpTo
    LaunchedEffect(jump) { jump?.let { pages.indexOf(it) }?.takeIf { it >= 0 }?.let { st.scrollToPage(it) }; jumpTo.value = null }
    val crownScope = androidx.compose.runtime.rememberCoroutineScope()
    val crownFr = androidx.compose.runtime.remember { androidx.compose.ui.focus.FocusRequester() }
    LaunchedEffect(Unit) { try { crownFr.requestFocus() } catch (_: Exception) { } }
    var crownAcc by androidx.compose.runtime.remember { mutableStateOf(0f) }
    Box(Modifier.fillMaxSize()) {
        HorizontalPager(st, Modifier.fillMaxSize()
            // Drehkrone blättert durch die Seiten
            .onRotaryScrollEvent { e -> crownAcc += e.verticalScrollPixels
                if (kotlin.math.abs(crownAcc) > 60f) { val dir = if (crownAcc > 0) 1 else -1; crownAcc = 0f
                    crownScope.launch { st.animateScrollToPage((st.currentPage + dir).coerceIn(0, pages.size - 1)) } }
                true }
            .focusRequester(crownFr).focusable()) { i ->
            when (pages[i]) {
                "frage" -> Question(s)
                "ziele" -> GoalsFace(s)
                "form" -> FormFace(s)
                "plan" -> PlanFace(s, go)
                "zb" -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    WText("Zifferblätter", 14, FontWeight.SemiBold); Spacer(Modifier.height(6.dp))
                    CapButton("Auswählen", LocalW.current.accent, LocalW.current.onAccent, Modifier.fillMaxWidth(0.6f)) { go("zifferblaetter") }
                } }
                "coach" -> CoachFace(s)
                "belastung" -> StrainFace(s, go)
                else -> WeightFace(s)
            }
        }
        // Alter der Daten: sind sie älter als 30 Minuten (Handy nicht erreichbar), steht klein „Stand 14:20“ oben
        if (s.updated > 0 && System.currentTimeMillis() - s.updated > 30 * 60_000L)
            WText("Stand " + java.text.SimpleDateFormat("HH:mm", java.util.Locale.GERMANY).format(java.util.Date(s.updated)), 11, color = LocalW.current.muted,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 10.dp))
        Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            pages.indices.forEach { i -> Box(Modifier.size(if (i == st.currentPage) 6.dp else 4.dp).clip(CircleShape).background(if (i == st.currentPage) LocalW.current.text else LocalW.current.muted.copy(alpha = 0.5f))) }
        }
    }
}

@Composable
fun animIn(target: Float, delayMs: Int = 0): Float {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(delayMs.toLong()); shown = true }
    val a by animateFloatAsState(if (shown) target.coerceIn(0f, 1f) else 0f, spring(0.75f, 40f), label = "a")
    return a
}

@Composable
fun GoalsFace(s: WatchState) {
    val p = LocalW.current
    val ctx = LocalContext.current
    val g = listOf(
        Triple(s.steps.toDouble() / s.stepsGoal, p.accent, "Schritte"), Triple(s.kcal / s.kcalGoal, p.warn, "Kalorien"), Triple(s.activeMin / s.activeGoal, p.blue, "Aktive Min."),
        Triple(s.floors / s.floorsGoal, p.blue3, "Etagen"), Triple(s.distKm / s.distGoal, p.blue2, "Kilometer"), Triple(s.sleepMin / s.sleepGoal, p.muted, "Schlaf"))
    val fr = g.mapIndexed { i, x -> animIn(x.first.toFloat(), 150 + i * 100) }
    val reached = g.count { it.first >= 1 }
    var party by remember { mutableStateOf(false) }
    LaunchedEffect(reached, s.date) {
        val key = "feier-${s.date}-$reached"
        if (reached > 0 && s.date == LocalDate.now().toString() && !Link.flag(ctx, key)) { Link.setFlag(ctx, key); party = true; vibrate(ctx, 250); delay(4000); party = false }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = 7.dp.toPx(); val tl = Offset(sw / 2 + 2, sw / 2 + 2); val sz = Size(size.width - sw - 4, size.height - sw - 4)
            g.forEachIndexed { i, x ->
                val start = -87f + i * 60f
                drawArc(p.line, start, 54f, false, tl, sz, style = Stroke(sw, cap = StrokeCap.Round))
                if (fr[i] > 0.01f) drawArc(x.second, start, 54f * fr[i], false, tl, sz, style = Stroke(sw, cap = StrokeCap.Round))
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            WText("Tagesziele", 12, FontWeight.SemiBold, p.muted)
            Spacer(Modifier.height(4.dp))
            val cells = listOf(
                "%,d".format(s.steps).replace(',', '.') to "/${(s.stepsGoal / 1000).roundToInt()}k", "${s.kcal.roundToInt()}" to "/${s.kcalGoal.roundToInt()}",
                "${s.activeMin.roundToInt()}" to "/${s.activeGoal.roundToInt()} min", "${s.floors.roundToInt()}" to "/${s.floorsGoal.roundToInt()}",
                "%.1f".format(s.distKm).replace('.', ',') to "/${s.distGoal.roundToInt()} km", "${(s.sleepMin / 60).toInt()}:${"%02d".format((s.sleepMin % 60).toInt())}" to " Std.")
            cells.chunked(2).forEachIndexed { r, row ->
                Row(Modifier.fillMaxWidth(0.72f)) {
                    row.forEachIndexed { c, (v, u) ->
                        val idx = r * 2 + c
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(7.dp).clip(CircleShape).background(g[idx].second)); Spacer(Modifier.width(4.dp))
                            WText(v, 14, FontWeight.SemiBold, maxLines = 1); WText(u, 10, color = p.muted, maxLines = 1)
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
            WText("$reached von 6 erreicht", 12, FontWeight.SemiBold, p.accentText)
        }
        if (party) Celebration("Geschafft!", "$reached ${if (reached == 1) "Ziel" else "Ziele"} erreicht")
    }
}

@Composable
fun Celebration(title: String, sub: String) {
    val p = LocalW.current
    val inf = rememberInfiniteTransition(label = "c")
    val t by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "t")
    val cols = listOf(p.accent, p.blue, p.warn, p.blue3)
    Box(Modifier.fillMaxSize().background(p.bg.copy(alpha = 0.85f)), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            (0 until 16).forEach { i ->
                val ph = (t + i * 0.37f) % 1f
                val x = size.width * (0.1f + (i * 0.053f) % 0.8f)
                val y = -20f + ph * (size.height + 40f)
                rotate(ph * 540f, Offset(x, y)) { drawRect(cols[i % 4], Offset(x - 4, y - 6), Size(8.dp.toPx() / 1.5f, 12.dp.toPx() / 1.5f)) }
            }
        }
        val sc = animIn(1f)
        Column(Modifier.graphicsLayer { scaleX = 0.6f + 0.4f * sc; scaleY = 0.6f + 0.4f * sc; alpha = sc }, horizontalAlignment = Alignment.CenterHorizontally) {
            WText(title, 28, FontWeight.Bold); WText(sub, 14, FontWeight.SemiBold, p.accentText)
        }
    }
}

@Composable
fun FormFace(s: WatchState) {
    val p = LocalW.current
    val f = animIn((s.form ?: 0) / 100f, 100); val sl = animIn((s.sleepScore ?: 0) / 100f, 220); val en = animIn((s.energy ?: 0) / 100f, 340)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            listOf(Triple(0f, f, if ((s.form ?: 100) >= 70) p.accent else p.warn), Triple(16f, sl, p.blue), Triple(32f, en, p.warn)).forEach { (inset, v, c) ->
                val sw = 10.dp.toPx(); val o = inset.dp.toPx() + sw / 2 + 2; val sz = Size(size.width - 2 * o, size.height - 2 * o)
                drawArc(p.line, 120f, 300f, false, Offset(o, o), sz, style = Stroke(sw, cap = StrokeCap.Round))
                if (v > 0.01f) drawArc(c, 120f, 300f * v, false, Offset(o, o), sz, style = Stroke(sw, cap = StrokeCap.Round))
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            WText("Tagesform", 12, FontWeight.SemiBold, p.accentText)
            WText(s.form?.toString() ?: "–", 44, FontWeight.Bold, maxLines = 1)
            WText("Schlaf ${s.sleepScore ?: "–"}", 12, FontWeight.SemiBold, p.blue, maxLines = 1)
            WText("Energie ${s.energy?.let { "$it %" } ?: "–"}", 12, FontWeight.SemiBold, p.warn, maxLines = 1)
        }
        // Kurztext in der Lücke der Ringe unten
        WText(when { s.form == null -> "Keine Daten"; s.form >= 85 -> "Optimal"; s.form >= 70 -> "Gut erholt"; else -> "Schonen" }, 11, FontWeight.SemiBold, p.muted, Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp), maxLines = 1)
    }
}

@Composable
fun CapButton(text: String, color: Color, fg: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(color).clickable(onClick = onClick), contentAlignment = Alignment.Center) { WText(text, 13, FontWeight.SemiBold, fg, maxLines = 1) }
}

@Composable
fun PlanFace(s: WatchState, go: (String) -> Unit) {
    val p = LocalW.current
    Box(Modifier.fillMaxSize().clip(CircleShape)) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = 9.dp.toPx(); val tl = Offset(sw / 2 + 2, sw / 2 + 2); val sz = Size(size.width - sw - 4, size.height - sw - 4)
            val n = s.planTotal.coerceAtLeast(1); val seg = 360f / n
            (0 until n).forEach { i -> drawArc(if (i < s.planDone) p.accent else p.line, -90f + i * seg + 3, seg - 6, false, tl, sz, style = Stroke(sw, cap = StrokeCap.Round)) }
        }
        Column(Modifier.align(Alignment.Center).padding(bottom = 46.dp).fillMaxWidth(0.72f), horizontalAlignment = Alignment.CenterHorizontally) {
            WText(if (s.planTotal > 0) "Heute im Plan · ${s.planDone} von ${s.planTotal}" else "Training", 12, FontWeight.SemiBold, p.muted)
            WText(s.planToday ?: "Ruhetag", 22, FontWeight.Bold)
            s.planNext?.let { WText(it, 12, color = p.muted) }
        }
        CapButton("Training starten", p.accent, p.onAccent, Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp).fillMaxWidth(0.6f)) { go("sports") }
    }
}

@Composable
fun WeightFace(s: WatchState) {
    val p = LocalW.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var t by remember(s.weight) { mutableIntStateOf(((s.weight ?: 80.0) * 10).roundToInt()) }
    var saved by remember { mutableStateOf(false) }
    val goal = s.weightGoal
    val frac = if (goal != null && s.weight != null && s.weight != goal) (1 - (t / 10.0 - goal) / (s.weight - goal + 3)).toFloat().coerceIn(0.02f, 1f) else 0.5f
    val a by animateFloatAsState(frac, spring(0.6f, 200f), label = "w")
    Box(Modifier.fillMaxSize().clip(CircleShape)) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = 9.dp.toPx(); val tl = Offset(sw / 2 + 2, sw / 2 + 2); val sz = Size(size.width - sw - 4, size.height - sw - 4)
            drawArc(p.line, 135f, 270f, false, tl, sz, style = Stroke(sw, cap = StrokeCap.Round))
            drawArc(p.accent, 135f, 270f * a, false, tl, sz, style = Stroke(sw, cap = StrokeCap.Round))
        }
        Column(Modifier.align(Alignment.Center).padding(bottom = 46.dp).fillMaxWidth(0.8f), horizontalAlignment = Alignment.CenterHorizontally) {
            WText("Gewicht" + (goal?.let { " · Ziel ${"%.1f".format(it).replace('.', ',')}" } ?: ""), 12, FontWeight.SemiBold, p.muted)
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundW("−") { t--; saved = false; vibrate(ctx, 15) }
                WText("%.1f".format(t / 10.0).replace('.', ','), 30, FontWeight.Bold, modifier = Modifier.width(80.dp), maxLines = 1)
                RoundW("+") { t++; saved = false; vibrate(ctx, 15) }
            }
            WText(if (saved) "Ans Handy gesendet" else "kg", 12, color = if (saved) p.accentText else p.muted)
        }
        CapButton(if (saved) "Gespeichert" else "Speichern", if (saved) p.card else p.accent, if (saved) p.text else p.onAccent, Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp).fillMaxWidth(0.6f)) {
            scope.launch { Link.send(ctx, "/weight", J.encodeToString(Measure.serializer(), Measure(LocalDate.now().toString(), java.time.LocalTime.now().withNano(0).toString(), weight = t / 10.0))); saved = true; vibrate(ctx, 120) }
        }
    }
}

@Composable
fun RoundW(label: String, onClick: () -> Unit) {
    val p = LocalW.current
    Box(Modifier.size(38.dp).clip(CircleShape).background(p.card).clickable(onClick = onClick), contentAlignment = Alignment.Center) { WText(label, 22, FontWeight.SemiBold) }
}

@Composable
fun Question(s: WatchState) {
    val p = LocalW.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var picked by remember { mutableStateOf<String?>(null) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) { val sw = 6.dp.toPx(); drawArc(p.warn, -90f, 360f, false, Offset(sw / 2 + 2, sw / 2 + 2), Size(size.width - sw - 4, size.height - sw - 4), style = Stroke(sw)) }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth(0.7f)) {
            WText(s.questionText ?: "Ungewöhnlicher Tag", 12, FontWeight.SemiBold, p.warn)
            WText(if (picked != null) "Danke!" else "Was war los?", 20, FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            listOf(listOf("Party", "Krank"), listOf("Stress", "Anderes")).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { t ->
                        val on = picked == t
                        Box(Modifier.weight(1f).height(38.dp).clip(RoundedCornerShape(19.dp)).background(if (on) p.accent else p.card).clickable {
                            picked = t; vibrate(ctx)
                            s.question?.let { q -> scope.launch { Link.send(ctx, "/tag", J.encodeToString(DayTag.serializer(), DayTag(q, listOf(t)))) } }
                        }, contentAlignment = Alignment.Center) { WText(t, 13, FontWeight.SemiBold, if (on) p.onAccent else p.text) }
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}

@Composable
fun SportList(s: WatchState, pick: (String) -> Unit) {
    val p = LocalW.current
    val ls = rememberScalingLazyListState(initialCenterItemIndex = 2)
    val perms = buildList {
        add(Manifest.permission.ACTIVITY_RECOGNITION); add(Manifest.permission.ACCESS_FINE_LOCATION)
        if (Build.VERSION.SDK_INT >= 36) add("android.permission.health.READ_HEART_RATE") else add(Manifest.permission.BODY_SENSORS)
    }
    var chosen by remember { mutableStateOf<String?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { chosen?.let(pick) }
    ScalingLazyColumn(Modifier.fillMaxSize().crown(ls), state = ls, horizontalAlignment = Alignment.CenterHorizontally) {
        item { WText("Training starten", 13, FontWeight.SemiBold, p.muted) }
        s.runToday?.let { rs -> item {
            Box(Modifier.fillMaxWidth(0.9f).clip(RoundedCornerShape(26.dp)).background(p.accent).clickable { chosen = "coach:Laufen"; launcher.launch(perms.toTypedArray()) }.padding(horizontal = 14.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) { WText("Lauf-Coach", 11, FontWeight.SemiBold, p.onAccent); WText(rs.title, 15, FontWeight.Bold, p.onAccent) }
            }
        } }
        val favs = s.favorites.filter { wsport(it) != null }.ifEmpty { listOf("Laufen", "Gehen", "Radfahren", "Krafttraining") }
        val rows: List<Pair<Boolean, String>> = listOf(true to "Favoriten") + favs.map { false to it } +
            WSPORTS.map { it.group }.distinct().flatMap { g -> listOf(true to g) + WSPORTS.filter { it.group == g }.map { false to it.name } }
        items(rows) { (header, sp) ->
            if (header) WText(sp, 12, FontWeight.SemiBold, p.accentText, Modifier.padding(top = 10.dp))
            else Box(Modifier.fillMaxWidth(0.86f).height(52.dp).clip(RoundedCornerShape(26.dp)).background(p.card).clickable { chosen = sp; launcher.launch(perms.toTypedArray()) }, contentAlignment = Alignment.Center) {
                WText(sp, 16, FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

@Composable
fun RunScreen(s: WatchState, sport: String, session: RunSession? = null, done: () -> Unit) {
    val p = LocalW.current
    val ctx = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val tr = remember { Tracker(ctx) }
    var finished by remember { mutableStateOf(false) }
    var sets by remember { mutableIntStateOf(0) }
    var reps by remember { mutableIntStateOf(10) }
    var restLeft by remember { mutableIntStateOf(0) }
    val voice = remember { if (s.voice) Voice(ctx) else null }
    val guide = remember { session?.let { Guide(it) } }
    var stepIdx by remember { mutableIntStateOf(0) }
    var feedback by remember { mutableStateOf<String?>(null) }
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false; voice?.stop() } }
    // Sprach-Coach und geführte Einheit
    LaunchedEffect(Unit) {
        delay(3000)
        guide?.let { voice?.say("${it.s.title}. " + it.announce()) }
        var lastKm = 0; var lastMin = 0; var bestSaid = false; var halfSaid = false
        val best = s.bestDist[sport] ?: 0.0
        val hist = ArrayDeque<Pair<Long, Double>>()
        var lastFb = 0L
        while (true) {
            delay(1000)
            if (tr.paused || !tr.running) continue
            val km = tr.dist / 1000
            hist.addLast(tr.activeMs to tr.dist); while (hist.size > 40) hist.removeFirst()
            val cur = if (hist.size >= 20) { val (t0, d0) = hist.first(); val dd = tr.dist - d0; if (dd > 20) (tr.activeMs - t0) / 60000.0 / (dd / 1000) else null } else null
            if (guide != null) {
                if (guide.done(tr.dist, tr.activeMs)) {
                    guide.next(tr.dist, tr.activeMs); stepIdx = guide.idx; vibrate(ctx, 500)
                    voice?.say(guide.announce())
                    if (!halfSaid && guide.idx >= guide.s.steps.size / 2 && guide.s.steps.size > 3) { halfSaid = true; voice?.say("Halbzeit. Weiter so.") }
                }
                val st = guide.step
                if (st?.paceMin != null && st.paceMax != null && cur != null && tr.activeMs - lastFb > 60_000) {
                    feedback = when { cur < st.paceMin - 0.08 -> "Langsamer"; cur > st.paceMax + 0.08 -> "Schneller"; else -> "Im Ziel" }
                    if (feedback != "Im Ziel") { lastFb = tr.activeMs; voice?.say("Etwas ${feedback!!.lowercase()}. Aktuell ${Voice.pace(cur)}."); vibrate(ctx, 120) }
                }
            }
            if (wsport(sport)?.gps == true && km.toInt() > lastKm) {
                lastKm = km.toInt()
                val pace = if (km > 0.05) tr.activeMs / 60000.0 / km else null
                voice?.say("Kilometer $lastKm. Zeit ${Voice.time(tr.activeMs / 1000)}." + (pace?.let { " Schnitt ${Voice.pace(it)}." } ?: "") + if (tr.hr > 0) " Puls ${tr.hr.roundToInt()}, Zone ${tr.zone(tr.hr) + 1}." else "")
            } else if (wsport(sport)?.gps != true && (tr.activeMs / 300_000).toInt() > lastMin) {
                lastMin = (tr.activeMs / 300_000).toInt(); voice?.say("${lastMin * 5} Minuten." + if (tr.hr > 0) " Puls ${tr.hr.roundToInt()}." else "")
            }
            if (!bestSaid && best > 1 && km > best) { bestSaid = true; vibrate(ctx, 600); voice?.say("Neue Bestmarke! So weit warst du beim $sport noch nie.") }
        }
    }
    LaunchedEffect(Unit) {
        val age = if (s.birthYear > 1900) LocalDate.now().year - s.birthYear else 35
        // gleiche Formel wie auf dem Handy (Tanaka), und der Ruhepuls als Bezug für die Zonen
        tr.maxHrUser = 208 - 0.7 * age
        s.restingHr?.takeIf { it in 35.0..100.0 }?.let { tr.restHr = it }
        WorkoutService.start(ctx)
        tr.start(sport, s.autoPause)
        while (true) { tr.tick(); if (restLeft > 0) { restLeft--; if (restLeft == 0) vibrate(ctx, 400) }; delay(1000) }
    }
    BackHandler { }
    fun finish() {
        scope.launch {
            tr.end(); WorkoutService.stop(ctx); finished = true; vibrate(ctx, 300)
            val w = Workout("w-" + UUID.randomUUID(), sport, if (tr.startedAt > 0) tr.startedAt else System.currentTimeMillis(), tr.activeMs / 60000.0,
                (tr.dist / 1000).takeIf { it > 0.01 }, tr.kcal.takeIf { it > 0 }, tr.avgHr, tr.maxHr.takeIf { it > 0 }, "Uhr-App", zoneMin = tr.zoneMs.map { it / 60000.0 }, sets = sets.takeIf { it > 0 })
            Link.send(ctx, "/workout", J.encodeToString(Workout.serializer(), w))
        }
    }
    val zone = if (tr.hr > 0) tr.zone(tr.hr) else -1
    val zoneCols = listOf(p.line, p.blue2, p.blue, p.accent, p.warn)
    Box(Modifier.fillMaxSize().clip(CircleShape)) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = 8.dp.toPx(); val tl = Offset(sw / 2 + 2, sw / 2 + 2); val sz = Size(size.width - sw - 4, size.height - sw - 4)
            (0..4).forEach { i -> drawArc(if (i == zone) zoneCols[i] else p.line, 200f + i * 28f, 25f, false, tl, sz, style = Stroke(sw, cap = StrokeCap.Butt)) }
        }
        Column(Modifier.align(Alignment.Center).padding(bottom = 46.dp).fillMaxWidth(0.74f), horizontalAlignment = Alignment.CenterHorizontally) {
            WText(tr.error ?: (sport + if (zone >= 0) " · Zone ${zone + 1}" else ""), 12, FontWeight.SemiBold, if (tr.error != null) p.warn else p.accentText)
            guide?.let { g -> key(stepIdx) {
                val st = g.step
                if (st != null) {
                    val (m, t) = g.remaining(tr.dist, tr.activeMs)
                    WText(st.label + " · " + (m?.let { "${it.coerceAtLeast(0.0).roundToInt()} m" } ?: t?.let { "%d:%02d".format(it.coerceAtLeast(0) / 60, it.coerceAtLeast(0) % 60) } ?: ""), 12, FontWeight.SemiBold)
                    if (st.paceMin != null && st.paceMax != null) WText("Ziel ${fmtPace(st.paceMin)}–${fmtPace(st.paceMax)}" + (feedback?.let { " · $it" } ?: ""), 11, color = if (feedback == "Im Ziel" || feedback == null) p.muted else p.warn)
                } else WText("Einheit geschafft", 12, FontWeight.SemiBold, p.accentText)
            } }
            val sec = tr.activeMs / 1000
            WText(if (sec >= 3600) "%d:%02d:%02d".format(sec / 3600, sec % 3600 / 60, sec % 60) else "%d:%02d".format(sec / 60, sec % 60), if (guide != null) 32 else 40, FontWeight.Bold, maxLines = 1)
            val def = wsport(sport)
            val counter = def?.counter
            val showDist = def?.gps == true || def?.kind == "run"
            if (def?.kind == "gym") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RoundW("−") { reps = (reps - 1).coerceAtLeast(0) }
                    Column(Modifier.width(70.dp), horizontalAlignment = Alignment.CenterHorizontally) { WText("$reps", 24, FontWeight.Bold); WText("Wdh. · Satz ${sets + 1}", 10, color = p.muted) }
                    RoundW("+") { reps++ }
                }
                WText(if (restLeft > 0) "Pause ${restLeft / 60}:${"%02d".format(restLeft % 60)}" else "${tr.hr.roundToInt().takeIf { it > 0 } ?: "–"} bpm", 13, FontWeight.SemiBold, if (restLeft > 0) p.blue else p.warn)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) { WText(if (tr.hr > 0) "${tr.hr.roundToInt()}" else "–", 18, FontWeight.SemiBold, p.warn); WText("bpm", 10, color = p.muted) }
                    // Zähler für Sätze, Runden, Abfahrten, Routen oder Löcher
                    if (counter != null) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        WText("$sets", 18, FontWeight.SemiBold, p.accentText)
                        WText(when (counter) { "Satz" -> "Sätze"; "Runde" -> "Runden"; "Abfahrt" -> "Abfahrten"; "Route" -> "Routen"; else -> "Löcher" }, 10, color = p.muted)
                    }
                    if (showDist) Column(horizontalAlignment = Alignment.CenterHorizontally) { WText("%.2f".format(tr.dist / 1000).replace('.', ','), 18, FontWeight.SemiBold); WText("km", 10, color = p.muted) }
                    if (counter == null || !showDist) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        val km = tr.dist / 1000; val pace = if (showDist && km > 0.05) tr.activeMs / 60000.0 / km else null
                        // Rad, Ski und Wasser in km/h, Laufen und Gehen als Tempo, alles andere in Kalorien
                        WText(pace?.let { if (def?.speed == true) "%.1f".format(60 / it).replace('.', ',') else "%d:%02d".format(it.toInt(), ((it % 1) * 60).toInt()) } ?: "${tr.kcal.roundToInt()}", 18, FontWeight.SemiBold)
                        WText(if (pace != null) (if (def?.speed == true) "km/h" else "min/km") else "kcal", 10, color = p.muted)
                    }
                }
                if (restLeft > 0) WText("Pause ${restLeft / 60}:${"%02d".format(restLeft % 60)}", 12, FontWeight.SemiBold, p.blue)
            }
        }
        if (finished) {
            Celebration("Fertig!", "Training gespeichert")
            LaunchedEffect(Unit) { delay(2500); done() }
        } else Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp).fillMaxWidth(0.66f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val bdef = wsport(sport)
            if (bdef?.kind == "gym") {
                CapButton("Satz +", p.accent, p.onAccent, Modifier.weight(1f)) { sets++; restLeft = 90; vibrate(ctx) }
                CapButton("Ende", p.warn, Color.Black, Modifier.weight(0.6f)) { finish() }
            } else if (bdef?.counter != null) {
                CapButton("${bdef.counter} +", p.accent, p.onAccent, Modifier.weight(1f)) { sets++; if (bdef.kind == "fight") restLeft = 60; vibrate(ctx) }
                CapButton("Ende", p.warn, Color.Black, Modifier.weight(0.6f)) { finish() }
            } else {
                CapButton(if (tr.paused) "Weiter" else "Pause", p.card, p.text, Modifier.weight(1f)) { scope.launch { if (tr.paused) tr.resume() else tr.pause() } }
                CapButton("Stopp", p.warn, Color.Black, Modifier.weight(1f)) { finish() }
            }
        }
    }
}

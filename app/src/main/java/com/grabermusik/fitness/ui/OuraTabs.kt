package com.grabermusik.fitness.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.material.icons.filled.Search
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.grabermusik.fitness.*
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

// ================= Gezeichnete Symbole (Linien, wie in der Vorlage)
enum class Glyph { SUN, LEAF, TREE, RUN, FLAG, SPROUT, CROWN, FLAME, HEART, WAVES, MOON, PULSE, SPARK, SMILE }

@Composable fun GlyphIcon(g: Glyph, color: Color, size: Dp = 22.dp, filled: Boolean = false) = Canvas(Modifier.size(size)) {
    val w = this.size.width; val s = Stroke(w * 0.075f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    fun st(p: Path) = if (filled) drawPath(p, color) else drawPath(p, color, style = s)
    when (g) {
        Glyph.SMILE -> { drawCircle(color, w * 0.42f, center, style = s); drawCircle(color, w * 0.055f, Offset(w * 0.36f, w * 0.42f)); drawCircle(color, w * 0.055f, Offset(w * 0.64f, w * 0.42f))
            drawPath(Path().apply { moveTo(w * 0.31f, w * 0.6f); quadraticBezierTo(w * 0.5f, w * 0.8f, w * 0.69f, w * 0.6f) }, color, style = s) }
        Glyph.SUN -> { drawCircle(color, w * 0.18f, center, style = s); (0 until 8).forEach { i -> val a = i * Math.PI / 4; val c = center
            drawLine(color, Offset(c.x + (w * 0.3f * cos(a)).toFloat(), c.y + (w * 0.3f * sin(a)).toFloat()), Offset(c.x + (w * 0.44f * cos(a)).toFloat(), c.y + (w * 0.44f * sin(a)).toFloat()), w * 0.075f, StrokeCap.Round) } }
        Glyph.LEAF -> { val p = Path().apply { moveTo(w * 0.2f, w * 0.8f); cubicTo(w * 0.1f, w * 0.3f, w * 0.5f, w * 0.1f, w * 0.85f, w * 0.15f); cubicTo(w * 0.9f, w * 0.5f, w * 0.7f, w * 0.85f, w * 0.2f, w * 0.8f) }; st(p)
            drawLine(if (filled) Color.Black.copy(alpha = 0.6f) else color, Offset(w * 0.15f, w * 0.88f), Offset(w * 0.6f, w * 0.4f), w * 0.075f, StrokeCap.Round) }
        Glyph.TREE -> { val p = Path().apply { addOval(androidx.compose.ui.geometry.Rect(w * 0.18f, w * 0.08f, w * 0.82f, w * 0.62f)) }; st(p)
            drawLine(color, Offset(w * 0.5f, w * 0.45f), Offset(w * 0.5f, w * 0.92f), w * 0.075f, StrokeCap.Round); drawLine(color, Offset(w * 0.3f, w * 0.92f), Offset(w * 0.7f, w * 0.92f), w * 0.075f, StrokeCap.Round) }
        Glyph.RUN -> { drawCircle(color, w * 0.09f, Offset(w * 0.62f, w * 0.15f)); val p = Path().apply { moveTo(w * 0.25f, w * 0.45f); lineTo(w * 0.45f, w * 0.32f); lineTo(w * 0.6f, w * 0.45f); lineTo(w * 0.78f, w * 0.48f)
            moveTo(w * 0.45f, w * 0.32f); lineTo(w * 0.42f, w * 0.6f); lineTo(w * 0.62f, w * 0.72f); lineTo(w * 0.6f, w * 0.92f); moveTo(w * 0.42f, w * 0.6f); lineTo(w * 0.25f, w * 0.88f) }; drawPath(p, color, style = s) }
        Glyph.FLAG -> { drawLine(color, Offset(w * 0.25f, w * 0.1f), Offset(w * 0.25f, w * 0.92f), w * 0.075f, StrokeCap.Round); val p = Path().apply { moveTo(w * 0.25f, w * 0.12f); lineTo(w * 0.8f, w * 0.12f); lineTo(w * 0.66f, w * 0.32f); lineTo(w * 0.8f, w * 0.52f); lineTo(w * 0.25f, w * 0.52f) }; st(p) }
        Glyph.SPROUT -> { val p = Path().apply { moveTo(w * 0.5f, w * 0.9f); lineTo(w * 0.5f, w * 0.45f); moveTo(w * 0.5f, w * 0.5f); cubicTo(w * 0.2f, w * 0.5f, w * 0.15f, w * 0.25f, w * 0.2f, w * 0.15f); cubicTo(w * 0.45f, w * 0.15f, w * 0.52f, w * 0.35f, w * 0.5f, w * 0.5f)
            moveTo(w * 0.5f, w * 0.45f); cubicTo(w * 0.55f, w * 0.2f, w * 0.8f, w * 0.15f, w * 0.85f, w * 0.2f); cubicTo(w * 0.85f, w * 0.4f, w * 0.65f, w * 0.48f, w * 0.5f, w * 0.45f) }; drawPath(p, color, style = s) }
        Glyph.CROWN -> { val p = Path().apply { moveTo(w * 0.15f, w * 0.72f); lineTo(w * 0.12f, w * 0.3f); lineTo(w * 0.35f, w * 0.5f); lineTo(w * 0.5f, w * 0.25f); lineTo(w * 0.65f, w * 0.5f); lineTo(w * 0.88f, w * 0.3f); lineTo(w * 0.85f, w * 0.72f); close() }; drawPath(p, color) }
        Glyph.FLAME -> { val p = Path().apply { moveTo(w * 0.5f, w * 0.08f); cubicTo(w * 0.55f, w * 0.35f, w * 0.85f, w * 0.45f, w * 0.78f, w * 0.7f); cubicTo(w * 0.72f, w * 0.95f, w * 0.28f, w * 0.95f, w * 0.22f, w * 0.7f); cubicTo(w * 0.18f, w * 0.5f, w * 0.35f, w * 0.42f, w * 0.38f, w * 0.3f)
            moveTo(w * 0.5f, w * 0.55f); cubicTo(w * 0.62f, w * 0.65f, w * 0.6f, w * 0.82f, w * 0.5f, w * 0.85f); cubicTo(w * 0.4f, w * 0.82f, w * 0.4f, w * 0.7f, w * 0.5f, w * 0.55f) }; drawPath(p, color, style = s) }
        Glyph.HEART -> { val p = Path().apply { moveTo(w * 0.5f, w * 0.85f); cubicTo(w * 0.05f, w * 0.55f, w * 0.1f, w * 0.12f, w * 0.5f, w * 0.3f); cubicTo(w * 0.9f, w * 0.12f, w * 0.95f, w * 0.55f, w * 0.5f, w * 0.85f) }; st(p) }
        Glyph.WAVES -> { listOf(0.35f, 0.6f).forEach { y -> val p = Path().apply { moveTo(w * 0.1f, w * (y + 0.12f)); lineTo(w * 0.3f, w * y); lineTo(w * 0.5f, w * (y + 0.12f)); lineTo(w * 0.7f, w * y); lineTo(w * 0.9f, w * (y + 0.12f)) }; drawPath(p, color, style = s) } }
        Glyph.MOON -> { val p = Path().apply { moveTo(w * 0.62f, w * 0.1f); cubicTo(w * 0.15f, w * 0.12f, w * 0.12f, w * 0.88f, w * 0.62f, w * 0.9f); cubicTo(w * 0.78f, w * 0.88f, w * 0.88f, w * 0.78f, w * 0.9f, w * 0.68f); cubicTo(w * 0.45f, w * 0.8f, w * 0.3f, w * 0.3f, w * 0.62f, w * 0.1f) }; st(p) }
        Glyph.PULSE -> { val p = Path().apply { moveTo(w * 0.05f, w * 0.55f); lineTo(w * 0.3f, w * 0.55f); lineTo(w * 0.4f, w * 0.25f); lineTo(w * 0.55f, w * 0.8f); lineTo(w * 0.65f, w * 0.5f); lineTo(w * 0.95f, w * 0.5f) }; drawPath(p, color, style = s) }
        Glyph.SPARK -> { val c = center; val r = w * 0.45f; val q = w * 0.08f; val p = Path().apply { moveTo(c.x, c.y - r); lineTo(c.x + q, c.y - q); lineTo(c.x + r, c.y); lineTo(c.x + q, c.y + q); lineTo(c.x, c.y + r); lineTo(c.x - q, c.y + q); lineTo(c.x - r, c.y); lineTo(c.x - q, c.y - q); close() }; drawPath(p, color) }
    }
}

// ================= Schwebende Leiste unten
val OURA_TABS = listOf(Triple("heute", "Heute", Glyph.SUN), Triple("vital", "Vitalwerte", Glyph.LEAF), Triple("gesund", "Gesundheit", Glyph.TREE), Triple("fitness", "Fitness", Glyph.RUN), Triple("ziele", "Ziele", Glyph.FLAG))

@Composable fun FloatingTabs(tab: String, onTab: (String) -> Unit, onCoach: () -> Unit, modifier: Modifier = Modifier) {
    val p = LocalPal.current
    Row(modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).clip(RoundedCornerShape(34.dp)).background(Color(0xF22A2A2C)).border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(34.dp)).padding(horizontal = 6.dp, vertical = 6.dp)) {
            OURA_TABS.forEach { (k, l, g) ->
                val on = k == tab
                Column(Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).clickable { onTab(k) }.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    GlyphIcon(g, if (on) Color.White else p.muted, 22.dp, filled = on && g != Glyph.SUN && g != Glyph.RUN)
                    Spacer(Modifier.height(3.dp)); T(l, 10, if (on) FontWeight.SemiBold else FontWeight.Normal, if (on) Color.White else p.muted, maxLines = 1)
                }
            }
        }
        Spacer(Modifier.width(10.dp))
        Box(Modifier.size(60.dp).clip(CircleShape).background(Color(0xF22A2A2C)).border(1.dp, Color.White.copy(alpha = 0.08f), CircleShape).clickable(onClick = onCoach), contentAlignment = Alignment.Center) {
            // nur ein Symbol, mittig: der Coach-Stern
            GlyphIcon(Glyph.SPARK, Color.White, 24.dp)
        }
    }
}

// ================= Heute
@Composable private fun ScoreBubble(g: Glyph, value: String, label: String, size: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    // Größe passt sich an, damit alle Kreise nebeneinander auf den Bildschirm passen
    val big = (size.value * 0.30f).toInt().coerceIn(15, 24); val small = (size.value * 0.19f).toInt().coerceIn(10, 15)
    Column(Modifier.width(size + 4.dp).clickable(onClick = onClick)
        .androidx_semantics("$label $value"), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(size).clip(CircleShape).background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.16f), Color.Black.copy(alpha = 0.25f))))
            .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) { GlyphIcon(g, Color.White, (size.value * 0.18f).dp); Spacer(Modifier.height(3.dp)); T(value, if (value.length > 4) small else big, color = Color.White, maxLines = 1) }
        }
        Spacer(Modifier.height(6.dp)); T(label, (size.value * 0.16f).toInt().coerceIn(10, 13), color = Color.White, maxLines = 1)
    }
}

/** Großer dünner Bogen mit Punkten wie im Heute-Bildschirm */
@Composable fun ThinGauge(frac: Float, max: String, modifier: Modifier = Modifier) {
    var shown by remember { mutableStateOf(false) }; LaunchedEffect(Unit) { shown = true }
    val a by animateFloatAsState(if (shown && !frac.isNaN()) frac.coerceIn(0f, 1f) else 0f, tween(1400, easing = FastOutSlowInEasing), label = "g")
    Box(modifier.fillMaxWidth().height(172.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            // Flacher Bogen, der auf jeder Breite ganz zu sehen ist: Enden mit Abstand zum Rand, Höhe fest
            val h = size.width / 2 - 26.dp.toPx(); val rise = 92.dp.toPx(); val r = (h * h + rise * rise) / (2 * rise)
            val c = Offset(size.width / 2, r + 26.dp.toPx())
            val half = Math.toDegrees(kotlin.math.asin((h / r).toDouble().coerceIn(0.0, 1.0))).toFloat(); val a0 = 270f - half; val sweep = 2 * half
            drawArc(Color.White.copy(alpha = 0.75f), a0, sweep, false, Offset(c.x - r, c.y - r), Size(r * 2, r * 2), style = Stroke(1.5.dp.toPx()))
            listOf(0.2f, 0.4f, 0.6f, 0.8f).forEach { f -> val ang = Math.toRadians((a0 + sweep * f).toDouble()); drawCircle(Color.White.copy(alpha = 0.85f), 3.dp.toPx(), Offset(c.x + ((r + 18.dp.toPx()) * cos(ang)).toFloat(), c.y + ((r + 18.dp.toPx()) * sin(ang)).toFloat())) }
            val start = Math.toRadians(a0.toDouble()); val end = Math.toRadians((a0 + sweep * maxOf(a, 0.035f)).toDouble())
            val p0 = Offset(c.x + (r * cos(start)).toFloat(), c.y + (r * sin(start)).toFloat())
            drawArc(Brush.linearGradient(listOf(Color.White.copy(alpha = 0.3f), Color.White)), a0, sweep * maxOf(a, 0.035f), false, Offset(c.x - r, c.y - r), Size(r * 2, r * 2), style = Stroke(6.dp.toPx(), cap = StrokeCap.Round))
            drawCircle(Color.White, 4.dp.toPx(), Offset(c.x + (r * cos(end)).toFloat(), c.y + (r * sin(end)).toFloat()))
            drawCircle(Color.White.copy(alpha = 0.6f), 2.dp.toPx(), p0)
        }
        T("0", 13, color = Color.White, modifier = Modifier.align(Alignment.BottomStart).padding(start = 22.dp, bottom = 24.dp))
        T(max, 13, color = Color.White, modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 24.dp))
    }
}

@Composable
fun TodayTab(vm: MainVm, d: AppData, nav: Nav) {
    val p = LocalPal.current; val open = LocalOpen.current
    val t = d.day(today())
    val act = remember(d) { Daily.activityScore(d) }
    val hr = remember(d) { Daily.currentHr(d) }
    val target = remember(d) { Daily.kcalTarget(d) }
    val (head, why) = remember(d) { Daily.targetText(d) }
    Box(Modifier.fillMaxSize()) {
        Scene(t.form, Modifier.align(Alignment.TopCenter), height = 820.dp)
        // Nach unten ziehen gleicht ab
        var pulled by remember { mutableStateOf(false) }; LaunchedEffect(vm.syncing) { if (!vm.syncing) pulled = false }
        @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
        androidx.compose.material3.pulltorefresh.PullToRefreshBox(pulled, { vm.sync(); pulled = vm.syncing; if (!vm.syncing) pulled = false }, Modifier.fillMaxSize()) {
        TwoPane({
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                T("☰", 26, color = Color.White, modifier = Modifier.clip(CircleShape).clickable { nav.go("einstellungen") }.padding(6.dp))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { T(dateText(d.day(today()).carry), 14, color = Color.White.copy(alpha = 0.85f)); SyncLine(vm, d) }
                WatchBattery(d)
                Box(Modifier.size(40.dp).clip(CircleShape).clickable { nav.go("suche") }, contentAlignment = Alignment.Center) { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.Search, "Suchen", tint = Color.White, modifier = Modifier.size(22.dp)) }
                T("+", 28, FontWeight.Light, Color.White, modifier = Modifier.clip(CircleShape).clickable { nav.go("neu") }.padding(horizontal = 10.dp))
            }
            // Wertekreise: alle sechs passen nebeneinander
            BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)) {
                val sz = (maxWidth / 6 - 6.dp).coerceIn(44.dp, 96.dp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    ScoreBubble(Glyph.SPROUT, t.form?.toString() ?: "–", "Tagesform", sz) { open("Tagesform") }
                    ScoreBubble(Glyph.CROWN, t.sleepScore?.toString() ?: "–", "Schlaf", sz) { open("Schlafwert") }
                    ScoreBubble(Glyph.FLAME, act?.first?.toString() ?: "–", "Aktivität", sz) { nav.go("aktivitaet") }
                    ScoreBubble(Glyph.HEART, hr?.first?.toString() ?: "–", "Puls", sz) { nav.go("herz") }
                    ScoreBubble(Glyph.WAVES, t.stressNet?.roundToInt().let { m -> if (m == null) "–" else if (m >= 60) "${m / 60}h${"%02d".format(m % 60)}" else "${m}m" }, "Stress", sz) { nav.go("stress") }
                    ScoreBubble(Glyph.PULSE, t.energy?.let { "$it" } ?: "–", "Energie", sz) { open("Energie") }
                }
            }
            // Hinweise des Coachs (auch als Meldung verschickt): annehmen oder wegklicken
            // Datenlücken klein und unaufdringlich
            Daily.gaps(d).forEach { g ->
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 10.dp).clip(RoundedCornerShape(14.dp)).background(Color.Black.copy(alpha = 0.28f))
                    .then(if (g.route != null) Modifier.clickable { nav.go(g.route) } else Modifier).padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    T("ⓘ", 13, color = Color.White.copy(alpha = 0.8f)); Spacer(Modifier.width(8.dp))
                    T(g.text, 13, color = Color.White.copy(alpha = 0.85f), modifier = Modifier.weight(1f))
                    // Kein Schlaf ist etwas anderes als fehlende Daten: hier sagst du es der App
                    g.action?.let { act -> Spacer(Modifier.width(8.dp))
                        Box(Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.16f)).clickable {
                            vm.update { a -> Scores.recomputeRecent(a.copy(noSleep = if (act == "durchgemacht") (a.noSleep - "!${today()}" + today()).distinct().takeLast(60) else a.noSleep - today() + "!${today()}"), 1) } }
                            .padding(horizontal = 10.dp, vertical = 6.dp)) { T(if (act == "durchgemacht") "Nicht geschlafen" else "Doch geschlafen", 12, FontWeight.Medium, Color.White) } }
                }
            }
            // Einrichtung unvollständig? Kurz darauf hinweisen
            val ctxS = androidx.compose.ui.platform.LocalContext.current
            val open = remember(d.settings, vm.granted) { checks(ctxS, vm, d, nav).count { !it.ok } }
            if (open > 0) Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 10.dp).clip(RoundedCornerShape(14.dp)).background(Color.Black.copy(alpha = 0.28f))
                .clickable { nav.go("check") }.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                T("⚙", 13, color = Color.White.copy(alpha = 0.8f)); Spacer(Modifier.width(8.dp))
                T("Einrichtung: $open ${if (open == 1) "Punkt" else "Punkte"} offen", 13, color = Color.White.copy(alpha = 0.85f), modifier = Modifier.weight(1f)); T("›", 14, color = Color.White)
            }
            // Ein Hauptthema: eine Rückfrage geht vor, dann ein offener Hinweis, sonst die Erklärung des Tages
            val asks = remember(d.days, d.asked, d.journal, d.workouts) { Situ.open(d) }
            asks.firstOrNull()?.let { q ->
                Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 18.dp).clip(RoundedCornerShape(22.dp)).background(Color.Black.copy(alpha = 0.38f))
                    .border(1.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(22.dp)).padding(16.dp)) {
                    Row(verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f)) {
                            T(if (asks.size > 1) "Rückfrage · noch ${asks.size - 1} weitere" else "Rückfrage", 12, FontWeight.SemiBold, Color.White.copy(alpha = 0.7f))
                            Spacer(Modifier.height(4.dp)); T(q.title, 16, FontWeight.SemiBold, Color.White)
                            Spacer(Modifier.height(4.dp)); T(q.text, 14, color = Color.White.copy(alpha = 0.85f), lh = 1.35f)
                        }
                        Box(Modifier.size(30.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)).clickable { vm.update { a -> Situ.answer(a, q.id, "skip") } }, contentAlignment = Alignment.Center) { T("✕", 12, color = Color.White) }
                    }
                    Spacer(Modifier.height(10.dp))
                    q.options.chunked(2).forEach { row -> Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { (label, ans) -> Box(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.16f))
                            .clickable { vm.update { a -> Situ.answer(a, q.id, ans) }
                                // gemeldete Fahrt: Schritte sofort neu abgleichen, damit die Stunden herausfallen
                                if (ans == "fahrt") vm.sync() }.padding(horizontal = 10.dp, vertical = 10.dp), contentAlignment = Alignment.Center) { T(label, 14, FontWeight.Medium, Color.White) } }
                        if (row.size == 1) Spacer(Modifier.weight(1f)) } }
                }
            }
            HomeHints(d, nav)
            if (asks.isEmpty() && openHints(d).isEmpty()) BrainCard(vm, d, nav)
            DetectedCards(vm, d)
            if ("stimmung" !in d.settings.hiddenCards) MoodGlass(vm, d, nav)
            if ("zuletzt" !in d.settings.hiddenCards) RecentGlass(d, nav)
            QuickTags(vm, d)
            // Aktiver Kalorienverbrauch
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(30.dp))
                ThinGauge(((t.activeKcal ?: 0.0) / target).toFloat(), target.roundToInt().toString())
                Box(Modifier.offset(y = (-48).dp).size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) { GlyphIcon(Glyph.FLAME, Color.White, 20.dp) }
                Column(Modifier.offset(y = (-36).dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    T("AKTIVER KALORIENVERBRAUCH", 13, FontWeight.SemiBold, Color.White, modifier = Modifier.padding(bottom = 4.dp))
                    T((t.activeKcal ?: 0.0).roundToInt().toString(), 64, FontWeight.Light, Color.White, lh = 1.05f)
                    androidx.compose.material3.Text(head, color = Color.White, fontSize = androidx.compose.ui.unit.TextUnit(40f, androidx.compose.ui.unit.TextUnitType.Sp), fontFamily = SerifFont, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(6.dp))
                    T(why, 15, color = Color.White, align = TextAlign.Center, lh = 1.4f, modifier = Modifier.padding(horizontal = 8.dp))
                    Spacer(Modifier.height(16.dp))
                    Box(Modifier.clip(RoundedCornerShape(26.dp)).background(Color.Black.copy(alpha = 0.35f)).clickable { nav.go("aktivitaet") }.padding(horizontal = 26.dp, vertical = 14.dp)) { T("Mehr erfahren", 16, FontWeight.SemiBold, Color.White) }
                }
            }
        }, {
            // Karten der Startseite (frei sortierbar)
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)).background(p.bg).padding(horizontal = 18.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Health Radar nur, wenn etwas auffällig ist
                if (remember(d) { Scores.monitor(d, today()).level } > 0) HealthRadarCard(d, nav)
                healthSections(d.settings).forEach { sec ->
                    val cards = orderedCards(sec, d.settings).filter { it.id !in d.settings.hiddenCards && it.id != "form" && it.id != "zuletzt" && it.id != "stimmung" }
                    if (cards.isEmpty()) return@forEach
                    if (sec.name != "Heute") T(sec.name, 13, FontWeight.SemiBold, p.muted, Modifier.padding(top = 8.dp))
                    if (sec.name == "Überblick") TileGrid(d, nav, d.settings.hiddenCards, 2) else cards.forEach { c -> c.content(vm, d, nav) }
                }
                OutlineButton("Startseite anpassen") { nav.go("anpassen") }
                Spacer(Modifier.height(90.dp))
            }
        })
        }
    }
}

/** Offene Hinweise des Coachs auf der Startseite. Ältere als 4 Stunden (Check-ins: vom Vortag) verschwinden von selbst. */
/** Offene Hinweise, neuester zuerst. Die Startseite zeigt immer nur ein Hauptthema. */
private fun openHints(d: AppData): List<HomeHint> {
    val now = System.currentTimeMillis()
    // Eine Warnung vor Überlastung verschwindet, sobald sie nicht mehr zutrifft
    val over = d.hints.any { it.title == "Du bist überlastet" } && Insights.status(d).name == "Überlastung"
    return d.hints.filter { h -> (h.title != "Du bist überlastet" || over) }.filter { h -> if (h.type != null) now - h.at < 4 * 3600_000L else java.time.Instant.ofEpochMilli(h.at).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString() == today() }
        .filterNot { h -> h.route.startsWith("napfrage") && (d.napOk[h.route.substringAfter(':', today())] != null || (d.day(h.route.substringAfter(':', today())).oNapMin ?: 0.0) >= 10) }  // schon beantwortet oder vom Ring gemessen
        // Schon aufgestanden? Dann ist der Hinweis erledigt; sonst nach 90 Minuten
        .filterNot { h -> h.type == "sitzen" && (now - h.at > 90 * 60_000L || (d.nudges.lastOrNull { it.type == "sitzen" }?.let { n -> (d.day(today()).steps ?: 0) - n.steps >= 200 } ?: false)) }
        .sortedByDescending { it.at }
}

@Composable private fun HomeHints(d: AppData, nav: Nav) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val all = openHints(d); val open = all.take(1)
    if (open.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (all.size > 1) T("Danach noch ${all.size - 1} ${if (all.size == 2) "Hinweis" else "Hinweise"}", 12, color = Color.White.copy(alpha = 0.7f))
        open.forEach { h ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color.Black.copy(alpha = 0.38f))
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.dp)).clickable { nav.go(h.route) }.padding(16.dp)) {
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        T(h.title, 16, FontWeight.SemiBold, Color.White)
                        Spacer(Modifier.height(4.dp)); T(h.text, 14, color = Color.White.copy(alpha = 0.85f), lh = 1.35f)
                    }
                    // Wegklicken
                    Box(Modifier.size(30.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f))
                        .clickable { CoachReplyReceiver.answer(ctx, h.id, h.type, if (h.type != null) "spaeter" else null) }, contentAlignment = Alignment.Center) { T("✕", 13, color = Color.White) }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (h.route.startsWith("napfrage")) {
                        Box(Modifier.clip(RoundedCornerShape(20.dp)).background(Color.White).clickable { CoachReplyReceiver.answer(ctx, h.id, h.type ?: ("nap:" + h.route.substringAfter(':')), "ja") }
                            .padding(horizontal = 18.dp, vertical = 9.dp)) { T("Stimmt", 14, FontWeight.SemiBold, Color(0xFF1A1A1A)) }
                        Box(Modifier.clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.14f)).clickable { nav.go(h.route) }
                            .padding(horizontal = 18.dp, vertical = 9.dp)) { T("Zeit anpassen", 14, FontWeight.Medium, Color.White) }
                    } else if (h.type != null && h.type != "geschafft") {
                        Box(Modifier.clip(RoundedCornerShape(20.dp)).background(Color.White).clickable { CoachReplyReceiver.answer(ctx, h.id, h.type, "ja"); if (h.type !in setOf("sitzen", "tempo", "abend", "bestwert", "erholung")) nav.go(h.route) }
                            .padding(horizontal = 18.dp, vertical = 9.dp)) { T(if (h.type == "erkenntnis") "Ansehen" else "Mach ich", 14, FontWeight.SemiBold, Color(0xFF1A1A1A)) }
                        Box(Modifier.clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.14f)).clickable { CoachReplyReceiver.answer(ctx, h.id, h.type, "seltener") }
                            .padding(horizontal = 18.dp, vertical = 9.dp)) { T("Seltener", 14, FontWeight.Medium, Color.White) }
                    } else {
                        Box(Modifier.clip(RoundedCornerShape(20.dp)).background(Color.White).clickable { CoachReplyReceiver.answer(ctx, h.id, null, null); nav.go(h.route) }
                            .padding(horizontal = 18.dp, vertical = 9.dp)) { T("Ansehen", 14, FontWeight.SemiBold, Color(0xFF1A1A1A)) }
                    }
                }
            }
        }
    }
}

/** Kleine Akkuanzeige der Uhr oben in der Ecke; grau, wenn der Wert älter als 2 Stunden ist */
@Composable private fun WatchBattery(d: AppData) {
    val lv = d.watchBattery ?: return
    val fresh = System.currentTimeMillis() - d.watchBatteryAt < 2 * 3600_000L
    val col = if (!fresh) Color.White.copy(alpha = 0.45f) else if (d.watchCharging) Color(0xFF6CCFAE) else if (lv <= 20) Color(0xFFE9967A) else Color.White.copy(alpha = 0.9f)
    Row(Modifier.clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.25f)).padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        // Uhr-Symbol: Kreis mit Armband
        Canvas(Modifier.size(12.dp)) {
            drawRoundRect(col, Offset(size.width * 0.3f, 0f), Size(size.width * 0.4f, size.height), CornerRadius(1.dp.toPx()))
            drawCircle(Color(0xFF1A1A1A), size.width * 0.36f, center); drawCircle(col, size.width * 0.36f, center, style = Stroke(1.5.dp.toPx()))
        }
        Spacer(Modifier.width(4.dp)); T((if (d.watchCharging) "⚡" else "") + "$lv %", 12, FontWeight.Medium, col)
    }
}

/** Health Radar: Symptommelder mit Planeten-Grafik */
@Composable fun HealthRadarCard(d: AppData, nav: Nav) {
    val p = LocalPal.current
    val m = remember(d) { Scores.monitor(d, today()) }
    val (title, text) = when (m.level) { 2 -> "Starke Anzeichen" to "Deine Werte zeigen deutliche Anzeichen dafür, dass etwas deinen Körper belastet."; 1 -> "Leichte Anzeichen" to "Einige Werte weichen von deiner Basis ab. Gönn dir etwas mehr Ruhe."; else -> "Keine Anzeichen" to "Deine Werte liegen in deinem üblichen Bereich." }
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(p.card).clickable { nav.go("monitor") }) {
        Planet(Modifier.matchParentSize(), m.level)
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(p.line), contentAlignment = Alignment.Center) { GlyphIcon(Glyph.PULSE, p.text, 20.dp) }
                Spacer(Modifier.width(14.dp)); T("Health Radar", 17)
            }
            Spacer(Modifier.height(36.dp))
            Headline(title, 30); Spacer(Modifier.height(4.dp)); T(text, 15, color = p.muted, lh = 1.4f)
        }
    }
}

@Composable fun Planet(modifier: Modifier, level: Int) = Canvas(modifier) {
    val c = if (level >= 1) Color(0xFFD9A08F) else Color(0xFF8FB8D9)
    val r = size.width * 0.75f; val ctr = Offset(size.width * 0.78f, size.height * 1.05f)
    drawCircle(Brush.radialGradient(listOf(c.copy(alpha = 0.9f), c.copy(alpha = 0.25f), Color.Transparent), Offset(ctr.x - r * 0.3f, ctr.y - r * 0.6f), r * 1.2f), r, ctr)
    drawCircle(c.copy(alpha = 0.35f), r * 1.06f, ctr, style = Stroke(1.5.dp.toPx()))
    drawRect(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent), endX = size.width * 0.7f))
}

// ================= Vitalwerte
@Composable fun VTile(title: String, status: String?, statusColor: Color, value: String, unit: String = "", tint: Color = Color(0xFF6FB3E8), modifier: Modifier, onClick: () -> Unit, crown: Boolean = false, graphic: (@Composable BoxScope.() -> Unit)? = null) {
    val p = LocalPal.current
    Box(modifier.height(236.dp).clip(RoundedCornerShape(30.dp)).background(p.card).background(Brush.radialGradient(listOf(tint.copy(alpha = 0.10f), Color.Transparent), radius = 420f)).clickable(onClick = onClick)) {
        graphic?.invoke(this)
        Column(Modifier.fillMaxSize().padding(start = 20.dp, end = 16.dp, top = 22.dp, bottom = 20.dp)) {
            T(title, 15, color = p.text.copy(alpha = 0.75f), maxLines = 2)
            if (status != null) T(status, 15, color = statusColor, maxLines = 2, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.Bottom) {
                T(value, if (value.length > 9) 26 else 40, FontWeight.Light, maxLines = 2, lh = 1.05f)
                if (unit.isNotEmpty()) T(" $unit", 14, modifier = Modifier.padding(bottom = 6.dp))
                if (crown) Box(Modifier.padding(start = 6.dp, bottom = 26.dp)) { GlyphIcon(Glyph.CROWN, Color(0xFFE3B95C), 16.dp) }
            }
        }
    }
}

/** Weiche Kurve über die ganze Kachel, links ausgeblendet */
@Composable fun BoxScope.Wave(values: List<Double>, color: Color, yFrac: Float = 0.45f) {
    if (values.size < 2) return
    Canvas(Modifier.matchParentSize()) {
        val mn = values.min(); val mx = values.max(); val r = (mx - mn).takeIf { it > 0 } ?: 1.0
        val h = size.height * 0.16f; val y0 = size.height * yFrac
        val path = Path()
        values.forEachIndexed { i, v -> val x = size.width * i / (values.size - 1); val y = (y0 + h * (0.5 - (v - mn) / r)).toFloat()
            if (i == 0) path.moveTo(x, y) else { val px = size.width * (i - 1) / (values.size - 1); val pv = values[i - 1]; val py = (y0 + h * (0.5 - (pv - mn) / r)).toFloat(); val cx = (px + x) / 2; path.cubicTo(cx, py, cx, y, x, y) } }
        drawPath(path, Brush.horizontalGradient(listOf(color.copy(alpha = 0.08f), color.copy(alpha = 0.5f), color)), style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
    }
}

@Composable fun Segs(count: Int, active: Int, color: Color, pos: Float? = null) = Box(Modifier.fillMaxWidth().height(20.dp), contentAlignment = Alignment.CenterStart) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { (0 until count).forEach { i -> Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(3.dp)).background(if (i == active) color else p.line2.copy(alpha = 0.6f))) } }
    pos?.let { f -> BoxWithConstraints(Modifier.fillMaxWidth()) { Box(Modifier.offset(maxWidth * (if (f.isNaN()) 0.5f else f.coerceIn(0.03f, 0.97f)) - 10.dp).size(20.dp).clip(CircleShape).background(Color(0xFFF3F1EC)), contentAlignment = Alignment.Center) { Box(Modifier.size(8.dp).clip(CircleShape).background(color)) } } }
}

@Composable fun Section(g: Glyph, title: String) = Row(Modifier.padding(start = 4.dp, top = 22.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
    GlyphIcon(g, LocalPal.current.text, 22.dp); Spacer(Modifier.width(12.dp)); T(title, 22)
}

@Composable fun Grid(vararg tiles: Pair<String, (@Composable (Modifier) -> Unit)?>, hidden: List<String> = emptyList()) {
    val list = tiles.filter { it.first !in hidden }.mapNotNull { it.second }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // breit: drei nebeneinander, damit kein Wort umbricht
        val n = if (LocalPane.current >= WIDE && (list.size == 3 || list.size > 4)) 3 else 2
        list.chunked(n).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { row.forEach { it(Modifier.weight(1f)) }; repeat(n - row.size) { Spacer(Modifier.weight(1f)) } } }
    }
}

fun statusColor(s: String): Color = when (s) {
    "Optimal", "Keine", "Gut", "Übereinstimmend", "Konstant", "Gering", "Hoch", "Sehr hoch", "Entspannt", "Ruhe", "Durchschnittlich", "Stark", "Hervorragend" -> Color(0xFF6CCFAE)
    "Mittelmäßig", "Mittel", "Mäßig", "Ausreichend", "Verändert", "Später als üblich", "Früher als üblich", "Angespannt" -> Color(0xFFE2D58A)
    else -> Color(0xFFE9967A)
}

@Composable
fun VitalsTab(vm: MainVm, d: AppData, nav: Nav) {
    val p = LocalPal.current; val open = LocalOpen.current
    var yesterday by remember { mutableStateOf(false) }
    val date = if (yesterday) dateMinus(today(), 1) else today()
    val t = d.day(date); val e = Eff(d.settings, d)
    val hid = d.settings.hiddenVitals
    val blue = Color(0xFF6FB3E8); val green = Color(0xFF6CCFAE); val sand = Color(0xFFE2D58A)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp)) {
        Box(Modifier.fillMaxWidth().padding(top = 14.dp)) {
            T("Vitalwerte", 17, modifier = Modifier.align(Alignment.Center))
            T("✎", 22, modifier = Modifier.align(Alignment.CenterEnd).clickable { nav.go("vitalanpassen") }.padding(6.dp))
        }
        Row(Modifier.fillMaxWidth().padding(top = 18.dp)) {
            listOf(true to "Gestern", false to "Heute").forEach { (y, l) ->
                Column(Modifier.weight(1f).clickable { yesterday = y }, horizontalAlignment = Alignment.CenterHorizontally) {
                    T(l, 17, color = if (yesterday == y) p.text else p.muted); Spacer(Modifier.height(10.dp))
                    Box(Modifier.width(110.dp).height(2.dp).background(if (yesterday == y) p.text else Color.Transparent))
                }
            }
        }
        // Tagesform
        Section(Glyph.SPROUT, "Tagesform")
        val m = remember(d, date) { Scores.monitor(d, date) }
        Grid(
            "Tagesformbewertung" to { mod -> VTile("Tagesformbewertung", statusOf(t.form).first, statusOf(t.form).second, t.form?.toString() ?: "–", tint = green, modifier = mod, onClick = { open("Tagesform") }) },
            "Symptommelder" to { mod -> VTile("Symptommelder", null, p.muted, when (m.level) { 2 -> "Starke Anzeichen"; 1 -> "Leichte Anzeichen"; else -> "Keine Anzeichen" }, modifier = mod, onClick = { nav.go("monitor") }) { Planet(Modifier.matchParentSize(), m.level) } },
        hidden = hid)
        // Schlaf
        Section(Glyph.MOON, "Schlaf")
        val clock = remember(d, date) { Daily.innerClock(d, date) }
        val reg = remember(d, date) { Daily.regularity(d, date) }
        val debt = remember(d, date) { Daily.sleepDebt(d, date) }
        val br = remember(d, date) { Daily.breathing(d, date) }
        Grid(
            "Schlafwert" to { mod -> VTile("Schlafwert", statusOf(t.sleepScore).first, blue, t.sleepScore?.toString() ?: "–", tint = blue, modifier = mod, onClick = { open("Schlafwert") }, crown = (t.sleepScore ?: 0) >= 85) },
            "Innere Uhr" to clock?.let { (l, diff) -> @Composable { mod: Modifier -> VTile("Innere Uhr", null, p.muted, l, modifier = mod, onClick = { nav.go("schlaf") }) {
                Canvas(Modifier.matchParentSize()) {
                    val y = size.height * 0.5f
                    listOf(0f to Color.White.copy(alpha = 0.3f), 14f to Color.White.copy(alpha = 0.25f)).forEachIndexed { k, (dy, c) ->
                        val path = Path().apply { moveTo(0f, y + dy.dp.toPx() + 10.dp.toPx()); quadraticBezierTo(size.width / 2, y + dy.dp.toPx() - 8.dp.toPx(), size.width, y + dy.dp.toPx() + 10.dp.toPx()) }
                        drawPath(path, if (k == 0) blue else c, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
                    }
                    val x = (size.width / 2 + (diff / 3.0).toFloat() * size.width / 2).coerceIn(10f, size.width - 10f)
                    drawCircle(Color.White, 7.dp.toPx(), Offset(x, y - 1.dp.toPx())); drawCircle(blue, 3.5.dp.toPx(), Offset(x, y - 1.dp.toPx()))
                    drawCircle(Color.White, 6.dp.toPx(), Offset(size.width / 2, y + 12.dp.toPx()))
                } } } },
            "Schlafzeitenkonstanz" to reg?.let { (l, _, beds) -> @Composable { mod: Modifier -> VTile("Schlafzeitenkonstanz", null, p.muted, l, tint = green, modifier = mod, onClick = { nav.go("schlaf") }) { Wave(beds, green) } } },
            "Schlafdefizit" to debt?.let { (l, mins, series) -> @Composable { mod: Modifier -> VTile("Schlafdefizit", l, statusColor(l), dur(mins), modifier = mod, onClick = { nav.go("schlaf") }) { Wave(series.ifEmpty { listOf(0.0, 0.0) }, blue) } } },
            "Atmung nachts" to br?.let { l -> @Composable { mod: Modifier -> VTile("Atmung nachts", null, p.muted, l, modifier = mod, onClick = { open("Atmung") }) } },
        hidden = hid)
        // Aktivität
        Section(Glyph.FLAME, "Aktivität")
        val act = remember(d, date) { Daily.activityScore(d, date) }
        val target = Daily.kcalTarget(d, date); val kc = t.activeKcal ?: 0.0
        val (cm, cl) = Daily.cardioEffort(d, date)
        Grid(
            "Aktivitätsbewertung" to act?.let { (s, _) -> @Composable { mod: Modifier -> VTile("Aktivitätsbewertung", statusOf(s).first, statusOf(s).second, "$s", tint = sand, modifier = mod, onClick = { nav.go("aktivitaet") }) } },
            "Aktivitätsziel" to { mod -> VTile("Aktivitätsziel", "${kc.roundToInt()} / ${target.roundToInt()} kcal", p.text, "${(kc / target * 100).roundToInt()}", "%", modifier = mod, onClick = { nav.go("aktivitaet") }) {
                Box(Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 20.dp)) {
                    Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(p.line2))
                    BoxWithConstraints(Modifier.fillMaxWidth()) { val f = (kc / target).toFloat().let { if (it.isNaN()) 0f else it.coerceIn(0f, 1f) }
                        Box(Modifier.width(maxWidth * f).height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFFF3F1EC)))
                        Box(Modifier.offset(maxWidth * f - 10.dp, (-7).dp).size(20.dp).clip(CircleShape).background(Color(0xFFF3F1EC)), contentAlignment = Alignment.Center) { Box(Modifier.size(8.dp).clip(CircleShape).background(p.line2)) } }
                } } },
            "Cardio-Anstrengung" to { mod -> VTile("Cardio-Anstrengung", if (cm == 0) "Keine erfassten Aktivitäten" else listOf("Sehr leicht", "Leicht", "Moderat", "Hoch", "Sehr hoch")[cl], p.text, "$cm", "Min.", modifier = mod, onClick = { nav.go("belastung") }) {
                Box(Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 20.dp)) { Segs(5, if (cm == 0) -1 else cl, Color(0xFFE9967A)) } } },
        hidden = hid)
        // Stress
        Section(Glyph.WAVES, "Stress")
        val now = remember(d, date) { if (date == today()) StressLogic.now(d) else Daily.dayStress(d, date)?.let { it to -1 } }
        val res = remember(d) { StressLogic.resilience(d) }
        val resTr = remember(d) { StressLogic.resilienceTrend(d, 21).filterNotNull().map { it.toDouble() } }
        val cum = remember(d) { StressLogic.cumulativeScore(d, java.time.LocalDate.now()) }
        val cumTr = remember(d) { StressLogic.cumulativeTrend(d, 12).filterNotNull().map { it.toDouble() } }
        Grid(
            "Stress tagsüber" to now?.let { (l, i) -> @Composable { mod: Modifier -> VTile("Stress tagsüber", if (i < 0) "Überwiegend am Tag" else "%d:%02d Uhr".format(i / 4, (i % 4) * 15), p.text, StressLogic.LEVELS[l], modifier = mod, onClick = { nav.go("stress") }) {
                Box(Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 20.dp)) { Segs(4, l, if (l >= 2) StressPink else Color(0xFF8DA2F5), (l + 0.5f) / 4f) } } } },
            "Resilienz" to res?.let { r -> @Composable { mod: Modifier -> VTile("Resilienz", null, p.muted, StressLogic.RES[r.level], tint = green, modifier = mod, onClick = { nav.go("stressbew") }) { Wave(resTr, green) } } },
            "Kumulativer Stress" to cum?.let { c -> @Composable { mod: Modifier -> VTile("Kumulativer Stress", null, p.muted, StressLogic.CUM[StressLogic.cumulativeLevel(c)], modifier = mod, onClick = { nav.go("stressbew") }) { Wave(cumTr, blue) } } },
        hidden = hid)
        // Herzgesundheit
        Section(Glyph.HEART, "Herzgesundheit")
        val ca = remember(d) { Daily.cardioAge(d) }
        val vo2 = remember(d) { Daily.lastVo2(d) }
        val hr = remember(d, date) { Daily.currentHr(d, date) }
        val bioTr = remember(d) { (0L..5L).mapNotNull { Insights.bioAge(d, it * 7)?.age }.reversed() }
        Grid(
            "Biologisches Alter" to ca?.let { a -> @Composable { mod: Modifier -> VTile("Biologisches Alter", if (kotlin.math.abs(a) < 1) "Übereinstimmend" else if (a > 0) "Jünger" else "Älter", if (a >= -1) green else Low,
                kotlin.math.abs(a).de(1), if (a >= 0) "Jahre jünger" else "Jahre älter", tint = green, modifier = mod, onClick = { nav.go("bioalter") }) { Wave(bioTr, green, 0.5f) } } },
            "Ausdauerleistungsfähigkeit" to vo2?.let { v -> @Composable { mod: Modifier -> VTile("Ausdauerleistungsfähigkeit", Daily.endurance(v), statusColor(Daily.endurance(v)), v.roundToInt().toString(), "VO₂max", tint = green, modifier = mod, onClick = { open("VO2max") }) } },
            "Herzfrequenz" to hr?.let { (v, h) -> @Composable { mod: Modifier -> VTile("Herzfrequenz", "um $h Uhr", p.text, "$v", "S/min", modifier = mod, onClick = { nav.go("herz") }) } },
        hidden = hid)
        // Wichtige Messparameter
        Section(Glyph.PULSE, "Wichtige Messparameter")
        Grid(
            "Ruhepuls" to e.rhr(t)?.let { v -> @Composable { mod: Modifier -> VTile("Ruhepuls", "Letzte Schlafphase", p.text, v.roundToInt().toString(), "S/min", modifier = mod, onClick = { open("Ruhepuls") }) } },
            "HFV" to e.hrv(t)?.let { v -> @Composable { mod: Modifier -> VTile("HFV", "Letzte Schlafphase", p.text, v.roundToInt().toString(), "ms", modifier = mod, onClick = { open("HRV") }) } },
            "Temperatur" to t.tempDev?.let { v -> @Composable { mod: Modifier -> VTile("Temperatur", "Letzte Schlafphase", p.text, (if (v >= 0) "+" else "−") + kotlin.math.abs(v).de(1), "°C", modifier = mod, onClick = { open("Temperatur") }) } },
            "Atemfrequenz" to e.resp(t)?.let { v -> @Composable { mod: Modifier -> VTile("Atemfrequenz", "Letzte Schlafphase", p.text, v.de(1), "/Min.", modifier = mod, onClick = { open("Atmung") }) } },
            "Sauerstoff" to t.spo2?.let { v -> @Composable { mod: Modifier -> VTile("Sauerstoff", "Letzte Schlafphase", p.text, v.roundToInt().toString(), "%", modifier = mod, onClick = { open("SpO2") }) } },
        hidden = hid)
        Spacer(Modifier.height(110.dp))
    }
}

// ================= Gesundheit (langfristig)
@Composable
fun LongTermTab(vm: MainVm, d: AppData, nav: Nav) {
    val p = LocalPal.current
    val areas = remember(d) { Daily.areas(d) }
    // Stand vor 30 Tagen – für die verschwommene Spur „woher es kommt“
    val before = remember(d) { Daily.areas(d, 30).associateBy { it.key } }
    val habits = remember(d) { Daily.habits(d) }
    TwoPane({
        // Ein Bogen als Skala: links „Braucht Aufmerksamkeit“ (rot) bis rechts „In Bestform“ (blau).
        // Jeder Bereich sitzt als Kreis genau an seiner Stelle auf dem Bogen.
        val scale = listOf(Color(0xFFD99A8B), Color(0xFFCFC88A), Color(0xFF6CCFAE), Color(0xFF6FB3E8))
        // Jeder Bereich hat seinen eigenen Bogen (gleiche Skala, untereinander versetzt):
        // links „Braucht Aufmerksamkeit“ (rot) bis rechts „In Bestform“ (blau). So überdeckt sich nichts.
        val scrW = LocalPane.current
        val lane = 118.dp; val top = 92.dp; val edge = 48.dp
        val rr0 = (scrW / 2 - edge) / 0.9063f
        val drop = rr0 * 0.5774f
        BoxWithConstraints(Modifier.fillMaxWidth().height(top + drop + lane * (maxOf(1, areas.size) - 1) + 96.dp)) {
            val a0 = 205f; val sweep = 130f
            val w = maxWidth; val r = (w / 2 - edge) / 0.9063f
            fun cyOf(i: Int) = top + r + lane * i
            fun pos(i: Int, f: Float): Pair<androidx.compose.ui.unit.Dp, androidx.compose.ui.unit.Dp> {
                val ang = Math.toRadians((a0 + sweep * f.coerceIn(0f, 1f)).toDouble())
                return (w / 2 + r * kotlin.math.cos(ang).toFloat()) to (cyOf(i) + r * kotlin.math.sin(ang).toFloat())
            }
            Canvas(Modifier.fillMaxSize()) {
                drawRect(Brush.verticalGradient(listOf(Color(0x33CFC88A), Color.Transparent), endY = size.height))
                val rr = r.toPx()
                areas.forEachIndexed { i, a ->
                    val c = Offset(size.width / 2, cyOf(i).toPx())
                    val stops = arrayOf(0f to scale[0], (a0 / 360f) to scale[0], ((a0 + sweep * 0.35f) / 360f) to scale[1], ((a0 + sweep * 0.65f) / 360f) to scale[2], ((a0 + sweep) / 360f) to scale[3], 1f to scale[3])
                    drawArc(Brush.sweepGradient(*stops, center = c), a0, sweep, false, Offset(c.x - rr, c.y - rr), Size(rr * 2, rr * 2), alpha = 0.9f, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                    // Verschwommener Kreis, der vom Stand vor 30 Tagen zum heutigen Platz gleitet und dabei kräftiger wird
                    before[a.key]?.takeIf { kotlin.math.abs(it.pos - a.pos) > 0.015f }?.let { b ->
                        for (k in 0 until 6) {
                            val t = k / 6f; val ff = (b.pos + (a.pos - b.pos) * t).coerceIn(0f, 1f)
                            val ang = Math.toRadians((a0 + sweep * ff).toDouble())
                            val ctr = Offset(c.x + rr * kotlin.math.cos(ang).toFloat(), c.y + rr * kotlin.math.sin(ang).toFloat())
                            val rad = 36.dp.toPx(); val col = scale[b.rank].copy(alpha = 0.10f + 0.30f * t)
                            drawCircle(Brush.radialGradient(listOf(col, col.copy(alpha = col.alpha * 0.5f), Color.Transparent), center = ctr, radius = rad), rad, ctr)
                        }
                    }
                }
            }
            areas.forEachIndexed { i, a ->
                val (x, y) = pos(i, a.pos)
                val col = scale[a.rank]
                val trend = before[a.key]?.let { b -> if (a.pos - b.pos > 0.015f) " ↗" else if (b.pos - a.pos > 0.015f) " ↘" else "" } ?: ""
                // Kreis auf dem eigenen Bogen
                Box(Modifier.offset(x - 29.dp, y - 29.dp).size(58.dp).clip(CircleShape).background(Color(0xFF2A2C28))
                    .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.30f), Color.White.copy(alpha = 0.08f))))
                    .border(2.dp, col, CircleShape).clickable { nav.go(if (a.key == "herz") "herz" else if (a.key == "stress") "stressbew" else "schlaf") }, contentAlignment = Alignment.Center) {
                    GlyphIcon(when (a.key) { "schlaf" -> Glyph.MOON; "stress" -> Glyph.WAVES; else -> Glyph.HEART }, Color.White, 24.dp)
                }
                // Beschriftung zur Bogenmitte hin versetzt (senkrecht zum Bogen) – kreuzt so weder den eigenen Bogen noch Nachbarn
                val name = when (a.key) { "schlaf" -> "Schlaf"; "stress" -> "Stress"; else -> "Herz" }
                val status = a.status.lowercase().replaceFirstChar { it.uppercase() }.replace("bestform", "Bestform").replace("aufmerksamkeit", "Aufmerksamkeit").replace("auge", "Auge") + trend
                val ang = Math.toRadians((a0 + sweep * a.pos.coerceIn(0f, 1f)).toDouble())
                val lx = x - 54.dp * kotlin.math.cos(ang).toFloat(); val ly = y - 54.dp * kotlin.math.sin(ang).toFloat()
                // dunkle Unterlage, damit kein Bogen durch die Schrift läuft
                Box(Modifier.offset(lx - 75.dp, ly - 16.dp).width(150.dp), contentAlignment = Alignment.Center) {
                Column(Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xF01F211E)).padding(horizontal = 10.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    T(name, 13, color = Color.White, maxLines = 1)
                    T(status, 12, FontWeight.SemiBold, col, maxLines = 1, align = TextAlign.Center)
                }
                }
            }
            // Skala einmal oben erklärt statt an den Bogenenden
            Row(Modifier.fillMaxWidth().padding(top = 46.dp, start = 20.dp, end = 20.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                T("← Braucht Aufmerksamkeit", 11, color = scale[0]); T("In Bestform →", 11, color = scale[3])
            }
            Box(Modifier.fillMaxWidth().padding(top = 14.dp)) { T("Gesundheit", 17, modifier = Modifier.align(Alignment.Center)) }
        }
    }, {
        Column(Modifier.padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Headline("Was sagen deine langfristigen Gesundheitswerte aus?", if (LocalPane.current < 370.dp) 27 else 34)
            T("Freu dich über deine Stärken und überleg dir, was du noch verbessern kannst. Kleine Schritte für guten Schlaf, ausgewogene Erholung und regelmäßige Bewegung machen mit der Zeit einen echten Unterschied.", 16, color = p.text.copy(alpha = 0.85f), lh = 1.45f)
            if (areas.isEmpty()) Lbl("Nach ein paar Wochen mit Ring und Uhr erscheinen hier deine langfristigen Bereiche.")
            CardBox(onClick = { nav.go("stimmung") }) { Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f)) { T("Stimmung", 17, FontWeight.SemiBold); Lbl(Mood.rate(d, Mood.Range.MONAT, 0)?.let { "Dieser Monat: ${it.title.lowercase()}" } ?: "Festhalten, wie es dir geht") }; T("›", 20, color = p.muted) } }
            FindingsLink(d, nav)
            areas.forEach { a ->
                val bg = when (a.key) { "schlaf" -> Color(0xFF4A4A36); "stress" -> Color(0xFF2B3B4E); else -> Color(0xFF2B4440) }
                val sc = listOf(Color(0xFFD99A8B), Color(0xFFCFC88A), Color(0xFF6CCFAE), Color(0xFF6FB3E8))[a.rank]
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Brush.linearGradient(listOf(bg.copy(alpha = 0.7f), bg))).clickable { nav.go(if (a.key == "herz") "herz" else if (a.key == "stress") "stressbew" else "schlaf") }.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(52.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) { GlyphIcon(when (a.key) { "schlaf" -> Glyph.MOON; "stress" -> Glyph.WAVES; else -> Glyph.HEART }, Color.White, 24.dp) }
                        Spacer(Modifier.width(16.dp))
                        Column { T(a.title, 18); T(a.status, 14, FontWeight.SemiBold, sc) }
                    }
                    Spacer(Modifier.height(14.dp))
                    Box(Modifier.padding(start = 68.dp).clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.1f)).padding(horizontal = 14.dp, vertical = 8.dp)) { T(a.chip, 15) }
                }
            }
            if (habits.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                T("Gewohnheiten und Routinen", 22)
                T("Langfristige Gesundheit beginnt mit kleinen Schritten – Tag für Tag.", 15, color = p.text.copy(alpha = 0.8f))
                habits.forEach { h -> HabitCard(h) }
            }
            Spacer(Modifier.height(110.dp))
        }
    })
}

@Composable private fun HabitCard(h: Daily.Habit) {
    val p = LocalPal.current
    val c1 = Color(0xFFC9917C); val c2 = Color(0xFF8E6A5C)
    CardBox(pad = 20.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(CircleShape).background(p.line), contentAlignment = Alignment.Center) { GlyphIcon(if (h.icon == "☾") Glyph.MOON else Glyph.FLAME, p.text, 22.dp) }
            Spacer(Modifier.width(14.dp))
            Column { T(h.title, 12, FontWeight.SemiBold, p.muted); Row(verticalAlignment = Alignment.Bottom) { T(h.value, 22, FontWeight.Medium); if (h.unit.isNotEmpty()) T(" " + h.unit, 14, modifier = Modifier.padding(bottom = 3.dp)) } }
        }
        Spacer(Modifier.height(12.dp)); T(h.text, 15, color = p.text.copy(alpha = 0.85f), lh = 1.45f)
        if (h.goal != null) {
            val mx = listOfNotNull(h.avg30, h.avg60, h.goal).max()
            Spacer(Modifier.height(14.dp))
            listOfNotNull(h.avg30?.let { Triple("30-Tage-Durchschnitt", it, c1) }, h.avg60?.let { Triple("60-Tage-Durchschnitt", it, c2) }, Triple("Basisziel", h.goal, Color.Transparent)).forEach { (l, v, c) ->
                T(l, 14, color = p.text.copy(alpha = 0.75f), modifier = Modifier.padding(top = 8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        Canvas(Modifier.fillMaxWidth((v / mx).toFloat().coerceIn(0.05f, 1f)).height(12.dp)) {
                            if (c == Color.Transparent) {
                                drawRoundRect(p.line2, cornerRadius = CornerRadius(6.dp.toPx()))
                                clipRect { var x = -size.height; while (x < size.width) { drawLine(Color.White.copy(alpha = 0.25f), Offset(x, size.height), Offset(x + size.height, 0f), 2.dp.toPx()); x += 6.dp.toPx() } }
                            } else drawRoundRect(c, cornerRadius = CornerRadius(6.dp.toPx()))
                        }
                    }
                    T(v.roundToInt().de(), 15, modifier = Modifier.padding(start = 10.dp).width(64.dp))
                }
            }
        }
        Spacer(Modifier.height(14.dp)); T("Betroffene Bereiche", 15)
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { h.areas.forEach { a -> Box(Modifier.clip(RoundedCornerShape(10.dp)).background(p.line).padding(horizontal = 14.dp, vertical = 8.dp)) { T(a, 14) } } }
    }
}

val VITAL_TILES = listOf("Tagesform" to listOf("Tagesformbewertung", "Symptommelder"),
    "Schlaf" to listOf("Schlafwert", "Innere Uhr", "Schlafzeitenkonstanz", "Schlafdefizit", "Atmung nachts"),
    "Aktivität" to listOf("Aktivitätsbewertung", "Aktivitätsziel", "Cardio-Anstrengung"),
    "Stress" to listOf("Stress tagsüber", "Resilienz", "Kumulativer Stress"),
    "Herzgesundheit" to listOf("Biologisches Alter", "Ausdauerleistungsfähigkeit", "Herzfrequenz"),
    "Wichtige Messparameter" to listOf("Ruhepuls", "HFV", "Temperatur", "Atemfrequenz", "Sauerstoff"))

/** Stift in den Vitalwerten: Kacheln ein- und ausblenden */
@Composable
fun VitalsCustomize(vm: MainVm, d: AppData, nav: Nav) {
    Page {
        BackRow("Vitalwerte", nav.back)
        Headline("Kacheln wählen", 30)
        Lbl("Ausgeblendete Kacheln erscheinen nicht in den Vitalwerten. Kacheln ohne Messwerte blendet die App von selbst aus.")
        VITAL_TILES.forEach { (sec, tiles) ->
            CardBox(pad = 14.dp) {
                T(sec, 17)
                tiles.forEach { tl -> val on = tl !in d.settings.hiddenVitals
                    Toggle(tl, null, on) { v -> vm.update { a -> a.copy(settings = a.settings.copy(hiddenVitals = if (v) a.settings.hiddenVitals - tl else a.settings.hiddenVitals + tl)) } } }
            }
        }
    }
}


/** Beschreibung für TalkBack */
fun Modifier.androidx_semantics(desc: String): Modifier = this.semantics(mergeDescendants = true) { contentDescription = desc }

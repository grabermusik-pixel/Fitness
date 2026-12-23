package com.grabermusik.fitness.ui

import androidx.compose.foundation.background

import androidx.compose.animation.core.LinearEasing

import androidx.compose.ui.graphics.graphicsLayer

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.math.min

data class Pal(
    val dark: Boolean, val bg: Color, val nav: Color, val card: Color, val line: Color, val line2: Color,
    val text: Color, val muted: Color, val blue: Color, val blue2: Color, val blue3: Color, val warn: Color, val onWarn: Color,
    val accent: Color, val accentText: Color, val onAccent: Color,
)

private fun contrast(a: Color, b: Color): Float { val x = a.luminance() + 0.05f; val y = b.luminance() + 0.05f; return max(x, y) / min(x, y) }

fun palette(dark: Boolean, accent: Long): Pal {
    val a = Color(accent)
    val p = if (dark) Pal(true, Color(0xFF101417), Color(0xFF161B1F), Color(0xFF1C2226), Color(0xFF2A3136), Color(0xFF3C454B), Color(0xFFF3F1EC), Color(0xFF9AA2A8), Color(0xFF8DC2FF), Color(0xFF3D6E96), Color(0xFFB9E0FF), Color(0xFFE9967A), Color(0xFF101417), a, a, a)
    else Pal(false, Color(0xFFF1F4F0), Color(0xFFFFFFFF), Color(0xFFFFFFFF), Color(0xFFE0E6E1), Color(0xFFC3CBC5), Color(0xFF121614), Color(0xFF59645E), Color(0xFF1F6FB2), Color(0xFF7FB2DD), Color(0xFFBBD9F0), Color(0xFFC4501F), Color.White, a, a, a)
    var t = a; var k = 0; val to = if (dark) Color.White else Color.Black
    while (contrast(t, p.card) < 4.5f && k < 20) { k++; t = lerp(a, to, k / 20f) }
    return p.copy(accentText = t, onAccent = if (a.luminance() > 0.35f) Color(0xFF0D100F) else Color.White)
}

val LocalPal = staticCompositionLocalOf { palette(true, 0xFF7FC8A9) }
val ACCENTS = listOf(0xFF7FC8A9, 0xFFC6F24E, 0xFFFFC83D, 0xFFFF7A59, 0xFFFF5C8A, 0xFFB58CFF, 0xFF4DA3FF, 0xFF19C2C2, 0xFF34D399, 0xFFFF4D4D, 0xFFFF9F1C, 0xFF8E9AAF, 0xFFE8D5B5)
val Spring = spring<Float>(dampingRatio = 0.62f, stiffness = 300f)

// ---------- Bausteine
@Composable fun T(text: String, size: Int = 14, weight: FontWeight = FontWeight.Normal, color: Color = LocalPal.current.text, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE, align: TextAlign? = null, lh: Float = 1.3f) =
    Text(text, modifier, color = color, fontSize = size.sp, fontWeight = weight, fontFamily = AppFont, letterSpacing = if (size >= 24) (-0.4).sp else 0.sp, maxLines = maxLines, overflow = TextOverflow.Ellipsis, textAlign = align, lineHeight = (size * lh).sp)

@Composable fun Lbl(text: String, color: Color = LocalPal.current.muted, modifier: Modifier = Modifier) = T(text, 12, color = color, modifier = modifier)
@Composable fun H1(text: String, modifier: Modifier = Modifier) = T(text, 32, FontWeight.SemiBold, modifier = modifier, lh = 1.15f)
@Composable fun Big(text: String, unit: String = "", size: Int = 24, color: Color = LocalPal.current.text) = Row(verticalAlignment = Alignment.Bottom) {
    T(text, size, FontWeight.Bold, color); if (unit.isNotEmpty()) T(" $unit", 13, color = LocalPal.current.muted, modifier = Modifier.padding(bottom = (size / 8).dp))
}

/** Kinder gleiten gestaffelt herein. */
fun Modifier.rise(i: Int): Modifier = composed {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(40L * i); shown = true }
    val a by animateFloatAsState(if (shown) 1f else 0f, tween(450, easing = FastOutSlowInEasing), label = "rise")
    this.graphicsLayer { alpha = a; translationY = (1 - a) * 40f }
}

@Composable fun CardBox(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, pad: Dp = 16.dp, border: Color? = null, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPal.current
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val sc by animateFloatAsState(if (pressed) 0.97f else 1f, Spring, label = "press")
    Column(modifier.then(CardMark).fillMaxWidth().graphicsLayer { scaleX = sc; scaleY = sc }.clip(RoundedCornerShape(26.dp))
        .background(Brush.verticalGradient(listOf(lerp(p.card, Color.White, if (p.dark) 0.035f else 0f), p.card)))
        .then(if (border != null) Modifier.border(1.5.dp, border, RoundedCornerShape(26.dp)) else Modifier)
        .then(if (onClick != null) Modifier.clickable(src, null, onClick = onClick) else Modifier).padding(pad), content = content)
}

/** Breite, die einer Seite zur Verfügung steht (ohne Menüleiste). Ab 600 dp – aufgeklapptes Fold – gibt es zwei Spalten. */
val LocalPane = compositionLocalOf { 0.dp }
val WIDE = 600.dp

/** Kennzeichnet Karten, damit eine breite Seite sie nebeneinander legen kann */
private object CardMark : androidx.compose.ui.layout.ParentDataModifier { override fun androidx.compose.ui.unit.Density.modifyParentData(parentData: Any?): Any? = parentData ?: CardMark }
private class AlignMark(val h: Alignment.Horizontal) : androidx.compose.ui.layout.ParentDataModifier { override fun androidx.compose.ui.unit.Density.modifyParentData(parentData: Any?): Any? = this@AlignMark }
private object WideScope : ColumnScope {
    override fun Modifier.weight(weight: Float, fill: Boolean) = this
    override fun Modifier.align(alignment: Alignment.Horizontal) = this.then(AlignMark(alignment))
    override fun Modifier.alignBy(alignmentLine: androidx.compose.ui.layout.VerticalAlignmentLine) = this
    override fun Modifier.alignBy(alignmentLineBlock: (androidx.compose.ui.layout.Measured) -> Int) = this
}
/** Aufeinanderfolgende Karten in zwei Spalten, alles andere (Titel, Auswahl, Knöpfe) über die ganze Breite */
@Composable private fun WideColumns(gap: Dp, content: @Composable ColumnScope.() -> Unit) = androidx.compose.ui.layout.Layout({ WideScope.content() }) { ms, c ->
    val g = gap.roundToPx(); val w = c.maxWidth; val cw = (w - g) / 2; val y = intArrayOf(0, 0)
    val put = ms.mapIndexed { i, m ->
        val card = m.parentData === CardMark
        // eine einzelne Karte zwischen zwei Überschriften darf die ganze Breite nutzen
        val alone = card && ms.getOrNull(i - 1)?.parentData !== CardMark && ms.getOrNull(i + 1)?.parentData !== CardMark
        if (card && !alone) { val pl = m.measure(androidx.compose.ui.unit.Constraints(maxWidth = cw)); val k = if (y[0] <= y[1]) 0 else 1
            val at = Triple(pl, k * (cw + g), y[k]); if (pl.height > 0) y[k] += pl.height + g; at }
        else { val pl = m.measure(androidx.compose.ui.unit.Constraints(maxWidth = w)); val top = maxOf(y[0], y[1]); val h = (m.parentData as? AlignMark)?.h
            val at = Triple(pl, h?.align(pl.width, w, layoutDirection) ?: 0, top); if (pl.height > 0) { y[0] = top + pl.height + g; y[1] = y[0] }; at }
    }
    layout(w, maxOf(y[0], y[1])) { put.forEach { (pl, x, t) -> pl.placeRelative(x, t) } }
}
/** Hauptseiten: zugeklappt untereinander, aufgeklappt links das Wichtigste, rechts die Karten – jede Seite rollt für sich */
@Composable fun TwoPane(left: @Composable ColumnScope.() -> Unit, right: @Composable ColumnScope.() -> Unit) {
    val w = LocalPane.current
    if (w >= WIDE) Row(Modifier.fillMaxSize()) { CompositionLocalProvider(LocalPane provides w / 2) {
        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), content = left)
        Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), content = right) } }
    else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { left(); right() }
}

@Composable fun Page(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    if (LocalPane.current >= WIDE) Box(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp)) { WideColumns(12.dp, content) }
    else Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)

@Composable fun Ring(progress: Float, color: Color, size: Dp, stroke: Dp, track: Color = LocalPal.current.line, start: Float = -90f, sweep: Float = 360f, content: @Composable BoxScope.() -> Unit = {}) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val a by animateFloatAsState(if (shown) progress.coerceIn(0f, 1f) else 0f, spring(0.75f, 40f), label = "ring")
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = stroke.toPx(); val tl = Offset(s / 2, s / 2); val sz = Size(this.size.width - s, this.size.height - s)
            drawArc(track, start, sweep, false, tl, sz, style = Stroke(s, cap = StrokeCap.Round))
            if (a > 0.002f) drawArc(color, start, sweep * a, false, tl, sz, style = Stroke(s, cap = StrokeCap.Round))
        }
        content()
    }
}

@Composable fun Bar(frac: Float, color: Color = LocalPal.current.accent, height: Dp = 6.dp, modifier: Modifier = Modifier) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val a by animateFloatAsState(if (shown) frac.coerceIn(0f, 1f) else 0f, spring(0.8f, 60f), label = "bar")
    Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(height / 2)).background(LocalPal.current.line)) {
        Box(Modifier.fillMaxWidth(a).fillMaxHeight().clip(RoundedCornerShape(height / 2)).background(color))
    }
}

@Composable fun Pill(label: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = LocalPal.current
    val bg by animateColorAsState(if (on) p.accent else Color.Transparent, label = "pbg")
    val fg by animateColorAsState(if (on) p.onAccent else p.text, label = "pfg")
    Box(modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(22.dp)).background(bg).border(1.dp, if (on) p.accent else p.line2, RoundedCornerShape(22.dp))
        .clickable(onClick = onClick).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
        T(label, 13, FontWeight.SemiBold, fg, maxLines = 1)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable fun Pills(options: List<String>, isOn: (String) -> Boolean, onClick: (String) -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { options.forEach { o -> Pill(o, isOn(o)) { onClick(o) } } }

@Composable fun Segmented(options: List<String>, sel: String, onSel: (String) -> Unit) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.card).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEach { o ->
            val on = o == sel
            val bg by animateColorAsState(if (on) p.accent else Color.Transparent, label = "seg")
            Box(Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(12.dp)).background(bg).clickable { onSel(o) }, contentAlignment = Alignment.Center) {
                T(o, 14, FontWeight.SemiBold, if (on) p.onAccent else p.muted, maxLines = 1)
            }
        }
    }
}

@Composable fun Toggle(name: String, sub: String?, on: Boolean, onChange: (Boolean) -> Unit) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { onChange(!on) }, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { T(name, 14, FontWeight.SemiBold); if (sub != null) Lbl(sub) }
        Switch(on, onChange, colors = SwitchDefaults.colors(checkedTrackColor = p.accent, checkedThumbColor = p.onAccent, uncheckedTrackColor = p.line2, uncheckedThumbColor = p.bg, uncheckedBorderColor = p.line2))
    }
}

@Composable fun Stepper(name: String, sub: String?, value: String, onMinus: () -> Unit, onPlus: () -> Unit, subColor: Color = LocalPal.current.muted) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { T(name, 14, FontWeight.SemiBold); if (sub != null) Lbl(sub, subColor) }
        RoundBtn("−", onMinus); T(value, 15, FontWeight.SemiBold, modifier = Modifier.width(92.dp), align = TextAlign.Center); RoundBtn("+", onPlus)
    }
}

@Composable fun RoundBtn(label: String, onClick: () -> Unit) {
    val p = LocalPal.current
    Box(Modifier.size(44.dp).clip(RoundedCornerShape(22.dp)).background(p.line).clickable(onClick = onClick), contentAlignment = Alignment.Center) { T(label, 20, FontWeight.SemiBold) }
}

@Composable fun BigButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val p = LocalPal.current
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val sc by animateFloatAsState(if (pressed) 0.96f else 1f, Spring, label = "bb")
    Box(modifier.fillMaxWidth().height(56.dp).graphicsLayer { scaleX = sc; scaleY = sc }.clip(RoundedCornerShape(28.dp)).background(if (enabled) p.accent else p.line)
        .clickable(src, null, enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) { T(text, 17, FontWeight.SemiBold, if (enabled) p.onAccent else p.muted) }
}

@Composable fun OutlineButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = LocalPal.current
    Box(modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(24.dp)).border(1.dp, p.line2, RoundedCornerShape(24.dp)).clickable(onClick = onClick), contentAlignment = Alignment.Center) { T(text, 15, FontWeight.SemiBold) }
}

@Composable fun BackRow(label: String, onBack: () -> Unit) {
    val p = LocalPal.current
    Row(Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(22.dp)).clickable(onClick = onBack).padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        T("‹", 26, FontWeight.SemiBold, p.accentText); Spacer(Modifier.width(6.dp)); T(label, 15, FontWeight.SemiBold, p.accentText)
    }
}

@Composable fun Row2(left: String, right: String, last: Boolean = false, sub: String? = null, rightColor: Color = LocalPal.current.text, onClick: (() -> Unit)? = null) {
    val p = LocalPal.current
    Column {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { T(left, 14, FontWeight.SemiBold); if (sub != null) Lbl(sub) }
            T(right, 13, FontWeight.SemiBold, rightColor)
        }
        if (!last) HorizontalDivider(color = p.line)
    }
}

@Composable fun Field(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, keyboard: androidx.compose.ui.text.input.KeyboardType = androidx.compose.ui.text.input.KeyboardType.Text, singleLine: Boolean = true) {
    val p = LocalPal.current
    OutlinedTextField(value, onChange, modifier.fillMaxWidth(), label = { Text(label) }, singleLine = singleLine,
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = keyboard),
        colors = OutlinedTextFieldDefaults.colors(focusedTextColor = p.text, unfocusedTextColor = p.text, focusedBorderColor = p.accent, unfocusedBorderColor = p.line2, focusedLabelColor = p.accentText, unfocusedLabelColor = p.muted, cursorColor = p.accentText),
        shape = RoundedCornerShape(14.dp))
}

/** Balken mit Vorperiode dahinter. */
@Composable fun Bars(values: List<Double?>, labels: List<String>, color: Color, prev: List<Double?> = emptyList(), height: Dp = 120.dp, highlight: Int = -1, fmt: (Double) -> String = { shortNum(it) }) {
    val p = LocalPal.current
    val mx = (values + prev).filterNotNull().maxOrNull()?.takeIf { it > 0 } ?: 1.0
    Column {
        ScrubBox(values.indices.map { if (values[it] == null && prev.getOrNull(it) == null) null else (it + 0.5f) / values.size }, { i ->
            (labels.getOrNull(i)?.takeIf { labels.size == values.size } ?: dayOfSeries(i, values.size)) + " · " + (values[i]?.let(fmt) ?: "–") + (prev.getOrNull(i)?.let { " (davor ${fmt(it)})" } ?: "") }, Modifier.fillMaxWidth().height(height)) {
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
            values.forEachIndexed { i, v ->
                val target = ((v ?: 0.0) / mx).toFloat()
                val pv = ((prev.getOrNull(i) ?: 0.0) / mx).toFloat()
                val a by animateFloatAsState(target, spring(0.6f, 120f), label = "b$i")
                Row(Modifier.weight(1f).fillMaxHeight(), horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.Bottom) {
                    if (prev.isNotEmpty()) Box(Modifier.weight(1f).fillMaxHeight(max(0.02f, pv)).clip(RoundedCornerShape(4.dp)).background(p.line2))
                    Box(Modifier.weight(1f).fillMaxHeight(max(0.02f, a)).clip(RoundedCornerShape(4.dp)).background(if (i == highlight || highlight < 0) color else color.copy(alpha = 0.55f)))
                }
            }
        }
        }
        if (labels.isNotEmpty()) Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            labels.forEach { T(it, 10, color = p.muted, modifier = Modifier.weight(1f), align = TextAlign.Center, maxLines = 1) }
        }
    }
}

@Composable fun Spark(values: List<Double>, color: Color, modifier: Modifier = Modifier) {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val a by animateFloatAsState(if (shown) 1f else 0f, tween(1200, easing = FastOutSlowInEasing), label = "spark")
    Canvas(modifier) {
        if (values.size < 2) return@Canvas
        val mn = values.min(); val mx = values.max(); val r = (mx - mn).takeIf { it > 0 } ?: 1.0
        val path = Path()
        values.forEachIndexed { i, v -> val x = size.width * i / (values.size - 1); val y = (size.height * (1 - (v - mn) / r)).toFloat() * 0.85f + size.height * 0.075f; if (i == 0) path.moveTo(x, y) else path.lineTo(x, y) }
        clipRect(right = size.width * a) { drawPath(path, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)) }
    }
}

/** Landschaft hinter der Gesundheitsseite: grün bei guter Tagesform, rote Wolken bei schlechter. */
/** Echtes Landschaftsfoto wie bei Oura: Wiese bei guter Tagesform, Morgenlicht im Mittelfeld, Unwetter wenn es dir schlecht geht. */
@Composable fun Scene(form: Int?, modifier: Modifier = Modifier, height: androidx.compose.ui.unit.Dp = 560.dp) {
    val p = LocalPal.current
    val f = form ?: 80
    val alt = java.time.LocalDate.now().dayOfYear % 2 == 0
    val res = when {
        f >= 85 -> if (alt) com.grabermusik.fitness.R.drawable.bg_opt2 else com.grabermusik.fitness.R.drawable.bg_opt1
        f >= 70 -> if (alt) com.grabermusik.fitness.R.drawable.bg_good2 else com.grabermusik.fitness.R.drawable.bg_good1
        else -> if (alt) com.grabermusik.fitness.R.drawable.bg_bad2 else com.grabermusik.fitness.R.drawable.bg_bad1
    }
    val inf = rememberInfiniteTransition(label = "scene")
    val zoom by inf.animateFloat(1.04f, 1.14f, infiniteRepeatable(tween(28000, easing = LinearEasing), RepeatMode.Reverse), label = "zoom")
    val pan by inf.animateFloat(-12f, 12f, infiniteRepeatable(tween(36000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pan")
    Box(modifier.fillMaxWidth().height(height).clipToBounds()) {
        androidx.compose.animation.Crossfade(res, animationSpec = tween(1400), label = "photo") { r ->
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(r), contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = zoom; scaleY = zoom; translationX = pan.dp.toPx() }
            )
        }
        // oben leicht abdunkeln für Lesbarkeit, unten weich in den Seitenhintergrund auslaufen
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(
            0f to Color.Black.copy(alpha = if (p.dark) 0.45f else 0.25f),
            0.35f to Color.Black.copy(alpha = if (p.dark) 0.15f else 0.05f),
            0.7f to p.bg.copy(alpha = 0.55f),
            1f to p.bg)))
    }
}

fun Color.toArgbInt(): Int = this.toArgb()

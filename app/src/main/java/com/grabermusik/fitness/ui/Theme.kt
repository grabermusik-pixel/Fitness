package com.grabermusik.fitness.ui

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
    val p = if (dark) Pal(true, Color(0xFF0D100F), Color(0xFF121614), Color(0xFF171C1A), Color(0xFF252B28), Color(0xFF3A423E), Color(0xFFF2F5F3), Color(0xFF9BA5A0), Color(0xFF7CC4FF), Color(0xFF3D6E96), Color(0xFFB9E0FF), Color(0xFFFF8A5B), Color(0xFF0D100F), a, a, a)
    else Pal(false, Color(0xFFF1F4F0), Color(0xFFFFFFFF), Color(0xFFFFFFFF), Color(0xFFE0E6E1), Color(0xFFC3CBC5), Color(0xFF121614), Color(0xFF59645E), Color(0xFF1F6FB2), Color(0xFF7FB2DD), Color(0xFFBBD9F0), Color(0xFFC4501F), Color.White, a, a, a)
    var t = a; var k = 0; val to = if (dark) Color.White else Color.Black
    while (contrast(t, p.card) < 4.5f && k < 20) { k++; t = lerp(a, to, k / 20f) }
    return p.copy(accentText = t, onAccent = if (a.luminance() > 0.35f) Color(0xFF0D100F) else Color.White)
}

val LocalPal = staticCompositionLocalOf { palette(true, 0xFFC6F24E) }
val ACCENTS = listOf(0xFFC6F24E, 0xFFFFC83D, 0xFFFF7A59, 0xFFFF5C8A, 0xFFB58CFF, 0xFF4DA3FF, 0xFF19C2C2, 0xFF34D399, 0xFFFF4D4D, 0xFFFF9F1C, 0xFF8E9AAF, 0xFFE8D5B5)
val Spring = spring<Float>(dampingRatio = 0.62f, stiffness = 300f)

// ---------- Bausteine
@Composable fun T(text: String, size: Int = 14, weight: FontWeight = FontWeight.Normal, color: Color = LocalPal.current.text, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE, align: TextAlign? = null, lh: Float = 1.3f) =
    Text(text, modifier, color = color, fontSize = size.sp, fontWeight = weight, maxLines = maxLines, overflow = TextOverflow.Ellipsis, textAlign = align, lineHeight = (size * lh).sp)

@Composable fun Lbl(text: String, color: Color = LocalPal.current.muted, modifier: Modifier = Modifier) = T(text, 12, color = color, modifier = modifier)
@Composable fun H1(text: String, modifier: Modifier = Modifier) = T(text, 32, FontWeight.Bold, modifier = modifier, lh = 1.15f)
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
    Column(modifier.fillMaxWidth().graphicsLayer { scaleX = sc; scaleY = sc }.clip(RoundedCornerShape(20.dp)).background(p.card)
        .then(if (border != null) Modifier.border(2.dp, border, RoundedCornerShape(20.dp)) else Modifier)
        .then(if (onClick != null) Modifier.clickable(src, null, onClick = onClick) else Modifier).padding(pad), content = content)
}

@Composable fun Page(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)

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
@Composable fun Bars(values: List<Double?>, labels: List<String>, color: Color, prev: List<Double?> = emptyList(), height: Dp = 120.dp, highlight: Int = -1) {
    val p = LocalPal.current
    val mx = (values + prev).filterNotNull().maxOrNull()?.takeIf { it > 0 } ?: 1.0
    Column {
        Row(Modifier.fillMaxWidth().height(height), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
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
@Composable fun Scene(form: Int?, modifier: Modifier = Modifier) {
    val p = LocalPal.current
    val good = (form ?: 80) >= 70
    val inf = rememberInfiniteTransition(label = "scene")
    val sway by inf.animateFloat(-3f, 3f, infiniteRepeatable(tween(4000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "sway")
    val drift by inf.animateFloat(-14f, 14f, infiniteRepeatable(tween(9000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "drift")
    val glow by inf.animateFloat(0.92f, 1.08f, infiniteRepeatable(tween(5000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "glow")
    val c = if (good) (if (p.dark) listOf(0xFF10291B, 0xFF1A4028, 0xFF22572F, 0xFF2F7A3F, if ((form ?: 0) >= 85) 0xFFF2F7B0 else 0xFFB9C98A) else listOf(0xFFDCEFD9, 0xFFB4DBAE, 0xFF8CC886, 0xFF4E9E55, if ((form ?: 0) >= 85) 0xFFFFD84D else 0xFFF2E3A0))
    else (if (p.dark) listOf(0xFF2A1114, 0xFF4A1A1E, 0xFF6B2326, 0xFF8C2F2F, 0xFF7A3A33) else listOf(0xFFF8E1DC, 0xFFEFC0B8, 0xFFE6A398, 0xFFD98577, 0xFFE9B9A8))
    val col = c.map { Color(it) }
    val s0 by animateColorAsState(col[0], tween(900), label = "s0")
    Canvas(modifier.fillMaxWidth().height(230.dp)) {
        val sx = size.width / 390f; val sy = size.height / 230f
        fun P(x: Float, y: Float) = Offset(x * sx, y * sy)
        drawRect(s0)
        drawCircle(col[4], 22f * sx * glow, P(332f, 126f))
        if (good) {
            drawPath(Path().apply { moveTo(0f, 150 * sy); cubicTo(80 * sx, 110 * sy, 150 * sx, 120 * sy, 220 * sx, 140 * sy); cubicTo(290 * sx, 160 * sy, 340 * sx, 120 * sy, 390 * sx, 135 * sy); lineTo(390 * sx, 230 * sy); lineTo(0f, 230 * sy); close() }, col[1])
            listOf(Triple(60f, 132f, 12f), Triple(96f, 128f, 9f), Triple(252f, 142f, 13f), Triple(300f, 138f, 8f)).forEachIndexed { i, (x, b, r) ->
                rotate(if (i % 2 == 0) sway else -sway, P(x, b)) {
                    drawLine(col[3], P(x, b), P(x, b - 14), 3.dp.toPx(), StrokeCap.Round)
                    drawCircle(col[3], r * sx, P(x, b - 22))
                }
            }
            drawPath(Path().apply { moveTo(0f, 170 * sy); cubicTo(70 * sx, 140 * sy, 140 * sx, 150 * sy, 200 * sx, 165 * sy); cubicTo(260 * sx, 180 * sy, 330 * sx, 150 * sy, 390 * sx, 160 * sy); lineTo(390 * sx, 230 * sy); lineTo(0f, 230 * sy); close() }, col[2])
            drawPath(Path().apply { moveTo(0f, 196 * sy); cubicTo(100 * sx, 176 * sy, 260 * sx, 186 * sy, 390 * sx, 178 * sy); lineTo(390 * sx, 230 * sy); lineTo(0f, 230 * sy); close() }, p.bg)
        } else {
            fun cloud(x: Float, y: Float, color: Color, dx: Float) = translate(dx * sx, 0f) {
                drawOval(color, P(x - 62, y - 20), Size(124 * sx, 40 * sy)); drawOval(color, P(x - 60, y - 32), Size(60 * sx, 40 * sy)); drawOval(color, P(x - 12, y - 38), Size(68 * sx, 44 * sy))
            }
            cloud(270f, 146f, col[1], drift); cloud(92f, 124f, col[2], -drift * 0.7f); cloud(190f, 106f, col[3], drift * 0.5f)
            listOf(40f, 150f, 260f, 360f).forEach { x -> drawOval(p.bg, P(x - 80, 176f), Size(160 * sx, 60 * sy)) }
            drawRect(p.bg, P(0f, 206f), Size(size.width, 24 * sy))
        }
    }
}

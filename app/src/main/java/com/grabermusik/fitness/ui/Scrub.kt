package com.grabermusik.fitness.ui

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.grabermusik.fitness.de
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

private val Pill = Color(0xFFF3EEEA)

/**
 * Antippen zeigt den nächstgelegenen Messpunkt mit genauer Zeit und Wert,
 * Wischen nach links oder rechts springt zu den Punkten daneben. Erneutes Antippen blendet es aus.
 * [xs] ist je Punkt die waagrechte Lage als Anteil der Breite (null = kein Punkt).
 */
@Composable
fun ScrubBox(xs: List<Float?>, label: (Int) -> String, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val p = LocalPal.current
    val haptic = LocalHapticFeedback.current
    var sel by remember(xs.size) { mutableStateOf<Int?>(null) }
    var w by remember { mutableStateOf(1) }
    val idx = remember(xs) { xs.withIndex().filter { it.value != null }.map { it.index to it.value!! } }
    fun nearest(px: Float): Int? { val f = px / w.coerceAtLeast(1); return idx.minByOrNull { abs(it.second - f) }?.first }
    fun select(i: Int?) { if (i != null && i != sel) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); sel = i }
    // TalkBack liest das Diagramm als Zusammenfassung vor
    val desc = remember(idx) { if (idx.isEmpty()) "Diagramm ohne Werte" else "Diagramm mit ${idx.size} Werten, zuletzt ${label(idx.last().first)}" }
    Box(modifier.semantics { contentDescription = desc }.onSizeChanged { w = it.width }
        .pointerInput(idx) { detectTapGestures(onTap = { o -> val n = nearest(o.x); if (n == sel) sel = null else select(n) }) }
        .pointerInput(idx) { detectHorizontalDragGestures(onDragStart = { o -> select(nearest(o.x)) }) { ch, _ -> ch.consume(); select(nearest(ch.position.x)) } }) {
        content()
        val i = sel
        val f = i?.let { xs.getOrNull(it) }
        if (i != null && f != null) {
            Canvas(Modifier.matchParentSize()) {
                drawLine(p.text.copy(alpha = 0.8f), Offset(size.width * f, 0f), Offset(size.width * f, size.height), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
            }
            BoxWithConstraints(Modifier.matchParentSize()) {
                val pw = 230.dp
                Box(Modifier.offset(x = (maxWidth * f - pw / 2).coerceIn(0.dp, (maxWidth - pw).coerceAtLeast(0.dp))).width(pw), contentAlignment = Alignment.TopCenter) {
                    Box(Modifier.clip(RoundedCornerShape(16.dp)).background(Pill).padding(horizontal = 12.dp, vertical = 6.dp)) {
                        T(label(i), 13, FontWeight.Medium, Color(0xFF1A1A1A), maxLines = 2)
                    }
                }
            }
        }
    }
}

/** Tag eines täglichen Verlaufs, der heute endet: „Mo 14.12.“ bzw. „Heute“ */
fun dayOfSeries(i: Int, size: Int): String {
    val back = (size - 1 - i).toLong(); if (back == 0L) return "Heute"
    val d = LocalDate.now().minusDays(back)
    return d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.GERMANY).take(2) + " %d.%d.".format(d.dayOfMonth, d.monthValue)
}

/** Zahl kurz und lesbar */
fun shortNum(v: Double): String = if (abs(v) >= 100) v.toInt().de() else if (abs(v) >= 10) v.toInt().toString() else v.de(1)


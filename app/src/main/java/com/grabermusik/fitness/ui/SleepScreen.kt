package com.grabermusik.fitness.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.grabermusik.fitness.*
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.roundToInt

@Composable
private fun CurveChart(c: SleepLearn.Curve, label: (Double) -> String) {
    val p = LocalPal.current
    val pts = c.xs.zip(c.ys).filter { it.second != null }
    if (pts.size < 3) return
    val lo = pts.minOf { it.second!! }; val hi = pts.maxOf { it.second!! }.coerceAtLeast(lo + 1)
    ScrubBox(c.xs.zip(c.ys).map { (x, y) -> if (y == null) null else ((x - c.xs.first()) / (c.xs.last() - c.xs.first()).let { if (it == 0.0) 1.0 else it }).toFloat() }, { i -> label(c.xs[i]) + " · " + (c.ys[i]?.let { shortNum(it) } ?: "–") }, Modifier.fillMaxWidth().height(100.dp)) {
    Canvas(Modifier.fillMaxSize()) {
        val x0 = c.xs.first(); val x1 = c.xs.last()
        fun X(x: Double) = ((x - x0) / (x1 - x0) * size.width).toFloat()
        fun Y(y: Double) = (size.height - (y - lo) / (hi - lo) * size.height * 0.85 - size.height * 0.05).toFloat()
        val path = Path(); pts.forEachIndexed { i, (x, y) -> if (i == 0) path.moveTo(X(x), Y(y!!)) else path.lineTo(X(x), Y(y!!)) }
        drawPath(path, p.blue, style = Stroke(3.dp.toPx()))
        c.best?.let { b -> drawLine(p.accent, Offset(X(b), 0f), Offset(X(b), size.height), 2.dp.toPx()); drawCircle(p.accent, 6.dp.toPx(), Offset(X(b), Y(c.bestY!!))) }
    }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { listOf(c.xs.first(), (c.xs.first() + c.xs.last()) / 2, c.xs.last()).forEach { x -> Lbl(label(x)) } }
}

@Composable
fun SleepScreen(d: AppData, nav: Nav, vm: MainVm) {
    val p = LocalPal.current
    val plan = remember(d) { SleepLearn.tonight(d) }
    val finds = remember(d) { SleepLearn.findings(d) }
    val bc = remember(d) { SleepLearn.bedCurve(d) }
    val dc = remember(d) { SleepLearn.durCurve(d) }
    val ns = remember(d) { SleepLearn.nights(d) }
    Page {
        BackRow("Zurück", nav.back)
        H1("Schlaf")
        if (plan == null) { NapManualCard(vm, d); Lbl("Nach ein paar Nächten mit Ring oder Uhr lernt die App deinen Schlaf kennen."); return@Page }
        CardBox(pad = 16.dp, border = p.blue) {
            Lbl("Heute Nacht")
            T("${Insights.clock(plan.from)} – ${Insights.clock(plan.to)}", 30, FontWeight.Bold, p.blue)
            Lbl("einschlafen · für ${hm(plan.need)} Std. Schlaf bis ${Insights.clock(plan.wake)}")
            Spacer(Modifier.height(8.dp)); T(plan.reason, 14)
        }
        NapManualCard(vm, d)
        if (bc.best != null && ns.size >= 10) CardBox(pad = 14.dp) {
            Lbl("Wie gut du schläfst, je nach Einschlafzeit")
            T("Am besten um ${Insights.clock(bc.best)}", 16, FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp)); CurveChart(bc) { Insights.clock(it) }
        }
        if (dc.best != null && ns.size >= 10) CardBox(pad = 14.dp) {
            Lbl("Wie erholt du bist, je nach Schlafdauer")
            T("Optimal: ${hm(dc.best * 60)} Std.", 16, FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp)); CurveChart(dc) { hm(it * 60) }
        }
        CardBox(pad = 12.dp) {
            Lbl("Deine Aufstehzeiten · gelernt aus Oura bzw. der Uhr")
            DayOfWeek.values().forEachIndexed { i, dw ->
                val day = LocalDate.now().with(java.time.temporal.TemporalAdjusters.nextOrSame(dw))
                val w = SleepLearn.usualWake(d, day)
                val cnt = ns.count { LocalDate.parse(it.date).dayOfWeek == dw }
                if (w != null) Row2(dw.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.GERMANY), Insights.clock(w), i == 6, if (cnt >= 2) "$cnt Nächte" else "geschätzt aus ähnlichen Tagen")
            }
        }
        if (finds.isNotEmpty()) Lbl("Was die App über deinen Schlaf gelernt hat")
        finds.forEach { f ->
            CardBox(pad = 14.dp, border = if (f.tip != null) p.warn.copy(alpha = 0.6f) else null) {
                T(f.title, 15, FontWeight.SemiBold); T(f.text, 14)
                f.tip?.let { Spacer(Modifier.height(4.dp)); T("Vorschlag: $it", 13, FontWeight.SemiBold, p.accentText) }
            }
        }
        Lbl("Ausgewertet: ${ns.size} Nächte. Qualität = Schlafwert und Tagesform am Morgen. Neue Nächte fließen automatisch ein, die Empfehlung passt sich an.")
    }
}

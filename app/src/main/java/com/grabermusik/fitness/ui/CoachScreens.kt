package com.grabermusik.fitness.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.grabermusik.fitness.*
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun RecRow(vm: MainVm, d: AppData, r: Coach.Rec, nav: Nav) {
    val p = LocalPal.current
    val fb = d.recFeedback[Coach.kind(r)] ?: 0
    Column(Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(28.dp)).background(p.card).then(if (r.route != null) Modifier.clickable { nav.go(r.route) } else Modifier).padding(start = 20.dp, end = 12.dp, top = 18.dp, bottom = 8.dp)) {
        T(r.title, 17); Spacer(Modifier.height(4.dp))
        T(r.text, 14, color = p.text.copy(alpha = 0.8f), lh = 1.4f)
        Row(verticalAlignment = Alignment.CenterVertically) {
            T(r.why, 12, color = Color(0xFF6FB3E8), modifier = Modifier.weight(1f))
            listOf("👍" to 1, "👎" to -1).forEach { (e, v) -> val on = (v > 0 && fb > 0) || (v < 0 && fb < 0)
                Box(Modifier.size(44.dp).clip(CircleShape).background(if (on) p.line else Color.Transparent).clickable { vm.update { it.copy(recFeedback = it.recFeedback + (Coach.kind(r) to ((it.recFeedback[Coach.kind(r)] ?: 0) + v).coerceIn(-5, 5))) }; vm.toast = if (v > 0) "Gemerkt – mehr davon" else "Gemerkt – seltener" },
                    contentAlignment = Alignment.Center) { T(e, if (on) 20 else 16) } }
        }
    }
}

@Composable
fun CoachScreen(vm: MainVm, d: AppData, nav: Nav) {
    val p = LocalPal.current
    val recs = remember(d) { Coach.recommendations(d) }
    val form = remember(d) { Coach.train(d, "Tagesform", holdout = 7) }
    val sleep = remember(d) { Coach.train(d, "Schlafwert", holdout = 7) }
    val trend = remember(d) { Coach.weightTrend(d) }
    val green = Color(0xFF6CCFAE); val coral = Color(0xFFE9967A)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0x556FB3E8), p.bg)))) {
            Column(Modifier.padding(horizontal = 22.dp, vertical = 14.dp)) {
                Box(Modifier.fillMaxWidth()) {
                    T("‹", 30, color = p.text, modifier = Modifier.clip(CircleShape).clickable { nav.back() }.padding(horizontal = 8.dp))
                    T("Coach", 17, modifier = Modifier.align(Alignment.Center))
                }
                Spacer(Modifier.height(30.dp))
                Headline("Was ich über dich gelernt habe", 34); Spacer(Modifier.height(8.dp))
                OutlineButton("Analyse: Muster, Zusammenhänge, Vorhersage") { nav.go("brain") }; Spacer(Modifier.height(8.dp))
                T("Die App lernt aus deinen eigenen Tagen, was dir guttut, und sortiert Empfehlungen nach deinem Feedback. Alles wird auf deinem Handy berechnet.", 15, color = p.text.copy(alpha = 0.85f), lh = 1.45f)
            }
        }
        Column(Modifier.padding(horizontal = 14.dp)) {
            form?.let { m ->
                Section(Glyph.SPROUT, "Belastung und Tagesform morgen")
                val fc = remember(d) { Coach.loadEffect(m) }
                if (fc == null) T("Wie stark du dich belastest, verändert deine Tagesform am nächsten Tag bisher kaum.", 15, color = p.text.copy(alpha = 0.8f), lh = 1.45f, modifier = Modifier.padding(horizontal = 4.dp))
                else {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        fc.forEach { (s, f) ->
                            Column(Modifier.weight(1f).clip(RoundedCornerShape(26.dp)).background(p.card).padding(vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                T(if (f > 0) "+$f" else if (f < 0) "−${-f}" else "±0", 24, FontWeight.Light, if (f > 0) green else if (f < 0) coral else p.text)
                                Spacer(Modifier.height(8.dp)); T("Belastung $s", 12, color = p.text.copy(alpha = 0.6f))
                            }
                        }
                    }
                    T("So viele Punkte Tagesform bringt oder kostet dich die Belastung von heute voraussichtlich morgen, verglichen mit einem üblichen Tag.", 13, color = p.muted, modifier = Modifier.padding(start = 4.dp, top = 8.dp))
                }
            }
            listOfNotNull(form, sleep).forEach { m ->
                Section(if (m.target == "Schlafwert") Glyph.MOON else Glyph.SPROUT, "Was ${if (m.target == "Schlafwert") "deinen Schlafwert" else "deine ${m.target}"} beeinflusst")
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(p.card).padding(20.dp)) {
                    if (m.effects.isEmpty()) T("Noch kein klarer Zusammenhang.", 15, color = p.muted)
                    m.effects.take(8).forEach { e -> val c = if (e.impact >= 0) green else coral
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 10.dp)) {
                            Column(Modifier.weight(1f)) {
                                T(e.name, 15)
                                T(if (e.unit == "ja") "an Tagen mit gegenüber ohne" else "je ${if (e.unit == "Punkte") "Punkt" else e.unit} mehr: ${if (e.perUnit >= 0) "+" else "−"}${abs(e.perUnit).de(1)}", 12, color = p.text.copy(alpha = 0.6f))
                            }
                            T((if (e.impact >= 0) "+" else "−") + abs(e.impact).de(0), 22, FontWeight.Light, c)
                        }
                        Spacer(Modifier.height(6.dp))
                        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(p.line2.copy(alpha = 0.5f))) {
                            Box(Modifier.fillMaxWidth((abs(e.impact) / 15).toFloat().coerceIn(0.03f, 1f)).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(c)) }
                    }
                    Spacer(Modifier.height(12.dp))
                    T("Gelernt aus ${m.n} Tagen · erklärt ${(m.r2 * 100).roundToInt()} % der Schwankung" + (m.mae?.let { " · Vorhersage letzte Woche ±${it.de(1)} Punkte" } ?: ""), 12, color = p.muted)
                }
            }
            if (form == null) { Section(Glyph.SPROUT, "Das Modell lernt noch")
                T("Ab etwa zwei Wochen mit Tagesform und Tagespuls erkennt die App, was deine Werte verändert. Das Tagebuch macht es deutlich genauer.", 15, color = p.text.copy(alpha = 0.8f), lh = 1.45f, modifier = Modifier.padding(horizontal = 4.dp)) }
            trend?.let { tr ->
                Section(Glyph.PULSE, "Gewichtstrend · 6 Wochen")
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(p.card).clickable { nav.go("koerper") }.padding(20.dp)) {
                    Row(verticalAlignment = Alignment.Bottom) { T("${if (tr.perWeek >= 0) "+" else "−"}${abs(tr.perWeek).de(2)}", 40, FontWeight.Light); T(" kg pro Woche", 14, modifier = Modifier.padding(bottom = 8.dp)) }
                    T(tr.text, 14, color = p.text.copy(alpha = 0.7f))
                }
            }
            Section(Glyph.SUN, "Alle Empfehlungen")
            recs.forEach { RecRow(vm, d, it, nav) }
            if (recs.isEmpty()) T("Gerade gibt es nichts zu empfehlen – alles im grünen Bereich.", 15, color = p.muted, modifier = Modifier.padding(horizontal = 4.dp))
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(p.card).clickable { nav.go("woche") }.padding(vertical = 16.dp), contentAlignment = Alignment.Center) { T("Wochenrückblick", 16, FontWeight.SemiBold) }
            Spacer(Modifier.height(40.dp))
        }
    }
}

// ================= Körperzusammensetzung
/** Trend mit Pfeil: Richtung am Pfeil, Bewertung an Farbe und Wort */
@Composable
fun BodyTrend(m: Body.M, t: Body.Trend?) {
    val p = LocalPal.current
    if (t == null) { Lbl("noch kein Trend"); return }
    if (t.delta == 0.0) { Lbl("→ unverändert"); return }
    T((if (t.delta > 0) "▲ +" else "▼ −") + abs(t.delta).de(m.dec) + when (t.good) { true -> " · günstig"; false -> " · ungünstig"; null -> "" }, 12, FontWeight.SemiBold, when (t.good) { true -> p.accentText; false -> p.warn; null -> p.muted })
}

@Composable
fun BodyCompCard(d: AppData) {
    val p = LocalPal.current
    val l = remember(d) { Body.latest(d) }
    val rc = remember(d) { Body.recomp(d) }
    val tr = remember(d) { Body.trends(d) }
    if (l.size <= 2) {
        CardBox(pad = 14.dp) { Lbl("Körperzusammensetzung"); Lbl("Trag eine vollständige Messung deiner Fitdays-Waage ein („Messung der Waage eintragen“), dann erscheinen hier alle Werte.") }
        return
    }
    rc?.let {
        CardBox(pad = 14.dp, border = if (it.fat < 0 && it.lean >= -0.2) p.accent else null) {
            Lbl("Veränderung seit ${fmtDate(it.since)}")
            Row {
                Column(Modifier.weight(1f)) { Lbl("Fettmasse"); T("${if (abs(it.fat) < 0.05) "±" else if (it.fat > 0) "+" else "−"}${abs(it.fat).de(1)} kg", 18, FontWeight.Bold, if (abs(it.fat) < 0.05) p.text else if (it.fat < 0) p.accentText else p.warn) }
                Column(Modifier.weight(1f)) { Lbl("Fettfreie Masse"); T("${if (abs(it.lean) < 0.05) "±" else if (it.lean > 0) "+" else "−"}${abs(it.lean).de(1)} kg", 18, FontWeight.Bold, if (abs(it.lean) < 0.05) p.text else if (it.lean > 0) p.accentText else p.warn) }
            }
            Lbl(it.text)
        }
    }
    CardBox(pad = 12.dp) {
        Lbl("Körperzusammensetzung")
        tr.values.maxByOrNull { it.days }?.let { Lbl("Veränderung seit ${fmtDate(it.since)}. Grün ist günstig, Orange ungünstig.") } ?: Lbl("Den Trend gibt es ab der zweiten Messung.")
        Body.METRICS.filter { it.key in l }.forEach { m ->
            val (date, v) = l[m.key]!!
            val st = Body.status(m, v, d.settings)
            val (lo, hi) = Body.range(m, d.settings)
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    T(m.key, 14, FontWeight.SemiBold)
                    Lbl(if (lo != null || hi != null) "Norm ${lo?.de(1) ?: "–"} bis ${hi?.de(1) ?: "–"}" else m.hint)
                }
                Column(horizontalAlignment = Alignment.End) {
                    T(Body.fmt(m, v), 15, FontWeight.Bold, when (st) { 0 -> p.text; 1 -> p.warn; else -> p.warn })
                    BodyTrend(m, tr[m.key])
                }
            }
        }
    }
}

@Composable
fun ScaleEntry(vals: MutableMap<String, String>) {
    CardBox(pad = 14.dp) {
        T("Alle Werte der Waage", 15, FontWeight.SemiBold)
        Lbl("Übernimm die Zahlen aus der Fitdays-App. Leere Felder werden, wo möglich, berechnet.")
        Spacer(Modifier.height(6.dp))
        Body.METRICS.filter { it.key !in setOf("Gewicht", "Körperfett", "BMI") }.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { m -> Field(m.key + if (m.unit.isNotEmpty()) " (${m.unit})" else "", vals[m.key] ?: "", { vals[m.key] = it }, Modifier.weight(1f), androidx.compose.ui.text.input.KeyboardType.Decimal) }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun WeekScreen(d: AppData, nav: Nav) {
    val p = LocalPal.current
    var off by remember { mutableStateOf(0L) }
    val w = remember(d, off) { Review.week(d, off) }
    Page {
        BackRow("Zurück", nav.back)
        Headline("Wochenrückblick", 34)
        Segmented(listOf("Vorletzte Woche", "Letzte 7 Tage"), if (off == 0L) "Letzte 7 Tage" else "Vorletzte Woche") { off = if (it == "Letzte 7 Tage") 0L else 1L }
        WeekSummary(w)
        WeekGrid(w.lines)
        w.learned?.let { CardBox(pad = 14.dp) { Lbl("Gelernt"); T(it, 14) } }
        w.focus?.let { CardBox(pad = 14.dp, border = p.accent, onClick = { nav.go("coach") }) { Lbl("Fokus für die nächste Woche"); T(it, 16, FontWeight.SemiBold) } }
        if (w.goalChanges.isNotEmpty()) CardBox(pad = 14.dp) { Lbl("Deine Ziele sind mitgewachsen"); w.goalChanges.forEach { Lbl(it) } }
        val stats = Nudges.NAMES.keys.mapNotNull { k -> val (r, n) = Nudges.rate(d, k); if (n >= 3) Triple(Nudges.NAMES[k]!!, r, n) else null }
        if (stats.isNotEmpty()) CardBox(pad = 14.dp) {
            Lbl("Welche Hinweise bei dir wirken")
            Spacer(Modifier.height(6.dp))
            stats.sortedByDescending { it.second }.forEach { (n, r, c) -> RateBar(n, r, c) }
            Lbl("Hinweise, auf die du selten reagierst, schickt die App seltener.")
        }
    }
}

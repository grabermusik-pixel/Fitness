package com.grabermusik.fitness.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
    CardBox(pad = 14.dp, onClick = r.route?.let { { nav.go(it) } }) {
        T(r.title, 15, FontWeight.SemiBold)
        T(r.text, 13, color = p.text)
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Lbl(r.why, modifier = Modifier.weight(1f))
            listOf("👍" to 1, "👎" to -1).forEach { (e, v) ->
                Box(Modifier.size(40.dp).clickable { vm.update { it.copy(recFeedback = it.recFeedback + (Coach.kind(r) to ((it.recFeedback[Coach.kind(r)] ?: 0) + v).coerceIn(-5, 5))) }; vm.toast = if (v > 0) "Gemerkt – davon mehr" else "Gemerkt – kommt seltener" },
                    contentAlignment = Alignment.Center) { T(e, if ((v > 0 && fb > 0) || (v < 0 && fb < 0)) 20 else 16) }
            }
        }
    }
}

@Composable
fun CoachCard(vm: MainVm, d: AppData, nav: Nav, modifier: Modifier = Modifier) {
    val recs = remember(d) { Coach.recommendations(d) }
    if (recs.isEmpty()) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            T("Empfehlungen für heute", 16, FontWeight.SemiBold, modifier = Modifier.weight(1f))
            T("Alle ›", 14, FontWeight.SemiBold, LocalPal.current.accentText, Modifier.clickable { nav.go("coach") }.padding(8.dp))
        }
        recs.take(2).forEach { RecRow(vm, d, it, nav) }
    }
}

@Composable
fun CoachScreen(vm: MainVm, d: AppData, nav: Nav) {
    val p = LocalPal.current
    val recs = remember(d) { Coach.recommendations(d) }
    val form = remember(d) { Coach.train(d, "Tagesform", holdout = 7) }
    val sleep = remember(d) { Coach.train(d, "Schlafwert", holdout = 7) }
    val trend = remember(d) { Coach.weightTrend(d) }
    Page {
        BackRow("Gesundheit", nav.back)
        H1("Coach")
        Lbl("Die App lernt aus deinen eigenen Tagen, was dir guttut, und sortiert Empfehlungen nach deinem Feedback.")
        OutlineButton("Wochenrückblick") { nav.go("woche") }
        recs.forEach { RecRow(vm, d, it, nav) }
        if (recs.isEmpty()) Lbl("Gerade gibt es nichts zu empfehlen – alles im grünen Bereich.")

        form?.let { m ->
            CardBox(pad = 16.dp) {
                Lbl("Vorhersage für morgen")
                val fc = remember(d) { Coach.forecast(d, m) }
                Row { fc.forEach { (s, f) -> Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) { T("$f", 22, FontWeight.Bold, if (f >= 70) p.accentText else p.warn); Lbl("bei ${s.roundToInt()}") } } }
                Lbl("Erwartete Tagesform morgen je nach Belastung heute (0–21).")
            }
        }
        listOfNotNull(form, sleep).forEach { m ->
            CardBox(pad = 16.dp) {
                Lbl("Was deinen ${m.target} beeinflusst")
                Spacer(Modifier.height(4.dp))
                if (m.effects.isEmpty()) Lbl("Noch kein klarer Zusammenhang.")
                m.effects.take(8).forEach { e ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                        Column(Modifier.weight(1f)) {
                            T(e.name, 14, FontWeight.SemiBold)
                            Lbl(if (e.unit == "ja") "an Tagen mit gegenüber ohne" else "je ${if (e.unit == "Punkte") "Punkt" else e.unit} mehr: ${if (e.perUnit >= 0) "+" else "−"}${abs(e.perUnit).de(1)}")
                        }
                        T((if (e.impact >= 0) "+" else "−") + abs(e.impact).de(0), 16, FontWeight.Bold, if (e.impact >= 0) p.accentText else p.warn)
                    }
                    Bar((abs(e.impact) / 15).toFloat().coerceAtMost(1f), if (e.impact >= 0) p.accent else p.warn, 4.dp)
                }
                Spacer(Modifier.height(8.dp))
                Lbl("Gelernt aus ${m.n} Tagen · erklärt ${(m.r2 * 100).roundToInt()} % der Schwankung" + (m.mae?.let { " · Vorhersage letzte Woche ±${it.de(1)} Punkte" } ?: ""))
            }
        }
        if (form == null) CardBox(pad = 16.dp) {
            T("Das Modell lernt noch", 15, FontWeight.SemiBold)
            Lbl("Ab etwa zwei Wochen mit Tagesform und Tagespuls erkennt die App, was deine Werte verändert. Das Tagebuch macht es deutlich genauer.")
        }
        trend?.let { tr ->
            CardBox(pad = 16.dp, onClick = { nav.go("koerper") }) {
                Lbl("Gewichtstrend · 6 Wochen")
                T("${if (tr.perWeek >= 0) "+" else "−"}${abs(tr.perWeek).de(2)} kg pro Woche", 18, FontWeight.Bold)
                Lbl(tr.text)
            }
        }
        Lbl("Alle Berechnungen laufen auf deinem Handy. Es werden keine Daten verschickt.")
    }
}

// ================= Körperzusammensetzung
@Composable
fun BodyCompCard(d: AppData) {
    val p = LocalPal.current
    val l = remember(d) { Body.latest(d) }
    val rc = remember(d) { Body.recomp(d) }
    if (l.size <= 2) {
        CardBox(pad = 14.dp) { Lbl("Körperzusammensetzung"); Lbl("Trag eine vollständige Messung deiner Fitdays-Waage ein („Messung der Waage eintragen“), dann erscheinen hier alle Werte.") }
        return
    }
    rc?.let {
        CardBox(pad = 14.dp, border = if (it.fat < 0 && it.lean >= -0.2) p.accent else null) {
            Lbl("Veränderung · 4 Wochen")
            Row {
                Column(Modifier.weight(1f)) { Lbl("Fettmasse"); T("${if (it.fat >= 0) "+" else "−"}${abs(it.fat).de(1)} kg", 18, FontWeight.Bold, if (it.fat <= 0) p.accentText else p.warn) }
                Column(Modifier.weight(1f)) { Lbl("Fettfreie Masse"); T("${if (it.lean >= 0) "+" else "−"}${abs(it.lean).de(1)} kg", 18, FontWeight.Bold, if (it.lean >= 0) p.accentText else p.warn) }
            }
            Lbl(it.text)
        }
    }
    CardBox(pad = 12.dp) {
        Lbl("Körperzusammensetzung")
        Body.METRICS.filter { it.key in l }.forEach { m ->
            val (date, v) = l[m.key]!!
            val st = Body.status(m, v, d.settings)
            val prev = Body.before(d, m.key, date, 28)
            val (lo, hi) = Body.range(m, d.settings)
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    T(m.key, 14, FontWeight.SemiBold)
                    Lbl(listOfNotNull(if (lo != null || hi != null) "Norm ${lo?.de(1) ?: "–"} bis ${hi?.de(1) ?: "–"}" else m.hint,
                        prev?.let { val dv = v - it; if (abs(dv) >= 0.05) "${if (dv >= 0) "+" else "−"}${abs(dv).de(m.dec)} in 4 Wochen" else null }).joinToString(" · "))
                }
                T(Body.fmt(m, v), 15, FontWeight.Bold, when (st) { 0 -> p.text; 1 -> p.warn; else -> p.warn })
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
        H1("Wochenrückblick")
        Segmented(listOf("Vorletzte Woche", "Letzte 7 Tage"), if (off == 0L) "Letzte 7 Tage" else "Vorletzte Woche") { off = if (it == "Letzte 7 Tage") 0L else 1L }
        T(w.headline, 17, FontWeight.SemiBold)
        if (w.lines.isNotEmpty()) CardBox(pad = 12.dp) {
            w.lines.forEachIndexed { i, l ->
                val good = l.delta?.let { if (l.higherBetter) it > 0 else it < 0 }
                Row2(l.name, l.now + (l.delta?.takeIf { kotlin.math.abs(it) >= 0.05 }?.let { "  (${if (it >= 0) "+" else "−"}${kotlin.math.abs(it).de(1)})" } ?: ""), i == w.lines.size - 1,
                    rightColor = when (good) { true -> p.accentText; false -> p.warn; null -> p.text })
            }
        }
        w.learned?.let { CardBox(pad = 14.dp) { Lbl("Gelernt"); T(it, 14) } }
        w.focus?.let { CardBox(pad = 14.dp, border = p.accent, onClick = { nav.go("coach") }) { Lbl("Fokus für die nächste Woche"); T(it, 16, FontWeight.SemiBold) } }
        if (w.goalChanges.isNotEmpty()) CardBox(pad = 14.dp) { Lbl("Deine Ziele sind mitgewachsen"); w.goalChanges.forEach { Lbl(it) } }
        val stats = Nudges.NAMES.keys.mapNotNull { k -> val (r, n) = Nudges.rate(d, k); if (n >= 3) Triple(Nudges.NAMES[k]!!, r, n) else null }
        if (stats.isNotEmpty()) CardBox(pad = 14.dp) {
            Lbl("Welche Hinweise bei dir wirken")
            stats.sortedByDescending { it.second }.forEach { (n, r, c) -> Row2(n, "${(r * 100).roundToInt()} % · $c×") }
            Lbl("Hinweise, auf die du selten reagierst, schickt die App seltener.")
        }
    }
}

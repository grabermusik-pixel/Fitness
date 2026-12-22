package com.grabermusik.fitness.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.grabermusik.fitness.*
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Zusammenfassung einer Gruppe von Bausteinen zu einer Zahl (gewichteter Schnitt). */
fun groupScore(parts: List<Contrib>): Int? {
    val w = parts.filter { it.weight > 0 }
    if (w.isEmpty()) return null
    return (w.sumOf { it.score * it.weight }.toDouble() / w.sumOf { it.weight }).roundToInt()
}

val FORM_GROUPS = listOf(
    Triple("Erholung", "♡", setOf("HRV-Balance", "Ruhepuls nachts", "Zeit im Erholungszustand")),
    Triple("Schlaf", "☾", setOf("Gesamtschlaf", "Erholsamer Schlaf", "Wachzeit", "Unterbrechungen")),
    Triple("Körper", "✧", setOf("Körpertemperatur", "Atemfrequenz", "Nächtliche Atmung")),
)
private val SLEEP_GROUPS = listOf(
    Triple("Dauer", "◔", setOf("Gesamtschlaf", "Effizienz")),
    Triple("Qualität", "☾", setOf("REM-Schlaf", "Tiefschlaf", "Ruhe")),
    Triple("Rhythmus", "◷", setOf("Einschlafzeit", "Timing")),
)

fun formHeadline(f: Int) = when { f >= 85 -> "Bereit für mehr"; f >= 70 -> "Gut erholt"; f >= 55 -> "Halte heute Maß"; else -> "Erholung hat Vorrang" }
private fun sleepHeadline(s: Int) = when { s >= 85 -> "Eine erholsame Nacht"; s >= 70 -> "Eine solide Nacht"; s >= 55 -> "Da geht noch mehr"; else -> "Eine unruhige Nacht" }
private fun energyHeadline(e: Int) = when { e >= 70 -> "Viel Energie übrig"; e >= 45 -> "Noch gut im Tank"; e >= 25 -> "Langsam leerer"; else -> "Zeit zum Auftanken" }

/** Ein Satz, der erklärt, was heute hilft und was bremst. */
private fun whyText(parts: List<Contrib>): String {
    val w = parts.filter { it.weight > 0 }
    if (w.isEmpty()) return ""
    val best = w.maxBy { it.score }; val worst = w.minBy { it.score }
    return if (worst.score >= 70) "Alle Bausteine liegen im guten Bereich, am stärksten ${best.name}."
    else "Am meisten hilft heute ${best.name} (${best.value}). Am meisten bremst ${worst.name} (${worst.value})."
}

private fun dayLabels(range: Long): List<String> {
    val now = LocalDate.now()
    return if (range <= 7) (range - 1 downTo 0L).map { now.minusDays(it).let { x -> if (it == 0L) "Heute" else x.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.GERMANY).take(2) } }
    else listOf(now.minusDays(range - 1), now.minusDays(range / 2), now).map { "%d.%d.".format(it.dayOfMonth, it.monthValue) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScoreSheet(key: String, d: AppData, nav: Nav, close: () -> Unit) {
    val p = LocalPal.current
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val t = d.day(today())
    val r = remember(d) { Scores.compute(d, today()) }
    val e = Eff(d.settings, d)
    ModalBottomSheet(onDismissRequest = close, sheetState = state, containerColor = p.bg) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 36.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            T(key, 15, FontWeight.Medium, p.muted, modifier = Modifier.fillMaxWidth(), align = TextAlign.Center)
            when (key) {
                "Tagesform" -> {
                    val f = t.form ?: run { Lbl("Noch keine Tagesform für heute."); return@Column }
                    SegmentGauge(FORM_GROUPS.map { (n, i, set) -> GaugePart(n, i, groupScore(r.formParts.filter { it.name in set })) }.filter { it.score != null }, center = {
                        T(f.toString(), 64, FontWeight.Light); T(statusOf(f).first.uppercase(), 13, FontWeight.SemiBold, statusOf(f).second)
                    })
                    // Zeigt das Health Radar Belastung, sagt die Überschrift das – auch bei guter Tagesform (wie Oura)
                    val radar = Scores.monitor(d, today()).level
                    Headline(if (radar >= 1) "Spür in dich hinein" else formHeadline(f), 30, TextAlign.Center, Modifier.fillMaxWidth())
                    if (radar >= 1) T("Deine Tagesform sieht gut aus, aber das Health Radar zeigt ${if (radar >= 2) "starke" else "leichte"} Anzeichen, dass dich etwas belastet.", 15,
                        color = p.text.copy(alpha = 0.85f), align = TextAlign.Center, modifier = Modifier.fillMaxWidth(), lh = 1.45f)
                    T(whyText(r.formParts), 15, color = p.text.copy(alpha = 0.85f), align = TextAlign.Center, modifier = Modifier.fillMaxWidth(), lh = 1.45f)
                    FORM_GROUPS.forEach { (n, i, set) ->
                        val ps = r.formParts.filter { it.name in set }
                        if (ps.isNotEmpty()) GroupCard(n, i, groupScore(ps), startOpen = n == "Erholung") { ps.forEach { c -> ContribRow(c.name, c.value, c.score) } }
                    }
                    if (t.nightHr.isNotEmpty()) CardBox(pad = 18.dp) {
                        T("NACHTPULS", 12, FontWeight.SemiBold, p.muted); Spacer(Modifier.height(6.dp))
                        NightHrChart(t.nightHr, t.bedH ?: 23.0, p.text)
                        Lbl("Nur vom Ring – die Uhr trägst du nachts nicht.")
                    }
                }
                "Schlafwert" -> {
                    val s = t.sleepScore ?: run { Lbl("Noch kein Schlafwert für heute."); return@Column }
                    Row(verticalAlignment = Alignment.Bottom) { T(s.toString(), 64, FontWeight.Light); Spacer(Modifier.width(10.dp)); T(statusOf(s).first.uppercase(), 14, FontWeight.SemiBold, statusOf(s).second, modifier = Modifier.padding(bottom = 14.dp)) }
                    Headline(sleepHeadline(s), 30)
                    val napT = Daily.napTotal(d, t.date)
                    T((if (napT >= 10) "Der Tagschlaf hat deine Gesamtschlafzeit für heute um ${napT.roundToInt().let { m -> if (m >= 60) "${m / 60} Std. ${m % 60} Min." else "$m Min." }} erhöht. " else "") + whyText(r.sleepParts), 15, color = p.text.copy(alpha = 0.85f), lh = 1.45f)
                    val sl = e.sleep(t); val deep = e.deep(t); val rem = e.rem(t)
                    if (sl != null && deep != null && rem != null) CardBox(pad = 18.dp) {
                        T("SCHLAFPHASEN", 12, FontWeight.SemiBold, p.muted); Spacer(Modifier.height(10.dp))
                        StageBar(deep, rem, (sl - deep - rem).coerceAtLeast(0.0), e.awake(t) ?: 0.0)
                        t.hyp?.let { h -> Spacer(Modifier.height(18.dp)); Hypnogram(h, t.bedH ?: 23.0) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val total = (sl ?: 0.0) + Daily.napTotal(d, t.date)
                        StatTile("Gesamtschlaf", hm(total) + " Std.", if (total > (sl ?: 0.0) + 1) "inkl. Tagschlaf" else null, modifier = Modifier.weight(1f))
                        StatTile("Zeit im Bett", hm(e.inBed(t)) + " Std.", modifier = Modifier.weight(1f))
                    }
                    t.sleepSrc?.let { src -> Lbl("Aufgezeichnet von $src" + if (src.contains("+")) " · überlappende Aufzeichnungen gemittelt" else "") }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StatTile("Eingeschlafen", t.bedH?.let { clockOf(it) } ?: "–", modifier = Modifier.weight(1f))
                        StatTile("Aufgewacht", t.wakeH?.let { clockOf(it) } ?: "–", modifier = Modifier.weight(1f))
                    }
                    SLEEP_GROUPS.forEach { (n, i, set) ->
                        val ps = r.sleepParts.filter { it.name in set }
                        if (ps.isNotEmpty()) GroupCard(n, i, groupScore(ps), startOpen = n == "Qualität") { ps.forEach { c -> ContribRow(c.name, c.value, c.score) } }
                    }
                    r.sleepParts.filter { it.name.startsWith("Nickerchen") }.forEach { c -> CardBox(pad = 16.dp) { T(c.name, 15, FontWeight.SemiBold); Lbl(c.value) } }
                }
                else -> { // Energie
                    val en = t.energy ?: run { Lbl("Noch keine Energie für heute."); return@Column }
                    val col = when { en >= 60 -> Good; en >= 35 -> Okay; else -> Low }
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Ring(en / 100f, col, 180.dp, 14.dp, track = p.line) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) { T("$en", 52, FontWeight.Light); T("PROZENT", 11, FontWeight.SemiBold, p.muted) }
                        }
                    }
                    Headline(energyHeadline(en), 30, TextAlign.Center, Modifier.fillMaxWidth())
                    val start = r.energyParts.firstOrNull { it.name == "Start am Morgen" }?.score?.toDouble()
                    val bank = start?.let { val ni = Daily.napInfo(d, t.date); Insights.energyBank(t, it, true, ni.first, ni.second) }
                    if (bank != null) CardBox(pad = 18.dp) {
                        T("VERLAUF HEUTE", 12, FontWeight.SemiBold, p.muted); Spacer(Modifier.height(10.dp))
                        EnergyArea(bank.curve, col)
                    }
                    CardBox(pad = 18.dp) {
                        T("WOHER UND WOHIN", 12, FontWeight.SemiBold, p.muted); Spacer(Modifier.height(6.dp))
                        val mx = r.energyParts.maxOfOrNull { it.score }?.coerceAtLeast(1) ?: 1
                        r.energyParts.forEach { c ->
                            val plus = !c.value.startsWith("−")
                            Column(Modifier.padding(vertical = 8.dp)) {
                                Row { T(c.name, 14, modifier = Modifier.weight(1f)); T(c.value, 14, FontWeight.SemiBold, if (c.name == "Start am Morgen") p.text else if (plus) Good else Low) }
                                Spacer(Modifier.height(6.dp))
                                Bar(c.score / mx.toFloat(), if (c.name == "Start am Morgen") p.text.copy(alpha = 0.8f) else if (plus) Good else Low, 4.dp)
                            }
                        }
                    }
                }
            }
            // Verlauf
            var range by remember { mutableStateOf(7L) }
            val value: (Day) -> Double? = { x -> when (key) { "Tagesform" -> x.form?.toDouble(); "Schlafwert" -> x.sleepScore?.toDouble(); else -> x.energy?.toDouble() } }
            val series = ((range - 1) downTo 0L).map { value(d.day(dateMinus(today(), it))) }
            val prior = (1L..30L).mapNotNull { value(d.day(dateMinus(today(), it))) }
            Spacer(Modifier.height(4.dp))
            T("Verlauf", 20, FontWeight.SemiBold)
            Segmented(listOf("7 Tage", "30 Tage", "90 Tage"), "$range Tage") { range = it.substringBefore(" ").toLong() }
            CardBox(pad = 16.dp) {
                TrendChart(series, dayLabels(range), when (key) { "Schlafwert" -> p.blue; "Energie" -> Okay; else -> Good })
            }
            val now = series.lastOrNull()
            if (prior.size >= 3 && now != null) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf("Ø 7 Tage" to prior.take(7).average(), "Ø 30 Tage" to prior.average()).forEach { (l, a) ->
                    val dv = now - a
                    StatTile(l, a.roundToInt().toString(), if (abs(dv) >= 1) "heute ${if (dv > 0) "+" else "−"}${abs(dv).roundToInt()}" else "heute gleich", if (dv >= 0) Good else Low, Modifier.weight(1f))
                }
            }
            val more = when (key) { "Tagesform" -> "form"; "Schlafwert" -> "schlaf"; else -> null }
            more?.let { OutlineButton("Mehr dazu") { close(); nav.go(it) } }
            if (key == "Tagesform" || key == "Schlafwert") OuraCompare(key, d)
        }
    }
}

/** Unauffälliger Abgleich mit Oura: Ouras Wert von heute eintragen, die App gleicht sich daran an */
@Composable
private fun OuraCompare(key: String, d: AppData) {
    val p = LocalPal.current
    val vm: MainVm = androidx.lifecycle.viewmodel.compose.viewModel()
    val k = today(); val t = d.day(k)
    val form = key == "Tagesform"
    val oura = if (form) t.ouraReadiness else t.ouraSleep
    val own = if (form) t.form else t.sleepScore
    var open by remember { mutableStateOf(false) }
    var txt by remember(oura) { mutableStateOf(oura?.toString() ?: "") }
    val info = Calibrate.info(d.settings, if (form) "form" else "sleep")
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            T(if (oura != null) "Oura heute: $oura" + (own?.let { o -> " · App $o" } ?: "") else "Mit Oura vergleichen", 13, color = p.muted, modifier = Modifier.weight(1f))
            T(if (open) "×" else "✎", 14, color = p.muted)
        }
        if (open) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Field(if (form) "Ouras Tagesform" else "Ouras Schlafwert", txt, { v -> txt = v.filter { it.isDigit() }.take(3) }, Modifier.weight(1f), androidx.compose.ui.text.input.KeyboardType.Number)
            val v = txt.toIntOrNull()?.takeIf { it in 1..100 }
            OutlineButton("Sichern", Modifier.width(120.dp)) {
                vm.update { a -> val x = a.day(k)
                    Calibrate.fit(a.copy(days = a.days + (k to if (form) x.copy(ouraReadiness = v) else x.copy(ouraSleep = v)))) }
                open = false
            }
        }
        info?.let { c -> T("Angeglichen aus ${c.n} Tagen · Abweichung ${c.before.roundToInt()} → ${c.after.roundToInt()} Punkte", 12, color = p.muted.copy(alpha = 0.7f)) }
            ?: T("Ab 14 Tagen mit Oura-Wert gleicht sich die App an.", 12, color = p.muted.copy(alpha = 0.7f))
        OuraWhy(d, form, info?.n ?: 0)
        if (form) TempEntry(vm, d)
    }
}

/** Erklärt nachvollziehbar, warum die eigene Berechnung (Ring + Uhr) heute von Ouras Zahl abweicht.
 *  Ouras Zahl wird nie übernommen – nur die Messwerte fließen ein. */
@Composable
private fun OuraWhy(d: AppData, form: Boolean, calN: Int) {
    val p = LocalPal.current
    val k = today(); val t = d.day(k)
    val oura = (if (form) t.ouraReadiness else t.ouraSleep) ?: return
    val own = (if (form) t.form else t.sleepScore) ?: return
    val diff = own - oura
    val up = diff > 0
    val reasons = buildList {
        if (kotlin.math.abs(diff) < 3) { add("Praktisch gleich – die eigene Rechnung trifft Oura."); return@buildList }
        if (form) {
            // Schlaf fließt in die Tagesform ein: bewertet die App den Schlaf anders, wirkt das hier weiter
            val sDiff = (t.sleepScore ?: 0) - (t.ouraSleep ?: t.sleepScore ?: 0)
            if (kotlin.math.abs(sDiff) >= 4) add("Die App bewertet den Schlaf ${if (sDiff > 0) "höher" else "tiefer"} (${t.sleepScore} statt ${t.ouraSleep}) – der Schlaf zählt in die Tagesform.")
            if (t.tempDev == null) add("Für heute fehlt noch die Körpertemperatur, Oura rechnet sie mit.")
            else if (t.tempDev >= 0.3) add("Erhöhte Temperatur (${if (t.tempDev >= 0) "+" else ""}${t.tempDev.de(1)} °C) begrenzt die Tagesform – Oura gewichtet das ${if (up) "stärker" else "schwächer"}.")
            if (t.hourHr.any { it > 0 }) add("Für Puls und Erholung rechnet die App auch mit den Werten der Uhr vom Vortag, Oura nur mit dem Ring.")
        } else {
            val nap = Daily.napTotal(d, k)
            if (nap >= 10 && up) add("Tagschlaf (${nap.roundToInt()} Min.) zählt bei der App mit, bei Oura nicht.")
            if ((t.sleepSrc ?: "").contains("+")) add("Die App mittelt den Schlaf von ${t.sleepSrc} – Oura sieht nur den Ring.")
            add("Schlafphasen kommen über Health Connect etwas gröber an als in Ouras App.")
        }
        // Faktor für Faktor: wo rechnet die App anders als Oura?
        val parts = Scores.compute(d, k).let { if (form) it.formParts else it.sleepParts }
        parts.mapNotNull { c -> Model.MAP[c.name]?.let { ok -> t.oContrib[ok]?.let { o -> Triple(c.name, c.score, o) } } }
            .filter { kotlin.math.abs(it.second - it.third) >= 12 }.sortedByDescending { kotlin.math.abs(it.second - it.third) }.take(3)
            .forEach { (n, a, o) -> add("$n: App $a, Oura $o Punkte.") }
        val m = d.settings.models[if (form) "form" else "sleep"]
        if (m == null && calN < 14) add("Die Angleichung an Ouras Skala lernt noch ($calN von 14 Tagen).")
        if (size == 0) add("Die App rechnet mit Ring und Uhr, Oura nur mit dem Ring – daraus entstehen kleine Unterschiede.")
    }
    val model = d.settings.models[if (form) "form" else "sleep"]
    Column(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(14.dp)).background(p.text.copy(alpha = 0.06f)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        T(if (kotlin.math.abs(diff) < 3) "App $own · Oura $oura" else "App $own · Oura $oura – warum ${if (up) "höher" else "tiefer"}?", 13, FontWeight.SemiBold)
        reasons.forEach { T("• $it", 13, color = p.muted) }
        // Gelernte Rechnung offenlegen
        if (model != null) {
            Spacer(Modifier.height(4.dp))
            T("Gelernte Rechnung aus ${model.n} Tagen: Abweichung zu Oura im Mittel ${model.maeOld.roundToInt()} → ${model.maeNew.roundToInt()} Punkte.", 12, color = p.muted)
            val sum = model.beta.values.sum().coerceAtLeast(1e-6)
            T("Gewichtung: " + model.beta.entries.sortedByDescending { it.value }.take(5).joinToString(" · ") { "${it.key} ${(it.value / sum * 100).roundToInt()} %" }, 12, color = p.muted)
        } else T("Gelernte Rechnung: noch nicht aktiv – sie braucht mindestens 21 Tage mit Oura-Wert und muss Oura auf neuen Tagen besser treffen als die bisherige.", 12, color = p.muted)
    }
}

/** Körpertemperatur von Hand eintragen (z. B. Ouras „+0,7 °C“) – zählt wie ein weiteres Gerät. */
@Composable
fun TempEntry(vm: MainVm, d: AppData) {
    val p = LocalPal.current
    val k = today(); val t = d.day(k)
    var open by remember { mutableStateOf(false) }
    var v by remember(t.tempManual) { mutableStateOf(t.tempManual ?: 0.0) }
    Row(Modifier.fillMaxWidth().padding(top = 6.dp).clickable { open = !open }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        T(t.tempManual?.let { "Temperatur eingetragen: ${if (it >= 0) "+" else ""}${it.de(1)} °C" } ?: "Körpertemperatur eintragen", 13, color = p.muted, modifier = Modifier.weight(1f))
        T(if (open) "×" else "✎", 14, color = p.muted)
    }
    if (open) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        T("Abweichung von deinem Normalwert, z. B. aus Oura", 12, color = p.muted)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlineButton("−", Modifier.width(56.dp)) { v = ((v - 0.1) * 10).roundToInt() / 10.0 }
            T("${if (v >= 0) "+" else ""}${v.de(1)} °C", 22, FontWeight.SemiBold, modifier = Modifier.weight(1f), align = androidx.compose.ui.text.style.TextAlign.Center)
            OutlineButton("+", Modifier.width(56.dp)) { v = ((v + 0.1) * 10).roundToInt() / 10.0 }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton("Sichern", Modifier.weight(1f)) {
                val nv = v.coerceIn(-3.0, 3.0)
                vm.update { a -> val x = a.day(k)
                    val upd = x.copy(tempManual = nv, tempDev = listOfNotNull(x.tempDevice, x.tempDevOura, nv).average())
                    Scores.recomputeRecent(a.copy(days = a.days + (k to upd)), 1) }
                vm.toast = "Temperatur gesichert – Tagesform neu berechnet"; open = false
            }
            if (t.tempManual != null) OutlineButton("Löschen", Modifier.weight(1f)) {
                vm.update { a -> val x = a.day(k); Scores.recomputeRecent(a.copy(days = a.days + (k to x.copy(tempManual = null, tempDev = listOfNotNull(x.tempDevice, x.tempDevOura).takeIf { it.isNotEmpty() }?.average()))), 1) }
                open = false
            }
        }
    }
}

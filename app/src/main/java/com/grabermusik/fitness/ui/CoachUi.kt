package com.grabermusik.fitness.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.grabermusik.fitness.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

/** Rechnet Aufwendiges im Hintergrund, damit die Seite sofort erscheint. */
@Composable
fun <T> rememberAsync(key: Any?, block: () -> T): T? = produceState<T?>(null, key) { value = withContext(Dispatchers.Default) { try { block() } catch (e: Exception) { null } } }.value

/** Der Coach auf der Startseite: ein Satz zur Lage, eine Handlung. Laut nur, wenn es etwas zu tun gibt. */
@Composable
fun CoachBriefCard(vm: MainVm, d: AppData, nav: Nav) {
    val p = LocalPal.current
    val b = rememberAsync(d) { Coach.briefing(d) } ?: return
    val col = when (b.level) { 2 -> p.warn; 1 -> p.accent; else -> null }
    CardBox(pad = 16.dp, border = col, onClick = { vm.coachOpen = true }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            T("✦ Coach · ${b.kicker}", 12, FontWeight.SemiBold, if (b.level == 2) p.warn else p.accentText, Modifier.weight(1f))
            Lbl("Fragen ›")
        }
        Spacer(Modifier.height(4.dp))
        T(b.title, if (b.level > 0) 18 else 16, FontWeight.Bold)
        T(b.text, 14)
        if (b.action != null && b.route != null) { Spacer(Modifier.height(10.dp)); if (b.level > 0) BigButton(b.action) { nav.go(b.route) } else OutlineButton(b.action) { nav.go(b.route) } }
    }
}

/** Schwebender Coach-Knopf auf allen Hauptseiten; leuchtet, wenn es etwas zu tun gibt. */
@Composable
fun CoachBubble(vm: MainVm, d: AppData, modifier: Modifier = Modifier) {
    val p = LocalPal.current
    val b = rememberAsync(d) { Coach.briefing(d) }
    val lvl = b?.level ?: 0
    Box(modifier.size(56.dp).clip(CircleShape).background(if (lvl == 2) p.warn else if (lvl == 1) p.accent else p.card)
        .then(if (lvl == 0) Modifier.border(1.dp, p.line, CircleShape) else Modifier).clickable { vm.coachOpen = true }, contentAlignment = Alignment.Center) {
        T("✦", 22, FontWeight.Bold, if (lvl == 0) p.accentText else p.onAccent)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoachSheet(vm: MainVm, d: AppData, nav: Nav, act: Actions) {
    val p = LocalPal.current
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val close = { vm.coachOpen = false }
    var q by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf<Pair<String, String>?>(null) }
    fun ask(text: String) { if (text.isNotBlank()) { answer = text to Ask.answer(text, d); q = "" } }
    ModalBottomSheet(onDismissRequest = close, sheetState = state, containerColor = p.bg) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            T("Coach", 26, FontWeight.Bold)
            val b = rememberAsync(d) { Coach.briefing(d) }
            b?.let {
                CardBox(pad = 16.dp, border = when (it.level) { 2 -> p.warn; 1 -> p.accent; else -> null }) {
                    Lbl(it.kicker, if (it.level == 2) p.warn else p.accentText)
                    T(it.title, 18, FontWeight.Bold); T(it.text, 14)
                    if (it.action != null && it.route != null) { Spacer(Modifier.height(10.dp)); BigButton(it.action) { close(); nav.go(it.route) } }
                }
            }
            // Fragen direkt hier
            Field("Frag deine Daten …", q, { q = it })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlineButton("🎤 Sprechen", Modifier.weight(1f)) { act.speak { said -> ask(said) } }
                BigButton("Fragen", Modifier.weight(1f), enabled = q.isNotBlank()) { ask(q) }
            }
            answer?.let { (a, t) -> CardBox(pad = 14.dp) { Lbl(a); Spacer(Modifier.height(4.dp)); T(t, 14) } }
            if (answer == null) Pills(listOf("Warum ist meine Tagesform so?", "Wie war meine Woche?", "Bin ich überlastet?", "Was beeinflusst meinen Schlaf?"), { false }) { ask(it) }
            val recs = rememberAsync(d) { Coach.recommendations(d) }.orEmpty().filter { it.title != b?.title }
            if (recs.isNotEmpty()) { Lbl("Weitere Empfehlungen"); recs.take(4).forEach { r -> RecRow(vm, d, r, Nav({ close(); nav.go(it) }, nav.back, nav.tab)) } }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlineButton("Was ich gelernt habe", Modifier.weight(1f)) { close(); nav.go("coach") }
                OutlineButton("Wochenrückblick", Modifier.weight(1f)) { close(); nav.go("woche") }
            }
        }
    }
}

// ================= Überblick in Kacheln
class Tile(val id: String, val title: String, val value: String, val sub: String, val route: String, val warn: Boolean = false)

fun overviewTiles(d: AppData): List<Tile> {
    val out = mutableListOf<Tile>()
    val t = d.day(today())
    Rhythm.expectedNow(d)?.let { e -> val diff = (t.steps ?: 0) - e
        out += Tile("rhythmus", "Tagesrhythmus", (if (diff >= 0) "+" else "−") + abs(diff).roundToInt().de(), if (diff >= 0) "vor deinem üblichen Stand" else "hinter deinem üblichen Stand", "rhythmus", diff < -1500) }
    Insights.stress(d).let { s -> if (s.stressMin != null) out += Tile("stress", "Stress", "${s.stressMin.roundToInt()} min", s.dayText.substringBefore(" –"), "stress", s.stressMin > 90 && s.stressMin > (s.recoveryMin ?: 0.0)) }
    Insights.bedtime(d)?.let { b -> out += Tile("schlaf", "Schlafenszeit", Insights.clock(b.from), "bis ${Insights.clock(b.to)} einschlafen", "schlaf") }
    Insights.strain(t.trimp)?.let { s -> val tg = Insights.strainTarget(t.form); out += Tile("belastung", "Belastung", s.de(1), "Ziel ${tg.low.roundToInt()}–${tg.high.roundToInt()}", "belastung", s > tg.high + 2) }
    currentWeight(d)?.let { w -> val tr = Coach.weightTrend(d); out += Tile("gewicht", "Gewicht", "${w.de(1)} kg", tr?.let { "${if (it.perWeek >= 0) "+" else "−"}${abs(it.perWeek).de(2)} kg pro Woche" } ?: "Körperwerte", "koerper") }
    Heart.compute(d)?.let { h -> out += Tile("herz", "Herz", "${h.score}", h.label, "herz", h.score < 50) }
    Insights.bioAge(d)?.let { b -> out += Tile("bioalter", "Biologisches Alter", b.age.de(1), "${if (b.age <= b.real) "−" else "+"}${abs(b.age - b.real).de(1)} Jahre zu deinem Alter", "bioalter", b.age > b.real + 2) }
    val bp = (0L..30L).firstNotNullOfOrNull { n -> d.day(dateMinus(today(), n)).let { x -> x.bpSys?.let { it to x.bpDia } } } ?: d.labs.filter { it.key == "Blutdruck" }.maxByOrNull { it.date }?.let { it.value to it.value2 }
    if (bp != null) out += Tile("labor", "Blutdruck", "${bp.first.roundToInt()}/${bp.second?.roundToInt() ?: "–"}", "Laborwerte", "labor", bp.first >= 140)
    else if (d.labs.isNotEmpty()) out += Tile("labor", "Laborwerte", "${d.labs.map { it.key }.distinct().size}", "Werte eingetragen", "labor")
    val st = Badges.streaks(d).maxByOrNull { it.days }
    if (st != null && st.days >= 2) out += Tile("serie", "Serie", "🔥 ${st.days}", st.name, "abzeichen")
    return out
}

@Composable
fun TileGrid(d: AppData, nav: Nav, hidden: List<String>, cols: Int = 2) {
    val p = LocalPal.current
    val tiles = rememberAsync(d) { overviewTiles(d) }.orEmpty().filter { it.id !in hidden }
    if (tiles.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        tiles.chunked(cols).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { t ->
                    CardBox(Modifier.weight(1f), onClick = { nav.go(t.route) }, pad = 14.dp, border = if (t.warn) p.warn else null) {
                        Lbl(t.title)
                        T(t.value, 22, FontWeight.Bold, if (t.warn) p.warn else p.text, maxLines = 1)
                        Lbl(t.sub)
                    }
                }
                repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

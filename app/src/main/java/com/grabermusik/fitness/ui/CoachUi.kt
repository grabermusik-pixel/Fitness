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
import androidx.compose.ui.platform.LocalContext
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
            // Fokus: worauf der Coach achten soll
            Lbl("Mein Fokus")
            Pills(Coach.FOCUS.keys.toList(), { it == d.settings.coachFocus }) { f -> vm.update { x -> x.copy(settings = x.settings.copy(coachFocus = if (x.settings.coachFocus == f) "" else f)) } }
            val fac = rememberAsync(d) { Coach.factors(d) }.orEmpty()
            if (fac.isNotEmpty()) CardBox(pad = 14.dp) {
                fac.filter { it.good }.take(3).let { g -> if (g.isNotEmpty()) { Lbl("Hilft dir heute", p.accentText); g.forEach { T("▲ ${it.name} · ${it.text}", 13) } } }
                fac.filter { !it.good }.take(3).let { g -> if (g.isNotEmpty()) { Spacer(Modifier.height(6.dp)); Lbl("Bremst dich heute", p.warn); g.forEach { T("▼ ${it.name} · ${it.text}", 13) } } }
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
        .sortedBy { t -> d.settings.cardOrder.indexOf(t.id).let { if (it < 0) 1000 else it } }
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

// ================= Energie-Konto: Verlauf über den Tag
@Composable
fun EnergyBankCard(d: AppData) {
    val p = LocalPal.current; val open = LocalOpen.current
    val t = d.day(today())
    val bank = rememberAsync(d) { val r = Scores.compute(d, today()); r.energyParts.firstOrNull { it.name == "Start am Morgen" }?.let { Insights.energyBank(t, it.score.toDouble(), true) } } ?: return
    val pts = bank.curve.filterNotNull()
    if (pts.size < 2) return
    CardBox(pad = 16.dp, onClick = { open("Energie") }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Lbl("Energie-Konto"); T("${bank.now.roundToInt()} %", 22, FontWeight.Bold, p.warn) }
            Lbl("Start ${bank.start.roundToInt()} % ›")
        }
        Spark(pts, p.warn, Modifier.fillMaxWidth().height(56.dp))
        val big = listOf("Belastung" to bank.load, "Stress" to bank.stress, "Wachzeit" to bank.base).maxByOrNull { it.second }!!
        Lbl("Größter Verbrauch: ${big.first} (−${big.second.roundToInt()})" + (if (bank.rec + bank.nap >= 1) " · zurückgeholt +${(bank.rec + bank.nap).roundToInt()}" else ""))
    }
}

// ================= Tagesplan des Coachs
@Composable
fun DayPlanCard(d: AppData, nav: Nav) {
    val p = LocalPal.current
    val plan = rememberAsync(d) { Coach.dayPlan(d) }.orEmpty()
    if (plan.isEmpty()) return
    val now = java.time.LocalTime.now().let { it.hour + it.minute / 60.0 }
    val next = plan.firstOrNull { it.hour >= now - 0.5 }
    CardBox(pad = 16.dp) {
        Lbl("Dein Tag mit dem Coach" + if (d.settings.coachFocus.isNotEmpty()) " · Fokus: ${d.settings.coachFocus}" else "")
        Spacer(Modifier.height(6.dp))
        plan.forEach { it2 ->
            val past = it2.hour < now - 0.5; val isNext = it2 === next
            Row(Modifier.fillMaxWidth().then(if (it2.route != null) Modifier.clickable { nav.go(it2.route) } else Modifier).padding(vertical = 5.dp)) {
                T(Insights.clock(it2.hour), 13, FontWeight.SemiBold, if (isNext) p.accentText else p.muted, Modifier.width(52.dp))
                Column(Modifier.weight(1f)) {
                    T(it2.title, 14, if (isNext) FontWeight.Bold else FontWeight.Normal, if (past) p.muted else p.text)
                    if (isNext) T(it2.text, 13, color = p.muted)
                }
            }
        }
    }
}

// ================= Tagschlaf: erkannte Phase bestätigen oder von Hand eintragen
@Composable
fun NapAskCard(vm: MainVm, d: AppData) {
    val p = LocalPal.current
    val k = today(); val t = d.day(k)
    val g = t.napGuess
    if (g != null && d.napOk[k] == null) {
        CardBox(pad = 16.dp, border = p.accent) {
            Lbl("✦ Coach · Nachfrage", p.accentText)
            T("Hast du $g geschlafen?", 17, FontWeight.SemiBold)
            Lbl("Dein Puls war in dieser Zeit so ruhig wie im Schlaf. Oura zählt Tagschlaf mit, gibt ihn aber nicht an andere Apps weiter. Bestätigst du, rechne ich ${hm(t.napGuessMin ?: 0.0)} Std. dazu.")
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton("Ja, zählen", Modifier.weight(1f)) { vm.update { x -> x.copy(napOk = x.napOk + (k to true)) } }
                OutlineButton("Nein", Modifier.weight(1f)) { vm.update { x -> x.copy(napOk = x.napOk + (k to false)) } }
            }
        }
    } else NapManualCard(vm, d, compact = true)
}

/** Mittagsschlaf von Hand nachtragen. */
@Composable
fun NapManualCard(vm: MainVm, d: AppData, compact: Boolean = false) {
    val p = LocalPal.current; val ctx = LocalContext.current
    var open by remember { mutableStateOf(!compact) }
    var dayIdx by remember { mutableStateOf(1) }   // 0 = heute, 1 = gestern
    var from by remember { mutableStateOf(14 * 60) }
    var to by remember { mutableStateOf(15 * 60) }
    fun fmt(m: Int) = "%d:%02d".format(m / 60, m % 60)
    fun pick(start: Int, set: (Int) -> Unit) = android.app.TimePickerDialog(ctx, { _, h, mi -> set(h * 60 + mi) }, start / 60, start % 60, true).show()
    val entries = d.manualNaps.filterKeys { it >= dateMinus(today(), 2) }.flatMap { (k, l) -> l.map { k to it } }
    if (compact && !open) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { open = true }.padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Lbl("☾ Mittagsschlaf nachtragen ›", p.muted)
            entries.forEach { (k, e) -> Spacer(Modifier.width(8.dp)); Lbl("$e ✓", p.accentText) }
        }
        return
    }
    CardBox(pad = 16.dp) {
        T("Mittagsschlaf eintragen", 17, FontWeight.SemiBold)
        Lbl("Für Schlaf, den Oura nicht an andere Apps weitergibt. Endet er nach 18 Uhr, zählt er wie bei Oura zum nächsten Tag.")
        Spacer(Modifier.height(8.dp))
        Pills(listOf("Gestern", "Heute"), { it == (if (dayIdx == 1) "Gestern" else "Heute") }) { dayIdx = if (it == "Gestern") 1 else 0 }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlineButton("Von ${fmt(from)}", Modifier.weight(1f)) { pick(from) { from = it } }
            OutlineButton("Bis ${fmt(to)}", Modifier.weight(1f)) { pick(to) { to = it } }
        }
        Spacer(Modifier.height(8.dp))
        BigButton("Speichern · ${hm(((to - from + 1440) % 1440).toDouble())} Std.", Modifier.fillMaxWidth()) {
            val target = NapEntry.targetDay(java.time.LocalDate.now().minusDays(dayIdx.toLong()), to)
            vm.update { x -> x.copy(manualNaps = x.manualNaps + (target to (x.manualNaps[target].orEmpty() + "${fmt(from)}–${fmt(to)}"))) }
            if (compact) open = false
        }
        entries.forEach { (k, e) ->
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Lbl("$e · zählt zu ${if (k == today()) "heute" else java.time.LocalDate.parse(k).let { "%02d.%02d.".format(it.dayOfMonth, it.monthValue) }}", modifier = Modifier.weight(1f))
                Lbl("Löschen", p.warn, modifier = Modifier.clickable { vm.update { x -> x.copy(manualNaps = (x.manualNaps + (k to (x.manualNaps[k].orEmpty() - e))).filterValues { it.isNotEmpty() }) } })
            }
        }
        if (compact) { Spacer(Modifier.height(4.dp)); Lbl("Schließen", p.muted, modifier = Modifier.clickable { open = false }) }
    }
}

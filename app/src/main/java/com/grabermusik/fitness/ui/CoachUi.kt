package com.grabermusik.fitness.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
    // Wie der Coach-Knopf in der Leiste: dunkel, ein farbiger Ring zeigt, ob der Coach etwas Dringendes hat
    val ring = when (lvl) { 2 -> Color(0xFFE9967A); 1 -> Color(0xFFE2D58A); else -> Color.White.copy(alpha = 0.12f) }
    Box(modifier.size(60.dp).clip(CircleShape).background(Color(0xF22A2A2C)).border(if (lvl > 0) 2.dp else 1.dp, ring, CircleShape).clickable { vm.coachOpen = true }, contentAlignment = Alignment.Center) {
        GlyphIcon(Glyph.SPARK, Color.White, 20.dp)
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
    val b = rememberAsync(d) { Coach.briefing(d) }
    val lvl = b?.level ?: 0
    val tone = when (lvl) { 2 -> Color(0xFFE9967A); 1 -> Color(0xFFE2D58A); else -> Color(0xFF6CCFAE) }
    ModalBottomSheet(onDismissRequest = close, sheetState = state, containerColor = p.bg, dragHandle = null) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            // Kopf mit weichem Farbverlauf wie auf den Reitern
            Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(tone.copy(alpha = 0.35f), p.bg)))) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 22.dp).padding(top = 14.dp, bottom = 8.dp)) {
                    Box(Modifier.fillMaxWidth()) {
                        Box(Modifier.align(Alignment.TopCenter).width(40.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(p.text.copy(alpha = 0.3f)))
                        T("✕", 20, color = p.text.copy(alpha = 0.7f), modifier = Modifier.align(Alignment.TopEnd).clip(CircleShape).clickable { close() }.padding(6.dp))
                    }
                    Spacer(Modifier.height(18.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(44.dp).clip(CircleShape).background(p.text.copy(alpha = 0.1f)), contentAlignment = Alignment.Center) { GlyphIcon(Glyph.SPARK, p.text, 20.dp) }
                        Spacer(Modifier.width(12.dp)); T("Coach", 17)
                        Spacer(Modifier.weight(1f)); b?.let { T(it.kicker.uppercase(), 12, FontWeight.SemiBold, tone) }
                    }
                    Spacer(Modifier.height(26.dp))
                    b?.let {
                        Headline(it.title, 34); Spacer(Modifier.height(8.dp))
                        T(it.text, 16, color = p.text.copy(alpha = 0.85f), lh = 1.45f)
                        if (it.action != null && it.route != null) { Spacer(Modifier.height(16.dp))
                            Box(Modifier.clip(RoundedCornerShape(26.dp)).background(p.text.copy(alpha = 0.12f)).clickable { close(); nav.go(it.route) }.padding(horizontal = 24.dp, vertical = 13.dp)) { T(it.action, 15, FontWeight.SemiBold) } }
                    } ?: Headline("Einen Moment …", 30)
                }
            }
            Column(Modifier.padding(horizontal = 14.dp)) {
                // Fokus
                Section(Glyph.FLAG, "Mein Fokus")
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Coach.FOCUS.keys.forEach { f -> val on = f == d.settings.coachFocus
                        Box(Modifier.clip(RoundedCornerShape(20.dp)).background(if (on) p.text else p.card).clickable { vm.update { x -> x.copy(settings = x.settings.copy(coachFocus = if (x.settings.coachFocus == f) "" else f)) } }
                            .padding(horizontal = 16.dp, vertical = 10.dp)) { T(f, 14, if (on) FontWeight.SemiBold else FontWeight.Normal, if (on) p.bg else p.text) } }
                }
                // Was hilft und was bremst
                val fac = rememberAsync(d) { Coach.factors(d) }.orEmpty()
                if (fac.isNotEmpty()) {
                    Section(Glyph.SPROUT, "Heute")
                    val good = fac.filter { it.good }.take(3); val bad = fac.filter { !it.good }.take(3)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        listOf(Triple("Hilft dir", good, Color(0xFF6CCFAE)), Triple("Bremst dich", bad, Color(0xFFE9967A))).forEach { (title, list, c) ->
                            Column(Modifier.weight(1f).heightIn(min = 150.dp).clip(RoundedCornerShape(28.dp)).background(p.card).background(Brush.radialGradient(listOf(c.copy(alpha = 0.10f), Color.Transparent), radius = 420f)).padding(18.dp)) {
                                T(title, 15, color = c); Spacer(Modifier.height(8.dp))
                                if (list.isEmpty()) T("Nichts Auffälliges", 14, color = p.muted)
                                list.forEach { T(it.name, 15); T(it.text, 12, color = p.text.copy(alpha = 0.6f), modifier = Modifier.padding(bottom = 8.dp)) }
                            }
                        }
                    }
                }
                // Fragen
                Section(Glyph.SPARK, "Frag deine Daten")
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(p.card).padding(16.dp)) {
                    Field("Zum Beispiel: Warum habe ich schlecht geschlafen?", q, { q = it })
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).border(1.dp, p.line2, RoundedCornerShape(24.dp)).clickable { act.speak { said -> ask(said) } }.padding(vertical = 13.dp), contentAlignment = Alignment.Center) { T("Sprechen", 15, FontWeight.SemiBold) }
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(if (q.isNotBlank()) p.text else p.line).clickable(enabled = q.isNotBlank()) { ask(q) }.padding(vertical = 13.dp), contentAlignment = Alignment.Center) { T("Fragen", 15, FontWeight.SemiBold, if (q.isNotBlank()) p.bg else p.muted) }
                    }
                    answer?.let { (a, t) -> Spacer(Modifier.height(14.dp)); T(a, 13, color = p.muted); Spacer(Modifier.height(4.dp)); T(t, 16, lh = 1.45f) }
                }
                if (answer == null) Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 10.dp, start = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Warum ist meine Tagesform so?", "Wie war meine Woche?", "Bin ich überlastet?", "Was beeinflusst meinen Schlaf?").forEach { s ->
                        Box(Modifier.clip(RoundedCornerShape(20.dp)).background(p.card).clickable { ask(s) }.padding(horizontal = 14.dp, vertical = 10.dp)) { T(s, 14) } }
                }
                val recs = rememberAsync(d) { Coach.recommendations(d) }.orEmpty().filter { it.title != b?.title }
                if (recs.isNotEmpty()) { Section(Glyph.SUN, "Empfehlungen"); recs.take(4).forEach { r -> RecRow(vm, d, r, Nav({ close(); nav.go(it) }, nav.back, nav.tab)) } }
                Section(Glyph.TREE, "Mehr vom Coach")
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    listOf(Triple("Was ich gelernt habe", "Einflüsse und Vorhersage", "coach"), Triple("Wochenrückblick", "Die letzten 7 Tage", "woche")).forEach { (t1, t2, r) ->
                        Column(Modifier.weight(1f).height(130.dp).clip(RoundedCornerShape(28.dp)).background(p.card).clickable { close(); nav.go(r) }.padding(18.dp)) {
                            T(t1, 16); Spacer(Modifier.weight(1f)); T(t2, 13, color = p.text.copy(alpha = 0.6f)) }
                    }
                }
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
    Insights.bedtime(d)?.let { b -> out += Tile("schlaf", "Schlafenszeit", Insights.clock(b.from), "bis ${Insights.clock(b.to)} einschlafen", "schlaf") }
    currentWeight(d)?.let { w -> val tr = Coach.weightTrend(d); out += Tile("gewicht", "Gewicht", "${w.de(1)} kg", tr?.let { "${if (it.perWeek >= 0) "+" else "−"}${abs(it.perWeek).de(2)} kg pro Woche" } ?: "Körperwerte", "koerper") }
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
    val bank = rememberAsync(d) { val r = Scores.compute(d, today()); r.energyParts.firstOrNull { it.name == "Start am Morgen" }?.let { val ni = Daily.napInfo(d, today()); Insights.energyBank(t, it.score.toDouble(), true, ni.first, ni.second) } } ?: return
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
    val g = t.napGuess?.takeIf { (t.napMin ?: 0.0) < 10 && (t.oNapMin ?: 0.0) < 10 }
    if (g != null && d.napOk[k] == null) {
        CardBox(pad = 16.dp, border = p.accent) {
            Lbl("✦ Coach · Nachfrage", p.accentText)
            T("Hast du $g geschlafen?", 17, FontWeight.SemiBold)
            Lbl("Dein Puls war in dieser Zeit so ruhig wie im Schlaf. Oura zählt Tagschlaf mit, gibt ihn aber nicht an andere Apps weiter. Bestätigst du, rechne ich ${hm(t.napGuessMin ?: 0.0)} Std. dazu.")
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton("Ja, zählen", Modifier.weight(1f)) { vm.update { x -> x.copy(napOk = x.napOk + (k to true)) } }
                OutlineButton("Anpassen", Modifier.weight(1f)) { vm.napAsk = k }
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


/** Eingabefenster zum erkannten Tagschlaf: vorgeschlagene Zeit übernehmen, anpassen, ablehnen oder abbrechen. */
@Composable
fun NapConfirmDialog(vm: MainVm, d: AppData, k: String, close: () -> Unit) {
    val ctx = LocalContext.current
    val t = d.day(k)
    // letzte noch nicht bestätigte Phase, z. B. „13:05–14:00“
    val guess = t.napGuess?.split(",")?.map { it.trim() }?.lastOrNull { it.contains('–') }
    fun parse(s: String?): Int? = s?.trim()?.split(":")?.let { p -> if (p.size == 2) (p[0].toIntOrNull() ?: return null) * 60 + (p[1].toIntOrNull() ?: return null) else null }
    val g0 = parse(guess?.substringBefore('–')); val g1 = parse(guess?.substringAfter('–'))
    var from by remember(k) { mutableStateOf(g0 ?: 14 * 60) }
    var to by remember(k) { mutableStateOf(g1 ?: 15 * 60) }
    fun fmt(m: Int) = "%d:%02d".format(m / 60, m % 60)
    fun pick(start: Int, set: (Int) -> Unit) = android.app.TimePickerDialog(ctx, { _, h, mi -> set(h * 60 + mi) }, start / 60, start % 60, true).show()
    fun done() { CoachReplyReceiver.answer(ctx, 4902, null, null); close() }
    val dur = ((to - from + 1440) % 1440).toDouble()
    androidx.compose.material3.AlertDialog(
        onDismissRequest = close,
        title = { androidx.compose.material3.Text(if (guess != null) "Hast du geschlafen?" else "Mittagsschlaf eintragen") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                androidx.compose.material3.Text(if (guess != null) "Dein Puls war von $guess so ruhig wie im Schlaf. Stimmt die Zeit? Tippe auf eine Uhrzeit, um sie zu ändern." else "Trage ein, wann du geschlafen hast.")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlineButton("Von ${fmt(from)}", Modifier.weight(1f)) { pick(from) { from = it } }
                    OutlineButton("Bis ${fmt(to)}", Modifier.weight(1f)) { pick(to) { to = it } }
                }
                androidx.compose.material3.Text("Dauer: ${hm(dur)} Std.")
                if (guess != null) androidx.compose.material3.TextButton(onClick = { vm.update { x -> x.copy(napOk = x.napOk + (k to false)) }; done() }) {
                    androidx.compose.material3.Text("Ich habe nicht geschlafen")
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(enabled = dur in 5.0..720.0, onClick = {
                if (guess != null && from == g0 && to == g1) vm.update { x -> x.copy(napOk = x.napOk + (k to true)) }
                else {
                    // angepasste Zeit: als eigener Eintrag, der Vorschlag zählt dann nicht zusätzlich
                    val target = NapEntry.targetDay(java.time.LocalDate.parse(k), to)
                    vm.update { x -> x.copy(manualNaps = x.manualNaps + (target to (x.manualNaps[target].orEmpty() + "${fmt(from)}–${fmt(to)}")),
                        napOk = if (guess != null) x.napOk + (k to false) else x.napOk) }
                }
                vm.toast = "Tagschlaf ${fmt(from)}–${fmt(to)} gespeichert"
                done()
            }) { androidx.compose.material3.Text("Bestätigen") }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = close) { androidx.compose.material3.Text("Abbrechen") } }
    )
}

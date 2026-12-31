package com.grabermusik.fitness.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.grabermusik.fitness.*
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

data class GoalVal(val name: String, val have: Double, val goal: Double, val text: String, val source: String) { val frac get() = if (goal <= 0) 0.0 else have / goal }

fun goalVals(d: AppData, date: String): List<GoalVal> {
    val t = d.day(date); val g = d.settings.goals; val e = Eff(d.settings, d)
    val restDay = LocalDate.parse(date).dayOfWeek.value == d.settings.restDay
    fun gg(k: String) = Daily.goal(d, k, date)
    val all = listOf(
        GoalVal("Schritte", (t.steps ?: 0).toDouble(), gg("Schritte"), "${(t.steps ?: 0).de()} / ${gg("Schritte").roundToInt().de()}", "Pixel Watch"),
        GoalVal("Aktive Kalorien", t.activeKcal ?: 0.0, gg("Aktive Kalorien"), "${(t.activeKcal ?: 0.0).roundToInt().de()} / ${gg("Aktive Kalorien").roundToInt().de()} kcal", "Pixel Watch"),
        GoalVal("Aktive Minuten", t.activeMin ?: 0.0, gg("Aktive Minuten"), "${(t.activeMin ?: 0.0).roundToInt()} / ${gg("Aktive Minuten").roundToInt()} min", "Trainings"),
        GoalVal("Etagen", t.floors ?: 0.0, gg("Etagen"), "${(t.floors ?: 0.0).roundToInt()} / ${gg("Etagen").roundToInt()}", "Pixel Watch"),
        GoalVal("Distanz", (t.distanceM ?: 0.0) / 1000, gg("Distanz"), "${((t.distanceM ?: 0.0) / 1000).de(1)} / ${gg("Distanz").de(1)} km", "Pixel Watch"),
        // Schlafziel zählt den Tagschlaf mit, wie Gesamtschlaf im Schlafwert
        ((e.sleep(t) ?: 0.0) + Daily.napTotal(d, date)).let { sl -> GoalVal("Schlaf", sl, gg("Schlaf"), "${hm(sl)} / ${hm(gg("Schlaf"))} Std.", t.sleepSrc ?: "Oura Ring") },
    )
    return all
}

fun dateText(carry: Boolean = false): String = LocalDate.now().minusDays(if (carry) 1 else 0).format(DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMANY)) + if (carry) " · läuft weiter" else ""
fun verdict(f: Int?): String = when { f == null -> "Noch keine Daten"; f >= 85 -> "Optimal erholt"; f >= 70 -> "Gut erholt"; else -> "Schone dich heute" }

@Composable
fun SyncLine(vm: MainVm, d: AppData) {
    val p = LocalPal.current
    val ago = if (d.lastSync == 0L) "noch nie" else { val m = ((System.currentTimeMillis() - d.lastSync) / 60000).toInt(); if (m < 1) "gerade eben" else if (m < 60) "vor $m Min." else "vor ${m / 60} Std." }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { vm.sync() }.heightIn(min = 32.dp)) {
        Box(Modifier.size(8.dp).clip(RoundedCornerShape(4.dp)).background(if (d.lastError == null) p.accent else p.warn))
        Spacer(Modifier.width(8.dp))
        Lbl(if (vm.syncing) "Wird abgeglichen …" else "Abgleich $ago" + (d.lastError?.let { " · ${readableError(it)}" } ?: ""))
    }
}

@Composable
fun WeekFormCard(d: AppData, nav: Nav) {
    val p = LocalPal.current
    val days = (6L downTo 0L).map { dateMinus(today(), it) }
    if (days.none { d.days[it]?.form != null }) return
    CardBox(onClick = { nav.go("analyse") }) {
        Lbl("Tagesform · letzte 7 Tage")
        Spacer(Modifier.height(10.dp))
        Bars(days.map { d.days[it]?.form?.toDouble() }, days.map { LocalDate.parse(it).dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Locale.GERMANY).take(2) }, p.accent, height = 120.dp)
    }
}

@Composable
fun FormScreen(d: AppData, nav: Nav) {
    val p = LocalPal.current
    var tab by remember { mutableStateOf("Tagesform") }
    val r = Scores.compute(d, today())
    val t = d.day(today())
    Page {
        BackRow("Gesundheit", nav.back)
        H1("Tagesform")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(Triple("Tagesform", r.form, p.accent), Triple("Schlaf", r.sleep, p.blue), Triple("Energie", r.energy, p.warn)).forEach { (l, v, c) ->
                CardBox(Modifier.weight(1f), onClick = { tab = l }, pad = 10.dp, border = if (tab == l) p.accent else null) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { Ring((v ?: 0) / 100f, c, 84.dp, 8.dp) { T(v?.toString() ?: "–", 24, FontWeight.Bold) } }
                    Spacer(Modifier.height(6.dp)); T(l, 13, FontWeight.SemiBold, modifier = Modifier.align(Alignment.CenterHorizontally))
                }
            }
        }
        val parts = when (tab) { "Tagesform" -> r.formParts; "Schlaf" -> r.sleepParts; else -> r.energyParts }
        // Was am meisten Punkte kostet, hängt auch davon ab, wie stark der Baustein zählt
        val worst = parts.filter { it.weight > 0 && it.score < 85 }.maxByOrNull { (100 - it.score) * it.weight }
        T(when (tab) {
            "Tagesform" -> verdict(r.form) + (worst?.let { ". Am meisten kostet: ${it.name}." } ?: "")
            "Schlaf" -> (if ((r.sleep ?: 0) >= 85) "Sehr guter Schlaf" else if ((r.sleep ?: 0) >= 70) "Guter Schlaf" else "Unruhige oder kurze Nacht") + (worst?.let { ". Am meisten kostet: ${it.name}." } ?: "")
            else -> if ((r.energy ?: 0) >= 60) "Noch genug Energie für heute." else "Der Tank wird leer. Plane Ruhe ein."
        }, 14)
        CardBox(pad = 14.dp) {
            if (parts.isEmpty()) Lbl("Noch keine Daten für heute.")
            parts.forEachIndexed { i, c ->
                Row(verticalAlignment = Alignment.Bottom) {
                    T(c.name, 14, FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Lbl(c.value)
                }
                Spacer(Modifier.height(6.dp))
                Bar(if (tab == "Energie") c.score / 100f else c.score / 100f, if (tab == "Energie" && i > 0) p.warn else if (c.score >= 85) p.accent else if (c.score >= 70) p.blue else p.warn, 5.dp)
                if (i < parts.size - 1) Spacer(Modifier.height(10.dp))
            }
        }
        if (t.ouraReadiness != null || t.ouraSleep != null) CardBox(pad = 14.dp) {
            Lbl("Zum Vergleich aus der Oura-App"); T("Tagesform ${t.ouraReadiness ?: "–"} · Schlaf ${t.ouraSleep ?: "–"}", 15, FontWeight.SemiBold)
        }
        Lbl(if (tab == "Energie") "Startet morgens aus Tagesform und Schlaf, sinkt mit Aktivität und Wachzeit." else "Ruhepuls, HRV und Atmung werden mit deinen eigenen letzten Wochen verglichen. Lange Balken sind gut. Ab 85 optimal, 70 bis 84 gut, darunter Achtung.")
    }
}

@Composable
fun DailyGoals(vm: MainVm, d: AppData, nav: Nav) {
    val p = LocalPal.current
    val g = goalVals(d, today())
    val days = (6L downTo 0L).map { dateMinus(today(), it) }
    Page {
        BackRow("Gesundheit", nav.back)
        H1("Tagesziele")
        CardBox(pad = 14.dp) {
            Lbl("Tagesprotokoll · erreichte Ziele")
            Spacer(Modifier.height(10.dp))
            Row {
                days.forEach { day ->
                    val gv = goalVals(d, day); val n = gv.count { it.frac >= 1 }; val all = n == gv.size && gv.isNotEmpty()
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(38.dp).clip(RoundedCornerShape(19.dp)).background(if (all) p.accent else Color.Transparent).border(2.dp, if (all) p.accent else if (day == today()) p.text else p.line2, RoundedCornerShape(19.dp)), contentAlignment = Alignment.Center) {
                            T("$n", 14, FontWeight.SemiBold, if (all) p.onAccent else p.text)
                        }
                        Lbl(if (day == today()) "Heute" else LocalDate.parse(day).dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Locale.GERMANY).take(2))
                    }
                }
            }
        }
        CardBox(pad = 14.dp) {
            g.forEachIndexed { i, x ->
                Row { T(x.name, 14, FontWeight.SemiBold, modifier = Modifier.weight(1f)); T(x.text, 13, FontWeight.SemiBold) }
                Spacer(Modifier.height(6.dp)); Bar(x.frac.toFloat(), if (x.frac >= 1) p.accent else p.muted)
                if (i < g.size - 1) Spacer(Modifier.height(12.dp))
            }
        }
        Lbl("Ziele anpassen")
        CardBox(pad = 12.dp) {
            Toggle("An Tagesform anpassen", "Ab 85 +10 %, unter 70 −15 bis −30 %, Ruhetag −40 %", d.settings.adaptGoals) { v -> vm.update { it.copy(settings = it.settings.copy(adaptGoals = v)) } }
            HorizontalDivider(color = p.line)
            DEFAULT_GOALS.keys.forEach { k ->
                val v = d.settings.goals[k] ?: DEFAULT_GOALS[k]!!
                val step = when (k) { "Schritte" -> 500.0; "Aktive Kalorien" -> 50.0; "Aktive Minuten" -> 5.0; "Distanz" -> 0.5; "Schlaf" -> 15.0; else -> 1.0 }
                val txt = when (k) { "Schritte" -> v.roundToInt().de(); "Aktive Kalorien" -> "${v.roundToInt()} kcal"; "Aktive Minuten" -> "${v.roundToInt()} min"; "Distanz" -> "${v.de(1)} km"; "Schlaf" -> "${hm(v)} Std."; else -> v.roundToInt().toString() }
                fun set(n: Double) = vm.update { it.copy(settings = it.settings.copy(goals = it.settings.goals + (k to n.coerceAtLeast(step)))) }
                Stepper(k, null, txt, { set(v - step) }, { set(v + step) })
            }
        }
        Lbl("Ruhetag: nur der Schlaf zählt")
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So").forEachIndexed { i, l ->
                Pill(l, d.settings.restDay == i + 1, Modifier.weight(1f)) { vm.update { it.copy(settings = it.settings.copy(restDay = if (it.settings.restDay == i + 1) 0 else i + 1)) } }
            }
        }
    }
}

@Composable
fun BodyScreen(d: AppData, nav: Nav) {
    val p = LocalPal.current; val e = Eff(d.settings, d)
    var range by remember { mutableStateOf("30 Tage") }
    val n = when (range) { "7 Tage" -> 7L; "1 Jahr" -> 365L; else -> 30L }
    val pts = ((n - 1) downTo 0L).mapNotNull { i -> e.weight(d.day(dateMinus(today(), i))) }
    val fat = (0L..30L).firstNotNullOfOrNull { e.bodyFat(d.day(dateMinus(today(), it))) }
    val now = pts.lastOrNull()
    val h = d.settings.heightCm
    Page {
        BackRow("Gesundheit", nav.back)
        H1("Körper")
        CardBox {
            Lbl("Aktuelles Gewicht"); Big(now?.de(1) ?: "–", "kg", 40)
            d.goal?.takeIf { it.type == "Gewicht" }?.let { Lbl("Ziel ${it.target.de(1)} kg", p.accentText) }
            Spacer(Modifier.height(10.dp))
            Segmented(listOf("7 Tage", "30 Tage", "1 Jahr"), range) { range = it }
            Spacer(Modifier.height(10.dp))
            if (pts.size >= 2) Spark(pts, p.blue, Modifier.fillMaxWidth().height(120.dp)) else Lbl("Noch zu wenige Messungen für einen Verlauf.")
        }
        val bodyTr = remember(d) { Body.trends(d) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            fat?.let { CardBox(Modifier.weight(1f), pad = 14.dp) { Lbl("Körperfett"); T("${it.de(1)} %", 20, FontWeight.SemiBold); BodyTrend(Body.def("Körperfett"), bodyTr["Körperfett"]) } }
            if (now != null && h > 0) CardBox(Modifier.weight(1f), pad = 14.dp) { Lbl("BMI"); T((now / (h / 100.0 * h / 100.0)).de(1), 20, FontWeight.SemiBold); BodyTrend(Body.def("BMI"), bodyTr["BMI"]) }
        }
        BigButton("Messung der Waage eintragen") { nav.go("nachtragen:Messwert") }
        OutlineButton("Laborwerte und Blutdruck") { nav.go("labor") }
        Coach.weightTrend(d)?.let { tr -> CardBox(pad = 14.dp) { Lbl("Trend · 6 Wochen"); T("${if (tr.perWeek >= 0) "+" else "−"}${abs(tr.perWeek).de(2)} kg pro Woche", 17, FontWeight.Bold); Lbl(tr.text) } }
        BodyCompCard(d)
        CardBox(pad = 12.dp) {
            Lbl("Letzte Messungen")
            val rows = (0L..60L).mapNotNull { i -> val day = d.day(dateMinus(today(), i)); e.weight(day)?.let { day.date to it } }.take(8)
            rows.forEachIndexed { i, (date, w) ->
                val manual = d.measures.any { it.date == date && it.weight != null }
                Row2("${w.de(1)} kg", if (manual && (d.settings.sources["Gewicht"] == MANUAL || d.days[date]?.weight == null)) "Eigene Eingabe" else sourceName(d.settings.sources["Gewicht"] ?: d.origins["Gewicht"]?.firstOrNull() ?: "auto"), i == rows.size - 1, LocalDate.parse(date).format(DateTimeFormatter.ofPattern("EE, d. MMM", Locale.GERMANY)))
            }
            if (rows.isEmpty()) Lbl("Noch keine Messung. Fitdays schreibt dein Gewicht nach Health Connect, wenn du es dort erlaubst.")
        }
    }
}

@Composable
fun MonitorScreen(vm: MainVm, d: AppData, nav: Nav) {
    val p = LocalPal.current
    val q = Scores.pendingQuestion(d)
    val m = Scores.monitor(d, today())
    var sel by remember(q) { mutableStateOf(setOf<String>()) }
    var note by remember(q) { mutableStateOf("") }
    Page {
        BackRow("Gesundheit", nav.back)
        H1("Monitor")
        CardBox(pad = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(14.dp).clip(RoundedCornerShape(7.dp)).background(if (m.level == 0) p.accent else p.warn)); Spacer(Modifier.width(12.dp))
                Column {
                    T(when (m.level) { 2 -> "Deutliche Anzeichen"; 1 -> "Leichte Anzeichen"; else -> "Heute: keine Anzeichen" }, 16, FontWeight.SemiBold)
                    Lbl(m.looksLike?.let { if (it.startsWith("Möglicher Grund")) it else "Sieht aus wie nach: $it" } ?: "Verglichen mit deinem Normalbereich der letzten 14 Tage.")
                }
            }
        }
        CardBox(pad = 14.dp) {
            if (m.signals.isEmpty()) Lbl("Noch keine Nachtwerte. Puls, HRV, Temperatur und Atmung kommen vom Ring.")
            m.signals.forEachIndexed { i, s ->
                Row { T(s.name, 14, FontWeight.SemiBold, modifier = Modifier.weight(1f)); Lbl(s.value) }
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth().height(12.dp)) {
                    Box(Modifier.fillMaxWidth().height(6.dp).align(Alignment.Center).clip(RoundedCornerShape(3.dp)).background(p.line))
                    Box(Modifier.fillMaxWidth(0.5f).height(6.dp).align(Alignment.Center).clip(RoundedCornerShape(3.dp)).background(p.line2))
                    val pos = (0.5f + (s.z / 6).toFloat()).coerceIn(0.02f, 0.98f)
                    BoxWithConstraints(Modifier.fillMaxSize()) { Box(Modifier.offset(x = maxWidth * pos - 6.dp).size(12.dp).clip(RoundedCornerShape(6.dp)).background(if (s.bad > 1.5) p.warn else p.accent)) }
                }
                if (i < m.signals.size - 1) Spacer(Modifier.height(12.dp))
            }
        }
        if (q != null) CardBox(pad = 16.dp, border = p.warn) {
            T("${Engine.tagName(q)} war ungewöhnlich. Was war los?", 16, FontWeight.SemiBold)
            Lbl(Scores.monitor(d, q).signals.filter { abs(it.z) > 1.2 }.joinToString(" · ") { "${it.name} ${it.value}" })
            Spacer(Modifier.height(10.dp))
            Pills(listOf("Party", "Alkohol", "Krank", "Stress", "Reise", "Wenig Schlaf", "Hartes Training", "Spät gegessen", "Anderes"), { it in sel }) { t -> sel = if (t in sel) sel - t else sel + t }
            Spacer(Modifier.height(8.dp))
            Field("Notiz (optional)", note, { note = it })
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlineButton("Nichts Besonderes", Modifier.weight(1f)) { vm.update { it.copy(dismissed = it.dismissed + q) } }
                BigButton("Speichern", Modifier.weight(1f), enabled = sel.isNotEmpty()) {
                    vm.update { it.copy(tags = it.tags.filter { t -> t.date != q } + DayTag(q, sel.toList(), note)) }; vm.toast = "Gespeichert. Die App merkt sich das."
                }
            }
        }
        val learned = Scores.learned(d)
        CardBox(pad = 14.dp) {
            Lbl("Das hat die App über dich gelernt")
            if (learned.isEmpty()) { Spacer(Modifier.height(6.dp)); Lbl("Noch nichts. Beantworte die Nachfragen, dann erkennt die App mit der Zeit, wie dein Körper auf Partys, Stress oder eine Erkältung reagiert.") }
            learned.forEach { l -> Spacer(Modifier.height(8.dp)); T("${l.tag} · ${l.count}-mal markiert", 14, FontWeight.SemiBold); Lbl(l.text) }
        }
        Lbl("Hinweis, keine Diagnose. Temperatur und Atmung kommen über den Oura-Datenexport (Einstellungen › Oura Ring).")
    }
}


// ================= Aufbau der Gesundheitsseite: Abschnitte und Karten, ausblendbar und umsortierbar
class HealthCard(val id: String, val title: String, val content: @Composable (MainVm, AppData, Nav) -> Unit)
class HealthSection(val name: String, val cards: List<HealthCard>)

private val HEALTH_SECTIONS = listOf(
    HealthSection("Heute", listOf(
        HealthCard("stimmung", "Stimmung") { _, _, _ -> },
        HealthCard("zuletzt", "Zuletzt gemacht") { _, d, n -> RecentCard(d, n) },
        HealthCard("stresstag", "Stress tagsüber") { _, d, n -> StressHomeCard(d, n) },
        HealthCard("coach", "Coach") { v, d, n -> CoachBriefCard(v, d, n) },
        HealthCard("tagschlaf", "Nachfrage Tagschlaf") { vm, d, _ -> NapAskCard(vm, d) },
        HealthCard("energie", "Energie-Konto") { _, d, _ -> EnergyBankCard(d) },
        HealthCard("tagesplan", "Tagesplan des Coachs") { _, d, n -> DayPlanCard(d, n) },
        HealthCard("puls", "Herzfrequenz heute") { _, d, _ -> HeartTodayCard(d) },
        HealthCard("tagebuch", "Tagebuch-Frage") { v, d, n -> JournalCard(v, d, n) })),
    // Alles Weitere als kompakte Kacheln: ein Wert, ein Satz, Antippen öffnet die Details
    HealthSection("Überblick", listOf(
        HealthCard("rhythmus", "Tagesrhythmus") { _, _, _ -> }, HealthCard("schlaf", "Schlafenszeit") { _, _, _ -> },
        HealthCard("gewicht", "Gewicht") { _, _, _ -> }, HealthCard("labor", "Blutdruck und Laborwerte") { _, _, _ -> }, HealthCard("serie", "Serie") { _, _, _ -> })),
    HealthSection("Verlauf", listOf(
        HealthCard("woche", "Tagesform der Woche") { _, d, n -> WeekFormCard(d, n) },
        HealthCard("schlafzeiten", "Hauptschlafenszeiten") { _, d, _ -> SleepTimesCard(d) })),
)
fun healthSections(s: Settings): List<HealthSection> = HEALTH_SECTIONS.sortedBy { sec -> s.sectionOrder.indexOf(sec.name).let { if (it < 0) 100 + HEALTH_SECTIONS.indexOf(sec) else it } }

/** Karten eines Abschnitts in deiner Reihenfolge; neue Karten hinten an ihrer Standardstelle. */
fun orderedCards(sec: HealthSection, st: Settings): List<HealthCard> =
    sec.cards.sortedBy { c -> st.cardOrder.indexOf(c.id).let { if (it >= 0) it else if (c.id == "zuletzt") -1 else 1000 + sec.cards.indexOf(c) } }   // neu und wichtig: steht vorn, bis du sie verschiebst

@Composable
fun CustomizeScreen(vm: MainVm, d: AppData, nav: Nav) {
    val p = LocalPal.current
    val secs = healthSections(d.settings)
    fun move(name: String, dir: Int) {
        val order = secs.map { it.name }.toMutableList(); val i = order.indexOf(name); val j = i + dir
        if (j !in order.indices) return
        order[i] = order[j]; order[j] = name
        vm.update { it.copy(settings = it.settings.copy(sectionOrder = order)) }
    }
    fun moveCard(sec: HealthSection, id: String, dir: Int) {
        val list = orderedCards(sec, d.settings).map { it.id }.toMutableList(); val i = list.indexOf(id); val j = i + dir
        if (j !in list.indices) return
        list[i] = list[j]; list[j] = id
        // Reihenfolge dieses Abschnitts übernehmen, andere Abschnitte unverändert lassen
        vm.update { x -> x.copy(settings = x.settings.copy(cardOrder = x.settings.cardOrder.filter { it !in list } + list)) }
    }
    Page {
        BackRow("Gesundheit", nav.back)
        H1("Startseite anpassen")
        Lbl("Mit den Pfeilen legst du die Reihenfolge fest, mit dem Schalter, ob eine Karte angezeigt wird. Karten ohne Daten bleiben ohnehin unsichtbar.")
        secs.forEachIndexed { i, sec ->
            CardBox(pad = 12.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    T(sec.name, 17, FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    if (i > 0) T("↑", 20, FontWeight.Bold, p.accentText, Modifier.clickable { move(sec.name, -1) }.padding(horizontal = 14.dp, vertical = 8.dp))
                    if (i < secs.size - 1) T("↓", 20, FontWeight.Bold, p.accentText, Modifier.clickable { move(sec.name, 1) }.padding(horizontal = 14.dp, vertical = 8.dp))
                }
                val cards = orderedCards(sec, d.settings)
                cards.forEachIndexed { k, c ->
                    val on = c.id !in d.settings.hiddenCards
                    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.width(40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            T("▲", 14, color = if (k > 0) p.accentText else p.line2, modifier = Modifier.clickable(enabled = k > 0) { moveCard(sec, c.id, -1) }.padding(4.dp))
                            T("▼", 14, color = if (k < cards.size - 1) p.accentText else p.line2, modifier = Modifier.clickable(enabled = k < cards.size - 1) { moveCard(sec, c.id, 1) }.padding(4.dp))
                        }
                        T(c.title, 14, FontWeight.SemiBold, if (on) p.text else p.muted, modifier = Modifier.weight(1f))
                        androidx.compose.material3.Switch(on, { o -> vm.update { it.copy(settings = it.settings.copy(hiddenCards = if (o) it.settings.hiddenCards - c.id else (it.settings.hiddenCards + c.id).distinct())) } },
                            colors = androidx.compose.material3.SwitchDefaults.colors(checkedTrackColor = p.accent, checkedThumbColor = p.onAccent, uncheckedTrackColor = p.line2, uncheckedThumbColor = p.bg, uncheckedBorderColor = p.line2))
                    }
                    if (k < cards.size - 1) androidx.compose.material3.HorizontalDivider(color = p.line)
                }
            }
        }
        OutlineButton("Standard wiederherstellen") { vm.update { it.copy(settings = it.settings.copy(cardOrder = emptyList(), hiddenCards = emptyList(), sectionOrder = emptyList())) } }
    }
}

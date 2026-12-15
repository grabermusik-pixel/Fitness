package com.grabermusik.fitness.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.grabermusik.fitness.*
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt

fun currentWeight(d: AppData): Double? { val e = Eff(d.settings, d); return (0L..30L).firstNotNullOfOrNull { e.weight(d.day(dateMinus(today(), it))) } }
fun currentFat(d: AppData): Double? { val e = Eff(d.settings, d); return (0L..30L).firstNotNullOfOrNull { e.bodyFat(d.day(dateMinus(today(), it))) } }
fun fmtDate(s: String): String = try { LocalDate.parse(s).format(DateTimeFormatter.ofPattern("d. MMMM yyyy", Locale.GERMANY)) } catch (e: Exception) { s }

fun goalProgress(g: Goal, d: AppData): Triple<Double, String, String> {
    return when (g.type) {
        "Gewicht", "Körperfett" -> {
            val now = if (g.type == "Gewicht") currentWeight(d) else currentFat(d)
            val start = g.startValue ?: now
            val u = if (g.type == "Gewicht") "kg" else "%"
            if (now == null || start == null || start == g.target) Triple(0.0, "Noch kein Messwert", "")
            else Triple(((start - now) / (start - g.target)).coerceIn(0.0, 1.0), "Start ${start.de(1)} · jetzt ${now.de(1)} · Ziel ${g.target.de(1)} $u", "")
        }
        "Meilenstein" -> {
            val m = g.sport?.let { s -> Plan.milestones(s, d.workouts).firstOrNull { it.mile.label == g.title } }
            if (m != null) Triple(m.frac, m.haveText, "") else Triple(0.0, g.title, "")
        }
        else -> Triple(0.0, "${g.target.de(1)} ${g.unit}", "")
    }
}

@Composable
fun GoalsTab(vm: MainVm, d: AppData, nav: Nav) {
    val p = LocalPal.current
    val g = d.goal
    Page {
        Row(verticalAlignment = Alignment.CenterVertically) { H1("Ziele", Modifier.weight(1f)); CircleBtn(Icons.Filled.Add, true, "Neues Ziel") { nav.go("zielneu") } }
        BadgesSection(d, nav)
        if (g == null) {
            CardBox(Modifier.rise(0)) {
                T("Noch kein Hauptziel", 18, FontWeight.SemiBold)
                Lbl("Leg ein Gewicht, einen Körperfettwert, einen Meilenstein oder etwas Eigenes fest. Daraus entsteht dein Trainingsplan.")
                Spacer(Modifier.height(12.dp)); BigButton("Ziel festlegen") { nav.go("zielneu") }
            }
        } else {
            val (frac, line, _) = goalProgress(g, d)
            val check = Plan.check(g, if (g.type == "Gewicht") currentWeight(d) else if (g.type == "Körperfett") currentFat(d) else null)
            CardBox(Modifier.rise(0), onClick = { nav.go("plan") }) {
                Row { Lbl("Hauptziel · bis ${fmtDate(g.endDate)}", modifier = Modifier.weight(1f)); Lbl(if (check.level == 2) "Zu schnell" else "Auf Kurs", if (check.level == 2) p.warn else p.accentText) }
                Spacer(Modifier.height(4.dp))
                T(when (g.type) { "Gewicht" -> "Zielgewicht ${g.target.de(1)} kg"; "Körperfett" -> "Körperfett ${g.target.de(1)} %"; else -> g.title }, 22, FontWeight.Bold)
                Spacer(Modifier.height(10.dp)); Bar(frac.toFloat(), height = 10.dp); Spacer(Modifier.height(6.dp)); Lbl(line)
                Spacer(Modifier.height(6.dp)); Lbl(check.detail)
            }
            val plan = Plan.week(g, d)
            val wk = Plan.weekKey()
            val (w, total, phase) = Plan.weekInfo(g)
            CardBox(Modifier.rise(1), pad = 12.dp) {
                Row { Lbl("Plan diese Woche · Woche $w von $total · $phase", modifier = Modifier.weight(1f)); Lbl("${plan.count { d.planDone["$wk-${it.day.value}"] == true }} von ${plan.size}") }
                Spacer(Modifier.height(4.dp))
                plan.forEachIndexed { i, item ->
                    val key = "$wk-${item.day.value}"; val done = d.planDone[key] == true
                    val isToday = item.day == LocalDate.now().dayOfWeek
                    Row(Modifier.fillMaxWidth().heightIn(min = 46.dp).clickable { vm.update { a -> a.copy(planDone = a.planDone + (key to !done)) } }, verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(24.dp).clip(RoundedCornerShape(12.dp)).background(if (done) p.accent else Color.Transparent).border(2.dp, if (done) p.accent else p.line2, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) { if (done) T("✓", 13, FontWeight.Bold, p.onAccent) }
                        Spacer(Modifier.width(10.dp))
                        T(Plan.dayName(item.day), 12, FontWeight.SemiBold, if (isToday) p.accentText else p.muted, Modifier.width(34.dp))
                        Column(Modifier.weight(1f)) { T(item.text, 14, FontWeight.SemiBold); Lbl(item.sub) }
                    }
                    if (i < plan.size - 1) HorizontalDividerLine()
                }
            }
        }
        val upcoming = mySports(d).mapNotNull { s -> Plan.nextMile(s, d.workouts)?.let { s to it } }.sortedByDescending { it.second.frac }.take(3)
        CardBox(Modifier.rise(2), pad = 12.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) { Lbl("Nächste Meilensteine", modifier = Modifier.weight(1f)); T("Alle Erfolge", 12, FontWeight.SemiBold, p.accentText, Modifier.clickableNoRipple { nav.go("erfolge") }) }
            upcoming.forEachIndexed { i, (s, m) ->
                Spacer(Modifier.height(8.dp))
                Row { T("$s · ", 14, color = p.muted); T(m.mile.label, 14, FontWeight.SemiBold, modifier = Modifier.weight(1f)); Lbl(m.haveText) }
                Spacer(Modifier.height(6.dp)); Bar(m.frac.toFloat())
            }
        }
        val monthStart = LocalDate.now().withDayOfMonth(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val n = d.workouts.count { it.start >= monthStart }
        CardBox(Modifier.rise(3), pad = 12.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Ring(n / 12f, p.warn, 44.dp, 5.dp)
                Spacer(Modifier.width(14.dp))
                Column { T("${LocalDate.now().format(DateTimeFormatter.ofPattern("MMMM", Locale.GERMANY))}-Challenge: 12 Trainings", 14, FontWeight.SemiBold); Lbl(if (n >= 12) "Geschafft!" else "$n geschafft · noch ${12 - n} bis zum Abzeichen") }
            }
        }
    }
}

@Composable
fun NewGoal(vm: MainVm, d: AppData, nav: Nav) {
    val p = LocalPal.current
    var type by remember { mutableStateOf("Gewicht") }
    val w0 = currentWeight(d); val f0 = currentFat(d)
    var target by remember { mutableDoubleStateOf(((w0 ?: 80.0) - 2.5).let { (it * 2).roundToInt() / 2.0 }) }
    var fat by remember { mutableDoubleStateOf(((f0 ?: 20.0) - 2).roundToInt().toDouble()) }
    var weeks by remember { mutableIntStateOf(11) }
    var days by remember { mutableIntStateOf(4) }
    var sport by remember { mutableStateOf("Laufen") }
    var mile by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var value by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("Wiederholungen") }
    val end = LocalDate.now().plusWeeks(weeks.toLong())
    val options = Plan.milestones(sport, d.workouts).filter { !it.done }.take(3)
    val chosen = options.firstOrNull { it.mile.label == mile } ?: options.firstOrNull()
    val goal = when (type) {
        "Gewicht" -> Goal("Gewicht", "Zielgewicht", target, "kg", w0, today(), end.toString(), days)
        "Körperfett" -> Goal("Körperfett", "Körperfett", fat, "%", f0, today(), end.toString(), days)
        "Meilenstein" -> Goal("Meilenstein", chosen?.mile?.label ?: "", chosen?.mile?.v ?: 0.0, "km", chosen?.have, today(), end.toString(), days, sport)
        else -> Goal("Eigenes", name, parseDe(value) ?: 0.0, unit, null, today(), end.toString(), days)
    }
    val check = Plan.check(goal, if (type == "Gewicht") w0 else if (type == "Körperfett") f0 else null)
    Page {
        BackRow("Ziele", nav.back)
        H1("Neues Ziel")
        Pills(listOf("Gewicht", "Körperfett", "Meilenstein", "Eigenes"), { it == type }) { type = it }
        when (type) {
            "Gewicht" -> CardBox(pad = 12.dp) {
                Stepper("Zielgewicht", w0?.let { "Jetzt ${it.de(1)} kg" }, "${target.de(1)} kg", { target -= 0.5 }, { target += 0.5 })
            }
            "Körperfett" -> CardBox(pad = 12.dp) {
                Stepper("Ziel-Körperfett", f0?.let { "Jetzt ${it.de(1)} %" }, "${fat.de(1)} %", { fat -= 0.5 }, { fat += 0.5 })
            }
            "Meilenstein" -> {
                Pills(mySports(d), { it == sport }) { sport = it; mile = null }
                Lbl("Vorschläge, passend zu deinem Stand")
                if (options.isEmpty()) Lbl("Alle Meilensteine dieser Sportart erreicht!")
                Pills(options.map { it.mile.label }, { it == chosen?.mile?.label }) { mile = it }
                chosen?.let { Lbl("Dein Stand: ${it.haveText}") }
            }
            else -> {
                Field("Name, z. B. 20 Klimmzüge", name, { name = it })
                Field("Zielwert", value, { value = it }, keyboard = KeyboardType.Decimal)
                Pills(listOf("Wiederholungen", "kg", "%", "km", "m", "Minuten", "Stunden", "Einheiten", "Tage in Folge"), { it == unit }) { unit = it }
            }
        }
        CardBox(pad = 12.dp) { Stepper("Erreichen bis", "in $weeks Wochen", end.format(DateTimeFormatter.ofPattern("d. MMM yy", Locale.GERMANY)), { weeks = (weeks - 1).coerceAtLeast(2) }, { weeks = (weeks + 1).coerceAtMost(52) }) }
        Lbl("Trainingstage pro Woche")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { (2..6).forEach { n -> Pill("$n", n == days, Modifier.weight(1f)) { days = n } } }
        CardBox(pad = 14.dp, border = when (check.level) { 0 -> p.accent; 1 -> p.blue; else -> p.warn }) {
            T(check.verdict.ifBlank { "Ziel" }, 16, FontWeight.SemiBold); Spacer(Modifier.height(4.dp)); Lbl(check.detail)
        }
        BigButton("Plan erstellen", enabled = goal.title.isNotBlank() || type == "Gewicht" || type == "Körperfett") {
            vm.update { it.copy(goal = goal) }; vm.toast = "Dein Plan steht"; nav.back(); nav.go("plan")
        }
    }
}

@Composable
fun PlanScreen(vm: MainVm, d: AppData, nav: Nav) {
    val p = LocalPal.current
    val g = d.goal ?: run { Page { BackRow("Ziele", nav.back); Lbl("Noch kein Ziel festgelegt.") }; return }
    val (w, total, phase) = Plan.weekInfo(g)
    var sel by remember { mutableStateOf(phase) }
    val plan = Plan.week(g, d)
    Page {
        BackRow("Ziele", nav.back)
        H1("Trainingsplan")
        Lbl("Für: ${if (g.type == "Gewicht") "Zielgewicht ${g.target.de(1)} kg" else g.title} bis ${fmtDate(g.endDate)} · $total Wochen · ${g.daysPerWeek} Einheiten pro Woche")
        CardBox(pad = 14.dp) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Plan.PHASES.forEachIndexed { i, (name, _) ->
                    val wgt = listOf(3f, 4f, 3f, 1f)[i]
                    Column(Modifier.weight(wgt).heightIn(min = 44.dp).clickable { sel = name }, verticalArrangement = Arrangement.Center) {
                        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(if (name == sel) p.accent else if (name == phase) p.line2 else p.line))
                        Spacer(Modifier.height(6.dp)); T(name, 10, FontWeight.SemiBold, if (name == sel) p.text else p.muted, maxLines = 1)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            T(sel + if (sel == phase) " · du bist hier (Woche $w)" else "", 16, FontWeight.SemiBold)
            Lbl(Plan.PHASES.first { it.first == sel }.second)
        }
        CardBox(pad = 14.dp) {
            Lbl("Diese Woche")
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                java.time.DayOfWeek.values().forEach { dow ->
                    val item = plan.firstOrNull { x -> x.day == dow }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Lbl(Plan.dayName(dow))
                        Spacer(Modifier.height(6.dp))
                        Box(Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(12.dp)).background(if (item != null) p.line else Color.Transparent), contentAlignment = Alignment.Center) {
                            T(item?.sport?.take(5) ?: "–", 10, FontWeight.SemiBold, if (item != null) p.text else p.muted, maxLines = 1)
                        }
                    }
                }
            }
        }
        CardBox(pad = 12.dp) {
            Lbl("Der Plan passt sich an")
            Row2("Tagesform unter 70", "", sub = "Intervalle werden zum lockeren Lauf")
            Row2("Monitor meldet Anzeichen", "", sub = "Belastung runter, bis du wieder fit bist")
            Row2("Schneller als geplant", "", true, sub = "Der nächste Meilenstein wird vorgeschlagen")
        }
        OutlineButton("Ziel löschen") { vm.update { it.copy(goal = null) }; nav.back() }
    }
}

@Composable
fun Achievements(d: AppData, nav: Nav) {
    val p = LocalPal.current
    var sport by remember { mutableStateOf(d.workouts.groupBy { it.sport }.maxByOrNull { it.value.size }?.key?.takeIf { it in LADDERS } ?: mySports(d).first()) }
    val all = mySports(d).flatMap { Plan.milestones(it, d.workouts) }
    val list = Plan.milestones(sport, d.workouts)
    val cur = list.indexOfFirst { !it.done }
    Page {
        BackRow("Ziele", nav.back)
        H1("Erfolge")
        Lbl("${all.count { it.done }} von ${all.size} Meilensteinen erreicht")
        Pills(mySports(d), { it == sport }) { sport = it }
        Lbl("Hier stehen deine Favoriten und alles, was du schon trainiert hast. Weitere Sportarten wählst du unter Fitness › Training › Alle Sportarten.")
        CardBox(pad = 12.dp) {
            list.forEachIndexed { i, m ->
                val now = i == cur
                val ctx = androidx.compose.ui.platform.LocalContext.current
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).rise(i).then(if (m.done) Modifier.clickable {
                    ShareCard.share(ctx, p.accent.toArgbInt(), "Meilenstein erreicht", sport, "✓", "", listOf("Erfolg" to m.mile.label, "Meilensteine" to "${all.count { it.done }} von ${all.size}"))
                } else Modifier), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
                        when {
                            m.done -> Box(Modifier.size(40.dp).clip(RoundedCornerShape(20.dp)).background(p.accent), contentAlignment = Alignment.Center) { T("✓", 15, FontWeight.Bold, p.onAccent) }
                            now -> Ring(m.frac.toFloat(), p.accent, 40.dp, 3.dp) { T("${(m.frac * 100).roundToInt()}", 11, FontWeight.Bold) }
                            else -> Box(Modifier.size(40.dp).clip(RoundedCornerShape(20.dp)).border(3.dp, p.line, RoundedCornerShape(20.dp)))
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        T(m.mile.label, 14, FontWeight.SemiBold, if (m.done || now) p.text else p.muted)
                        Lbl(if (m.done) "Erreicht" else if (now) m.haveText else "Danach", if (now) p.accentText else p.muted)
                    }
                }
            }
        }
        Lbl("Tippe einen erreichten Meilenstein an, um ihn als Bild zu teilen.")
        Lbl("Meilensteine zählen Trainings aller Quellen: Pixel Watch, Uhr-App, Handy und eigene Einträge.")
    }
}

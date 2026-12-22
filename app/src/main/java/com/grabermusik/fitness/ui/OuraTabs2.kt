package com.grabermusik.fitness.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.grabermusik.fitness.*
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** Kopf mit Foto, dünnem Bogen, Serifen-Überschrift und Knopf – gleich auf allen Reitern */
@Composable
private fun HeroHead(d: AppData, title: String, left: Pair<String, () -> Unit>?, right: Pair<String, () -> Unit>?, frac: Float, max: String, label: String, value: String, head: String, text: String, button: String, onButton: () -> Unit, glyph: Glyph) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(80.dp)) { left?.let { (l, f) -> T(l, 15, FontWeight.SemiBold, Color.White, modifier = Modifier.clip(RoundedCornerShape(20.dp)).clickable(onClick = f).padding(8.dp)) } }
            T(title, 17, color = Color.White, modifier = Modifier.weight(1f), align = TextAlign.Center)
            Box(Modifier.width(80.dp), contentAlignment = Alignment.CenterEnd) { right?.let { (l, f) -> T(l, 28, FontWeight.Light, Color.White, modifier = Modifier.clip(CircleShape).clickable(onClick = f).padding(horizontal = 10.dp)) } }
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(12.dp))
            ThinGauge(frac, max)
            Box(Modifier.offset(y = (-48).dp).size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) { GlyphIcon(glyph, Color.White, 20.dp) }
            Column(Modifier.offset(y = (-36).dp), horizontalAlignment = Alignment.CenterHorizontally) {
                T(label, 13, FontWeight.SemiBold, Color.White, modifier = Modifier.padding(bottom = 4.dp))
                T(value, 56, FontWeight.Light, Color.White, lh = 1.05f, maxLines = 1)
                Headline(head, 36, TextAlign.Center, color = Color.White); Spacer(Modifier.height(6.dp))
                T(text, 15, color = Color.White, align = TextAlign.Center, lh = 1.4f, modifier = Modifier.padding(horizontal = 8.dp))
                Spacer(Modifier.height(16.dp))
                Box(Modifier.clip(RoundedCornerShape(26.dp)).background(Color.Black.copy(alpha = 0.35f)).clickable(onClick = onButton).padding(horizontal = 26.dp, vertical = 14.dp)) { T(button, 16, FontWeight.SemiBold, Color.White) }
            }
        }
    }
}

@Composable private fun Sheet(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)).background(LocalPal.current.bg).padding(horizontal = 14.dp, vertical = 8.dp), content = content)

/** Listenkarte im gleichen Stil wie die Kacheln */
@Composable private fun RowCard(title: String, sub: String, value: String = "", onClick: () -> Unit) {
    val p = LocalPal.current
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(24.dp)).background(p.card).clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { T(title, 16); T(sub, 13, color = p.text.copy(alpha = 0.6f), maxLines = 2) }
        if (value.isNotEmpty()) T(value, 22, FontWeight.Light)
    }
}

@Composable private fun Slider(frac: Float) = Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
    val p = LocalPal.current
    Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(p.line2))
    BoxWithConstraints(Modifier.fillMaxWidth()) { val f = if (frac.isNaN()) 0f else frac.coerceIn(0f, 1f)
        Box(Modifier.width(maxWidth * f).height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFFF3F1EC)))
        Box(Modifier.offset(maxWidth * f - 10.dp, (-7).dp).size(20.dp).clip(CircleShape).background(Color(0xFFF3F1EC))) }
}

@Composable private fun WeekBars(values: List<Double?>, color: Color) = Canvas(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 20.dp)) {
    val mx = values.filterNotNull().maxOrNull()?.takeIf { it > 0 } ?: 1.0
    val w = size.width / values.size
    values.forEachIndexed { i, v -> val h = ((v ?: 0.0) / mx).toFloat() * size.height
        drawRoundRect(if (v == null) color.copy(alpha = 0.1f) else color.copy(alpha = if (i == values.lastIndex) 1f else 0.55f), Offset(i * w + w * 0.2f, size.height - maxOf(h, 3.dp.toPx())), androidx.compose.ui.geometry.Size(w * 0.6f, maxOf(h, 3.dp.toPx())), CornerRadius(3.dp.toPx())) }
}

// ================= Fitness
@Composable
fun FitnessTabNew(vm: MainVm, d: AppData, nav: Nav) {
    val p = LocalPal.current; val open = LocalOpen.current
    val t = d.day(today())
    val s = Insights.strain(t.trimpAll) ?: 0.0
    val tg = remember(d) { Insights.strainTarget(d, t.form) }
    val st = remember(d) { Insights.status(d) }
    val cardio = remember(d) { Activity.cardioWeek(d) }
    val (td, tdGoal) = remember(d) { Activity.trainingDays(d) }
    val runKm = remember(d) { Activity.runKmWeek(d) }
    val vo2 = remember(d) { Daily.lastVo2(d) }
    val since = LocalDate.now().minusDays(6).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val week = d.workouts.filter { it.start >= since }
    val days = (6L downTo 0L).map { LocalDate.now().minusDays(it) }
    val zones = week.flatMap { it.zoneMin.withIndex() }.groupBy { it.index }.mapValues { e -> e.value.sumOf { it.value } }
    val head = when { s >= tg.high -> "Genug für heute"; s >= tg.low -> "Im Zielbereich"; s >= tg.low * 0.5 -> "Auf dem Weg"; else -> "Bereit für mehr" }
    val sand = Color(0xFFE2D58A); val green = Color(0xFF6CCFAE); val coral = Color(0xFFE9967A)
    Box(Modifier.fillMaxSize()) {
        Scene(t.form, Modifier.align(Alignment.TopCenter), height = 820.dp)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            HeroHead(d, "Fitness", "Verlauf" to { nav.go("verlauf") }, "+" to { nav.go("nachtragen:Training") },
                (s / 21).toFloat(), "21", "BELASTUNG HEUTE", s.de(1), head,
                "Dein Zielbereich heute: ${tg.low.de(0)} bis ${tg.high.de(0)}. ${tg.text}", "Training starten", { nav.go("training") }, Glyph.RUN)
            Sheet {
                // Studio: Geräte fotografieren, Muskelgruppe wählen, Anleitung bekommen
                CardBox(pad = 16.dp, border = p.accent, onClick = { nav.go(if (d.gymPlan != null) "studioplan" else "studio") }) {
                    T(if (d.gymPlan != null) "Studio-Training läuft" else "Im Studio trainieren", 17, FontWeight.SemiBold)
                    Lbl(if (d.gymPlan != null) "${d.gymPlan.items.count { it.done.size >= it.sets }} von ${d.gymPlan.items.size} Übungen erledigt – weiter"
                        else "Muskelgruppe wählen, Plan mit deinen Geräten bekommen · ${d.machines.size} Geräte gespeichert")
                }
                Spacer(Modifier.height(12.dp))
                Section(Glyph.FLAME, "Training")
                Grid(
                    "Belastung" to @Composable { mod: Modifier -> VTile("Belastung", "Ziel ${tg.low.de(0)}–${tg.high.de(0)}", if (s in tg.low..tg.high) green else p.text, s.de(1), modifier = mod, onClick = { open("Belastung") }) {
                        Box(Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 20.dp)) { StrainScale(s, tg) } } },
                    "Cardio" to @Composable { mod: Modifier -> VTile("Cardio diese Woche", "${cardio.minutes} / ${cardio.goal} Min.", if (cardio.minutes >= cardio.goal) green else p.text, "${(cardio.minutes * 100 / cardio.goal.coerceAtLeast(1))}", "%", modifier = mod, onClick = { nav.go("belastung") }) {
                        Box(Modifier.align(Alignment.Center)) { Slider(cardio.minutes / cardio.goal.coerceAtLeast(1).toFloat()) } } },
                    "Trainingstage" to @Composable { mod: Modifier -> VTile("Trainingstage", "Woche ab Montag", p.text, "$td", "von $tdGoal", tint = sand, modifier = mod, onClick = { nav.go("verlauf") }) {
                        Box(Modifier.align(Alignment.Center)) { WeekBars(days.map { day -> week.filter { workoutDate(it).toLocalDate() == day }.sumOf { it.durationMin }.takeIf { it > 0 } ?: 0.0 }, sand) } } },
                    (if (zones.isNotEmpty()) "Zonen" to @Composable { mod: Modifier ->
                        val top = (0..4).maxByOrNull { zones[it] ?: 0.0 } ?: 0
                        VTile("Pulszonen 7 Tage", "Meist Zone ${top + 1}", p.text, "${zones.values.sum().roundToInt()}", "Min.", modifier = mod, onClick = { nav.go("belastung") }) {
                            Box(Modifier.align(Alignment.Center).fillMaxWidth().padding(horizontal = 20.dp)) { Segs(5, top, coral) } } } else "Zonen" to null),
                )
                Section(Glyph.HEART, "Leistung")
                Grid(
                    "Zustand" to @Composable { mod: Modifier -> VTile("Trainingszustand", if (st.recoveryH == 0) "Erholt" else "Erholung ${st.recoveryH} Std.", if (st.recoveryH == 0) green else sand, st.name, tint = green, modifier = mod, onClick = { nav.go("belastung") }) },
                    "VO2" to vo2?.let { v -> @Composable { mod: Modifier -> VTile("Ausdauerleistungsfähigkeit", Daily.endurance(v), statusColor(Daily.endurance(v)), v.roundToInt().toString(), "VO₂max", tint = green, modifier = mod, onClick = { open("VO2max") }) } },
                    "Laufen" to @Composable { mod: Modifier -> VTile("Laufen diese Woche", null, p.muted, runKm.de(1), "km", modifier = mod, onClick = { nav.go("laufcoach") }) },
                    "Woche" to @Composable { mod: Modifier -> VTile("Letzte 7 Tage", "${week.size} Trainings", p.text, hm(week.sumOf { it.durationMin }), "Std.", modifier = mod, onClick = { nav.go("verlauf") }) },
                )
                Section(Glyph.FLAG, "Laufcoach")
                RunCoachCard(d, nav)
                Section(Glyph.RUN, "Letzte Trainings")
                if (d.workouts.isEmpty()) Lbl("Noch keine Trainings. Trainings der Uhr kommen automatisch, eigene startest du oben oder auf der Uhr.")
                d.workouts.take(6).forEach { w -> RowCard(workoutTitle(w), workoutSub(w), w.kcal?.let { "${it.roundToInt()} kcal" } ?: "") { nav.go("workout:${w.id}") } }
                Spacer(Modifier.height(10.dp))
                RecordsCard(d)
                Spacer(Modifier.height(110.dp))
            }
        }
    }
}

// ================= Ziele
@Composable
fun GoalsTabNew(vm: MainVm, d: AppData, nav: Nav) {
    val p = LocalPal.current; val open = LocalOpen.current
    val t = d.day(today())
    val g = d.goal
    val vals = remember(d) { goalVals(d, today()) }
    val green = Color(0xFF6CCFAE)
    Box(Modifier.fillMaxSize()) {
        Scene(t.form, Modifier.align(Alignment.TopCenter), height = 820.dp)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            if (g != null) {
                val (frac, line, _) = goalProgress(g, d)
                val check = Plan.check(g, if (g.type == "Gewicht") currentWeight(d) else if (g.type == "Körperfett") currentFat(d) else null)
                HeroHead(d, "Ziele", null, "+" to { nav.go("zielneu") }, frac.toFloat(), "100 %", "HAUPTZIEL BIS ${fmtDate(g.endDate).uppercase()}",
                    "${(frac * 100).roundToInt()} %", when (g.type) { "Gewicht" -> "Ziel ${g.target.de(1)} kg"; "Körperfett" -> "Ziel ${g.target.de(1)} %"; else -> g.title },
                    "$line. ${if (check.level == 2) "Achtung: " else ""}${check.detail}", "Plan ansehen", { nav.go("plan") }, Glyph.FLAG)
            } else {
                val done = vals.count { it.frac >= 1.0 }
                HeroHead(d, "Ziele", null, "+" to { nav.go("zielneu") }, if (vals.isEmpty()) 0f else done / vals.size.toFloat(), "${vals.size}", "TAGESZIELE ERREICHT", "$done",
                    "Noch kein Hauptziel", "Leg ein Gewicht, einen Körperfettwert, einen Meilenstein oder etwas Eigenes fest. Daraus entsteht dein Trainingsplan.", "Ziel festlegen", { nav.go("zielneu") }, Glyph.FLAG)
            }
            Sheet {
                Section(Glyph.SUN, "Tagesziele")
                Lbl(if (d.settings.adaptGoals) "An Tagesform und Vortag angepasst (Faktor ${Daily.factor(d).de(2)})" else "Feste Ziele", modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
                Grid(*vals.map { v -> v.name to (@Composable { mod: Modifier ->
                    VTile(v.name, v.text, if (v.frac >= 1) green else p.text, "${(v.frac * 100).roundToInt()}", "%", modifier = mod, onClick = { nav.go("tagesziele") }) {
                        Box(Modifier.align(Alignment.Center)) { Slider(v.frac.toFloat()) } } }) }.toTypedArray())
                if (g != null) {
                    val plan = Plan.week(g, d); val wk = Plan.weekKey(); val (w, total, phase) = Plan.weekInfo(g)
                    Section(Glyph.FLAG, "Plan diese Woche")
                    Lbl("Woche $w von $total · $phase · ${plan.count { d.planDone["$wk-${it.day.value}"] == true }} von ${plan.size} erledigt", modifier = Modifier.padding(start = 4.dp, bottom = 6.dp))
                    plan.forEach { item ->
                        val key = "$wk-${item.day.value}"; val done = d.planDone[key] == true
                        val isToday = item.day == LocalDate.now().dayOfWeek
                        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(RoundedCornerShape(24.dp)).background(p.card).then(if (isToday) Modifier.border(1.dp, green.copy(alpha = 0.6f), RoundedCornerShape(24.dp)) else Modifier)
                            .clickable { vm.update { a -> a.copy(planDone = a.planDone + (key to !done)) } }.padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(26.dp).clip(CircleShape).background(if (done) green else Color.Transparent).border(1.5.dp, if (done) green else p.line2, CircleShape), contentAlignment = Alignment.Center) { if (done) T("✓", 14, FontWeight.Bold, Color.Black) }
                            Spacer(Modifier.width(14.dp))
                            T(Plan.dayName(item.day), 13, FontWeight.SemiBold, if (isToday) green else p.muted, Modifier.width(34.dp))
                            Column(Modifier.weight(1f)) { T(item.text, 16); T(item.sub, 13, color = p.text.copy(alpha = 0.6f)) }
                        }
                    }
                }
                val upcoming = mySports(d).mapNotNull { s -> Plan.nextMile(s, d.workouts)?.let { s to it } }.sortedByDescending { it.second.frac }.take(4)
                if (upcoming.isNotEmpty()) {
                    Section(Glyph.CROWN, "Nächste Meilensteine")
                    Grid(*upcoming.map { (s, m) -> s + m.mile.label to (@Composable { mod: Modifier ->
                        VTile(s, m.mile.label, p.text, "${(m.frac * 100).roundToInt()}", "%", tint = Color(0xFFE2D58A), modifier = mod, onClick = { nav.go("erfolge") }) {
                            Box(Modifier.align(Alignment.Center)) { Slider(m.frac.toFloat()) } } }) }.toTypedArray())
                }
                val monthStart = LocalDate.now().withDayOfMonth(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
                val n = d.workouts.count { it.start >= monthStart }
                Section(Glyph.SPARK, "Monats-Challenge")
                RowCard("${LocalDate.now().format(DateTimeFormatter.ofPattern("MMMM", Locale.GERMANY))}: 12 Trainings", if (n >= 12) "Geschafft!" else "noch ${12 - n} bis zum Abzeichen", "$n / 12") { nav.go("abzeichen") }
                Spacer(Modifier.height(10.dp))
                BadgesSection(d, nav)
                Spacer(Modifier.height(110.dp))
            }
        }
    }
}

package com.grabermusik.fitness.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.grabermusik.fitness.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

private fun sign(v: Double, dec: Int = 0) = (if (v >= 0) "+" else "−") + abs(v).de(dec)

// ================= Belastung und Trainingszustand (Fitness)
@Composable
fun StrainCard(d: AppData, nav: Nav, modifier: Modifier = Modifier) {
    val p = LocalPal.current
    val t = d.day(today())
    val s = Insights.strain(t.trimp) ?: return
    val tg = Insights.strainTarget(t.form)
    val open = LocalOpen.current
    CardBox(modifier, onClick = { open("Belastung") }, pad = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ring(((s ?: 0.0) / 21).toFloat(), p.blue, 96.dp, 10.dp) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) { T(s?.de(1) ?: "–", 24, FontWeight.Bold); Lbl("Belastung") }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Lbl("Heutiges Ziel")
                T("${tg.low.de(0)} bis ${tg.high.de(0)}", 20, FontWeight.Bold, p.accentText)
                Lbl(tg.text)
                Spacer(Modifier.height(6.dp))
                StrainScale(s, tg)
            }
        }
    }
}

@Composable
fun StrainScale(s: Double?, tg: Insights.StrainTarget) {
    val p = LocalPal.current
    Canvas(Modifier.fillMaxWidth().height(14.dp)) {
        val w = size.width; val y = size.height / 2; val sw = 6.dp.toPx()
        drawLine(p.line, Offset(0f, y), Offset(w, y), sw, StrokeCap.Round)
        drawLine(p.accent, Offset((tg.low / 21 * w).toFloat(), y), Offset((tg.high / 21 * w).toFloat(), y), sw, StrokeCap.Round)
        if (s != null) drawCircle(p.text, 6.dp.toPx(), Offset((s / 21 * w).toFloat().coerceIn(6f, w - 6f), y))
    }
}

@Composable
fun StrainScreen(d: AppData, nav: Nav) {
    val p = LocalPal.current
    val st = remember(d) { Insights.status(d) }
    val days = (6L downTo 0L).map { LocalDate.now().minusDays(it) }
    Page {
        BackRow("Fitness", nav.back)
        H1("Belastung")
        StrainCard(d, nav)
        if (d.day(today()).trimp == null) Lbl("Für heute liegt noch kein Tagespuls vor. Er kommt mit dem nächsten Abgleich von der Uhr.")
        CardBox(pad = 14.dp) {
            Lbl("Belastung der letzten 7 Tage (0–21)")
            Spacer(Modifier.height(8.dp))
            Bars(days.map { Insights.strain(d.day(it.toString()).trimp) }, days.map { if (it == LocalDate.now()) "Heute" else it.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.GERMANY).take(2) }, p.blue, height = 90.dp)
        }
        CardBox(pad = 16.dp, border = when (st.name) { "Überlastung", "Angestrengt", "Abbau" -> p.warn; "Produktiv" -> p.accent; else -> null }) {
            Lbl("Trainingszustand")
            T(st.name, 24, FontWeight.Bold)
            T(st.text, 14)
            Spacer(Modifier.height(10.dp))
            Row {
                Column(Modifier.weight(1f)) { Lbl("Akut (7 Tage)"); T(st.acute.roundToInt().de(), 18, FontWeight.SemiBold) }
                Column(Modifier.weight(1f)) { Lbl("Gewohnt (Woche)"); T(st.chronic.roundToInt().de(), 18, FontWeight.SemiBold) }
                Column(Modifier.weight(1f)) { Lbl("Verhältnis"); T(st.ratio?.de(2) ?: "–", 18, FontWeight.SemiBold) }
            }
            Lbl("Optimal ist ein Verhältnis zwischen 0,85 und 1,3.")
        }
        CardBox(pad = 16.dp) {
            Lbl("Erholungszeit")
            T(if (st.recoveryH == 0) "Erholt – bereit für hartes Training" else "noch ${st.recoveryH} Std.", 22, FontWeight.Bold, if (st.recoveryH == 0) p.accentText else p.text)
            Lbl("Aus deiner Belastung der letzten drei Tage und der heutigen Tagesform.")
        }
        if (st.focus.isNotEmpty()) CardBox(pad = 16.dp) {
            Lbl("Belastungsfokus · 4 Wochen")
            Spacer(Modifier.height(8.dp))
            listOf(Triple("Niedrig aerob", st.focus[0], 0.70), Triple("Hoch aerob", st.focus[1], 0.22), Triple("Anaerob", st.focus[2], 0.08)).forEachIndexed { i, (n, v, goal) ->
                Row { T(n, 14, FontWeight.SemiBold, modifier = Modifier.weight(1f)); T("${(v * 100).roundToInt()} %", 14); Lbl("  Ziel ${(goal * 100).roundToInt()} %") }
                Bar(v.toFloat(), listOf(p.blue2, p.accent, p.warn)[i])
                Spacer(Modifier.height(8.dp))
            }
            val hint = when {
                st.focus[0] < 0.55 -> "Zu wenig lockere Grundlage – mehr ruhige Einheiten in Zone 2."
                st.focus[1] < 0.12 -> "Es fehlen zügige Einheiten. Ein Tempolauf pro Woche bringt Fortschritt."
                st.focus[2] > 0.15 -> "Viel sehr intensives Training – das kostet Erholung."
                else -> "Gut verteilt."
            }
            Lbl(hint)
        }
        CardBox(pad = 16.dp) {
            Lbl("VO₂max" + if (st.vo2Estimated) " · geschätzt aus Ruhepuls und Alter" else "")
            T(st.vo2?.de(1) ?: "–", 28, FontWeight.Bold)
            st.vo2?.let { v ->
                val a = Insights.age(d.settings) ?: 35
                val norm = (if (d.settings.sex == "Weiblich") 43.0 else 50.0) - 0.35 * (a - 20)
                Lbl(when { v >= norm + 8 -> "Hervorragend für dein Alter"; v >= norm + 3 -> "Gut für dein Alter"; v >= norm - 3 -> "Durchschnittlich für dein Alter"; else -> "Unter dem Schnitt für dein Alter" })
            }
            if (Insights.age(d.settings) == null) Lbl("Trag dein Geburtsjahr in den Einstellungen ein, dann werden Zonen und VO₂max genauer.", p.warn)
        }
    }
}

// ================= Stress (Gesundheit)
@Composable
fun StressCard(d: AppData, nav: Nav, modifier: Modifier = Modifier) {
    val p = LocalPal.current
    val s = remember(d) { Insights.stress(d) }
    if (s.stressMin == null && s.resilience == null) return
    CardBox(modifier, onClick = { nav.go("stress") }, pad = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Lbl("Stress tagsüber")
                T(s.dayText, 16, FontWeight.SemiBold)
                Spacer(Modifier.height(8.dp))
                StressBar(s.stressMin, s.recoveryMin)
                Spacer(Modifier.height(6.dp))
                Row {
                    Lbl("Stress ${s.stressMin?.roundToInt() ?: 0} min", p.warn, Modifier.weight(1f))
                    Lbl("Erholung ${s.recoveryMin?.roundToInt() ?: 0} min", p.blue)
                }
            }
        }
        if (s.resilience != null || s.cumulative != null) {
            Spacer(Modifier.height(10.dp))
            Row {
                Column(Modifier.weight(1f)) { Lbl("Resilienz"); T(s.resilience ?: "–", 15, FontWeight.SemiBold) }
                Column(Modifier.weight(1f)) { Lbl("Kumulativer Stress"); T(s.cumulative ?: "–", 15, FontWeight.SemiBold, if (s.cumulative == "Hoch" || s.cumulative == "Erhöht") p.warn else p.text) }
            }
        }
    }
}

@Composable
fun StressBar(stress: Double?, rec: Double?) {
    val p = LocalPal.current
    val a = (stress ?: 0.0).toFloat(); val b = (rec ?: 0.0).toFloat()
    Row(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(p.line)) {
        if (a + b > 0) {
            Box(Modifier.weight(a.coerceAtLeast(0.01f)).fillMaxHeight().background(p.warn))
            Box(Modifier.weight(b.coerceAtLeast(0.01f)).fillMaxHeight().background(p.blue))
        }
    }
}

@Composable
fun StressScreen(d: AppData, nav: Nav) {
    val p = LocalPal.current
    val s = remember(d) { Insights.stress(d) }
    val days = (6L downTo 0L).map { LocalDate.now().minusDays(it) }
    Page {
        BackRow("Gesundheit", nav.back)
        H1("Stress")
        StressCard(d, nav)
        BigButton("Atemübung starten") { nav.go("atem:" + if ((s.stressMin ?: 0.0) > (s.recoveryMin ?: 0.0)) "Entspannen" else "Fokus") }
        CardBox(pad = 14.dp) {
            Lbl("Stressminuten der letzten 7 Tage")
            Spacer(Modifier.height(8.dp))
            Bars(days.map { d.day(it.toString()).stressMin }, days.map { if (it == LocalDate.now()) "Heute" else it.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.GERMANY).take(2) }, p.warn, prev = days.map { d.day(it.toString()).recoveryMin }, height = 90.dp)
            Lbl("Orange: Stress · hinterlegt: Erholung")
        }
        CardBox(pad = 16.dp) {
            Lbl("Resilienz · 14 Tage")
            T(s.resilience ?: "Noch zu wenig Daten", 22, FontWeight.Bold)
            s.resilienceScore?.let { Bar(it / 100f, p.accent) }
            Spacer(Modifier.height(4.dp))
            Lbl("Wie gut du Belastung wegsteckst: Verhältnis von Erholung zu Stress tagsüber und wie erholsam du schläfst. Stufen: Eingeschränkt, Angemessen, Solide, Stark, Außergewöhnlich.")
        }
        CardBox(pad = 16.dp, border = if (s.cumulative == "Hoch" || s.cumulative == "Erhöht") p.warn else null) {
            Lbl("Kumulativer Stress · 4 Wochen")
            T(s.cumulative ?: "Noch zu wenig Daten", 22, FontWeight.Bold)
            s.cumulativeScore?.let { Bar(it / 100f, if (it >= 55) p.warn else p.accent) }
            Spacer(Modifier.height(4.dp))
            Lbl(s.cumulativeText)
            Lbl("Vergleicht Ruhepuls, HRV, Stressminuten und Schlaf der letzten vier Wochen mit den vier Wochen davor.")
        }
        Lbl("Stress zählt nur, wenn dein Puls in Ruhe deutlich über deinem Ruhepuls liegt – Bewegung und Training werden herausgerechnet.")
    }
}

// ================= Atemübung
data class BreathMode(val name: String, val sub: String, val phases: List<Pair<String, Int>>)
val BREATH = listOf(
    BreathMode("Entspannen", "Ein 4, aus 6 Sekunden · senkt den Puls", listOf("Einatmen" to 4, "Ausatmen" to 6)),
    BreathMode("Einschlafen", "4-7-8 · vor dem Schlafen", listOf("Einatmen" to 4, "Halten" to 7, "Ausatmen" to 8)),
    BreathMode("Fokus", "Box-Atmung 4-4-4-4", listOf("Einatmen" to 4, "Halten" to 4, "Ausatmen" to 4, "Halten " to 4)),
    BreathMode("Wach werden", "Ein 4, halten 2, aus 2 · macht munter", listOf("Einatmen" to 4, "Halten" to 2, "Ausatmen" to 2)),
)

@Composable
fun BreathScreen(start: String, nav: Nav) {
    val p = LocalPal.current
    val ctx = LocalContext.current
    var mode by remember { mutableStateOf(BREATH.firstOrNull { it.name == start } ?: BREATH[0]) }
    var minutes by remember { mutableStateOf(3) }
    var running by remember { mutableStateOf(false) }
    var phase by remember { mutableStateOf("Bereit") }
    var left by remember { mutableStateOf(0) }
    val scale = remember { Animatable(0.55f) }
    LaunchedEffect(running, mode) {
        if (!running) { scale.animateTo(0.55f, tween(600)); phase = "Bereit"; return@LaunchedEffect }
        val end = System.currentTimeMillis() + minutes * 60_000L
        while (isActive && System.currentTimeMillis() < end) {
            for ((name, sec) in mode.phases) {
                phase = name.trim(); vibrate(ctx, if (name.startsWith("Ein")) 40 else 20)
                left = ((end - System.currentTimeMillis()) / 1000).toInt()
                val target = when { name.startsWith("Ein") -> 1f; name.startsWith("Aus") -> 0.55f; else -> scale.value }
                if (target != scale.value) scale.animateTo(target, tween(sec * 1000, easing = LinearEasing)) else delay(sec * 1000L)
            }
        }
        running = false; phase = "Geschafft"; vibrate(ctx, 120)
    }
    Page {
        BackRow("Zurück", nav.back)
        H1("Atemübung")
        if (!running) Pills(BREATH.map { it.name }, { it == mode.name }) { n -> mode = BREATH.first { it.name == n } }
        Lbl(mode.sub)
        Box(Modifier.fillMaxWidth().height(320.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(280.dp).scale(scale.value).clip(RoundedCornerShape(140.dp)).background(p.accent.copy(alpha = 0.25f)))
            Box(Modifier.size(200.dp).scale(scale.value).clip(RoundedCornerShape(100.dp)).background(p.accent.copy(alpha = 0.55f)))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                T(phase, 26, FontWeight.Bold)
                if (running) Lbl("noch ${left / 60}:${"%02d".format(left % 60)}")
            }
        }
        if (!running) Pills(listOf("1 min", "3 min", "5 min", "10 min"), { it == "$minutes min" }) { minutes = it.substringBefore(" ").toInt() }
        BigButton(if (running) "Beenden" else "Starten") { running = !running }
        Lbl("Das Handy vibriert bei jedem Wechsel – du kannst die Augen schließen.")
    }
}

fun vibrate(ctx: android.content.Context, ms: Long) {
    try {
        val v = if (android.os.Build.VERSION.SDK_INT >= 31) (ctx.getSystemService(android.os.VibratorManager::class.java)).defaultVibrator else @Suppress("DEPRECATION") (ctx.getSystemService(android.content.Context.VIBRATOR_SERVICE) as android.os.Vibrator)
        v.vibrate(android.os.VibrationEffect.createOneShot(ms, android.os.VibrationEffect.DEFAULT_AMPLITUDE))
    } catch (_: Exception) { }
}

// ================= Schlafenszeit
@Composable
fun BedtimeCard(d: AppData, modifier: Modifier = Modifier, nav: Nav? = null) {
    val p = LocalPal.current
    val b = remember(d) { Insights.bedtime(d) } ?: return
    CardBox(modifier, onClick = nav?.let { n -> { n.go("schlaf") } }, pad = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Lbl("Ideale Schlafenszeit heute")
                T("${Insights.clock(b.from)} – ${Insights.clock(b.to)}", 22, FontWeight.Bold, p.blue)
                Lbl("Für ${hm(b.need)} Std. Schlaf bis ${Insights.clock(b.wake)}" + if (b.debt >= 10) " · inkl. ${b.debt.roundToInt()} min Schlafschuld" else "")
            }
        }
    }
}

// ================= Tagebuch
@Composable
fun JournalCard(vm: MainVm, d: AppData, nav: Nav, modifier: Modifier = Modifier) {
    val y = dateMinus(today(), 1)
    if (d.journal.containsKey(y)) return
    var sel by remember { mutableStateOf(setOf<String>()) }
    CardBox(modifier, pad = 16.dp) {
        Lbl("Tagebuch")
        T("Was war gestern?", 16, FontWeight.SemiBold)
        Lbl("Tippe an, was zutrifft. Mit der Zeit zeigt die App, was deinen Schlaf und deine Tagesform verändert.")
        Spacer(Modifier.height(8.dp))
        Pills(Insights.HABITS.take(8), { it in sel }) { h -> sel = if (h in sel) sel - h else sel + h }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlineButton("Mehr", Modifier.weight(1f)) { nav.go("tagebuch") }
            BigButton(if (sel.isEmpty()) "Nichts davon" else "Speichern", Modifier.weight(1f)) { vm.update { it.copy(journal = it.journal + (y to sel.toList())) } }
        }
    }
}

@Composable
fun JournalScreen(vm: MainVm, d: AppData, nav: Nav) {
    val p = LocalPal.current
    var day by remember { mutableStateOf(dateMinus(today(), 1)) }
    val cur = d.journal[day].orEmpty()
    val eff = remember(d) { Insights.effects(d) }
    Page {
        BackRow("Gesundheit", nav.back)
        H1("Tagebuch")
        Segmented(listOf("Vorgestern", "Gestern", "Heute"), when (day) { today() -> "Heute"; dateMinus(today(), 2) -> "Vorgestern"; else -> "Gestern" }) {
            day = when (it) { "Heute" -> today(); "Vorgestern" -> dateMinus(today(), 2); else -> dateMinus(today(), 1) }
        }
        CardBox(pad = 14.dp) {
            Lbl(fmtDate(day))
            Spacer(Modifier.height(8.dp))
            Pills(Insights.HABITS, { it in cur }) { h -> vm.update { it.copy(journal = it.journal + (day to (if (h in cur) cur - h else cur + h))) } }
        }
        Lbl("Was es mit dir macht")
        if (eff.isEmpty()) Lbl("Sobald eine Gewohnheit an mindestens drei Tagen mit und drei Tagen ohne eingetragen ist, siehst du hier ihre Wirkung auf die folgende Nacht.")
        eff.forEach { e ->
            CardBox(pad = 14.dp) {
                Row { T(e.habit, 15, FontWeight.SemiBold, modifier = Modifier.weight(1f)); Lbl("${e.n} Tage") }
                Spacer(Modifier.height(4.dp))
                Row {
                    listOf(Triple("Tagesform", e.form, 0), Triple("Schlafwert", e.sleep, 0), Triple("HRV", e.hrv, 0)).forEach { (n, v, _) ->
                        Column(Modifier.weight(1f)) { Lbl(n); T(v?.let { sign(it) + if (n == "HRV") " ms" else "" } ?: "–", 16, FontWeight.Bold, if (v == null) p.muted else if (v >= 0) p.accentText else p.warn) }
                    }
                }
            }
        }
    }
}

// ================= Biologisches Alter
@Composable
fun BioAgeCard(d: AppData, nav: Nav, modifier: Modifier = Modifier) {
    val p = LocalPal.current
    val b = remember(d) { Insights.bioAge(d) } ?: return
    CardBox(modifier, onClick = { nav.go("bioalter") }, pad = 16.dp) {
        Lbl("Biologisches Alter")
        Row(verticalAlignment = Alignment.Bottom) {
            T(b.age.de(1), 30, FontWeight.Bold, if (b.age <= b.real) p.accentText else p.warn)
            T("  Jahre · ${sign(b.age - b.real, 1)} zu deinem Alter", 13, color = p.muted, modifier = Modifier.padding(bottom = 5.dp))
        }
        b.pace?.let { Lbl("Alterungstempo ${it.de(1)}× – " + when { it < 0.9 -> "du wirst gerade langsamer älter"; it <= 1.1 -> "im normalen Tempo"; else -> "gerade schneller als normal" }) }
    }
}

@Composable
fun BioAgeScreen(d: AppData, nav: Nav) {
    val p = LocalPal.current
    val b = remember(d) { Insights.bioAge(d) }
    Page {
        BackRow("Gesundheit", nav.back)
        H1("Biologisches Alter")
        BioAgeCard(d, nav)
        if (b != null) {
            Lbl("Was dich jünger oder älter macht (letzte 30 Tage)")
            CardBox(pad = 12.dp) {
                b.parts.forEachIndexed { i, a ->
                    Row2(a.name, sign(a.years, 1) + " J.", i == b.parts.size - 1, a.value, if (a.years <= 0) p.accentText else p.warn)
                }
            }
            b.pace?.let {
                CardBox(pad = 14.dp) {
                    Lbl("Alterungstempo")
                    T("${it.de(1)}×", 24, FontWeight.Bold)
                    Bar((it / 3).toFloat(), if (it <= 1) p.accent else p.warn)
                    Lbl("1,0× heißt: ein Jahr pro Jahr. Vergleicht die letzten 30 Tage mit den 30 Tagen davor.")
                }
            }
        }
        Lbl("Schätzung aus Herz, Fitness, Schlaf, Bewegung und Körperwerten nach dem Vorbild von Whoop Healthspan. Keine medizinische Aussage.")
    }
}

// ================= Laborwerte
@Composable
fun LabsCard(d: AppData, nav: Nav, modifier: Modifier = Modifier) {
    val p = LocalPal.current
    val bp = (0L..30L).firstNotNullOfOrNull { n -> d.day(dateMinus(today(), n)).let { x -> x.bpSys?.let { it to x.bpDia } } }
        ?: d.labs.filter { it.key == "Blutdruck" }.maxByOrNull { it.date }?.let { it.value to it.value2 }
    val latest = d.labs.groupBy { it.key }.mapValues { e -> e.value.maxBy { it.date } }
    if (bp == null && latest.isEmpty()) return
    val warn = latest.count { (k, l) -> Insights.LABS.firstOrNull { it.key == k }?.let { Insights.labStatus(it, l.value, l.value2) > 0 } == true }
    CardBox(modifier, onClick = { nav.go("labor") }, pad = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Lbl("Laborwerte und Blutdruck")
                T(if (bp != null) "${bp.first.roundToInt()}/${bp.second?.roundToInt() ?: "–"} mmHg" else if (latest.isEmpty()) "Noch nichts eingetragen" else "${latest.size} Werte", 16, FontWeight.SemiBold)
                if (warn > 0) Lbl("$warn außerhalb des Zielbereichs", p.warn)
            }
            T("›", 22, FontWeight.SemiBold, p.muted)
        }
    }
}

@Composable
fun LabsScreen(vm: MainVm, d: AppData, nav: Nav) {
    val p = LocalPal.current
    var key by remember { mutableStateOf("Blutdruck") }
    var v1 by remember { mutableStateOf("") }
    var v2 by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(today()) }
    val def = Insights.LABS.first { it.key == key }
    Page {
        BackRow("Gesundheit", nav.back)
        H1("Laborwerte")
        Lbl("Werte vom Arzt oder Blutdruckmessgerät. Blutdruck aus Health Connect wird automatisch übernommen.")
        CardBox(pad = 14.dp) {
            T("Neuer Wert", 15, FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Pills(Insights.LABS.map { it.key }, { it == key }) { key = it; v1 = ""; v2 = "" }
            Spacer(Modifier.height(8.dp))
            Lbl(def.hint)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(if (def.two) "Systolisch" else "Wert in ${def.unit}", v1, { v1 = it }, Modifier.weight(1f), KeyboardType.Decimal)
                if (def.two) Field("Diastolisch", v2, { v2 = it }, Modifier.weight(1f), KeyboardType.Decimal)
            }
            Field("Datum (JJJJ-MM-TT)", date, { date = it })
            Spacer(Modifier.height(8.dp))
            BigButton("Speichern", enabled = parseDe(v1) != null && runCatching { LocalDate.parse(date) }.isSuccess) {
                val l = Lab(date, key, parseDe(v1)!!, parseDe(v2))
                vm.update { it.copy(labs = it.labs + l) }; v1 = ""; v2 = ""; vm.toast = "$key gespeichert"
            }
        }
        val hcBp = (0L..89L).mapNotNull { n -> val x = d.day(dateMinus(today(), n)); x.bpSys?.let { Lab(x.date, "Blutdruck", it, x.bpDia) } }
        val all = (d.labs + hcBp).groupBy { it.key }
        Insights.LABS.filter { all.containsKey(it.key) }.forEach { df ->
            val list = all[df.key]!!.sortedByDescending { it.date }
            val l = list.first()
            val st = Insights.labStatus(df, l.value, l.value2)
            CardBox(pad = 14.dp, border = if (st == 2) p.warn else null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        T(df.key, 15, FontWeight.SemiBold)
                        Lbl(fmtDate(l.date) + " · " + df.hint)
                    }
                    T((if (df.two) "${l.value.roundToInt()}/${l.value2?.roundToInt() ?: "–"}" else l.value.de(1)) + " " + df.unit, 16, FontWeight.Bold,
                        when (st) { 0 -> p.accentText; 1 -> p.text; else -> p.warn })
                }
                if (list.size > 1) Lbl("Vorher: " + list.drop(1).take(3).joinToString(" · ") { (if (df.two) "${it.value.roundToInt()}/${it.value2?.roundToInt()}" else it.value.de(1)) + " (" + it.date.substring(5).replace('-', '.') + ")" })
                if (d.labs.contains(l)) Lbl("Löschen", p.muted, Modifier.clickable { vm.update { it.copy(labs = it.labs - l) } }.padding(top = 6.dp))
            }
        }
        Lbl("Zielbereiche sind allgemeine Richtwerte für Erwachsene. Bei auffälligen Werten mit deiner Ärztin oder deinem Arzt sprechen.")
    }
}

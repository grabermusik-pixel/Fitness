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
fun StrainScale(s: Double?, tg: Insights.StrainTarget) {
    val p = LocalPal.current
    Canvas(Modifier.fillMaxWidth().height(14.dp)) {
        val w = size.width; val y = size.height / 2; val sw = 6.dp.toPx()
        drawLine(p.line, Offset(0f, y), Offset(w, y), sw, StrokeCap.Round)
        drawLine(p.accent, Offset((tg.low / 21 * w).toFloat(), y), Offset((tg.high / 21 * w).toFloat(), y), sw, StrokeCap.Round)
        if (s != null) drawCircle(p.text, 6.dp.toPx(), Offset((s / 21 * w).toFloat().coerceIn(6f, w - 6f), y))
    }
}

/** Wie der heutige Tag auf gestern antwortet und was die App dafür gelernt hat. */
@Composable
fun BalanceCard(d: AppData) {
    val x = rememberAsync(d) { Balance.text(d) to Balance.insight(d) } ?: return
    CardBox(pad = 16.dp) {
        T("Ausgleich zum Vortag", 16, FontWeight.SemiBold)
        T(x.first ?: if (d.settings.adaptGoals) "Kein Ausgleich nötig – es bleibt beim normalen Tagesziel." else "Aus, weil deine Ziele fest eingestellt sind.", 14, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(6.dp)); Lbl(x.second)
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
    // Während der Atemübung bleibt der Bildschirm an
    val keepView = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(Unit) { keepView.keepScreenOn = true; onDispose { keepView.keepScreenOn = false } }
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

// ================= Tagebuch
@Composable
fun JournalCard(vm: MainVm, d: AppData, nav: Nav, modifier: Modifier = Modifier) {
    val y = dateMinus(Situ.currentDate(d), 1)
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
        if (eff.isEmpty()) Lbl("Hier erscheint, was sich bei dir deutlich auswirkt. Dafür braucht es je Gewohnheit mindestens vier Tage mit und vier ohne. Kleine Unterschiede zeigt die App nicht, sie können Zufall sein.")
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

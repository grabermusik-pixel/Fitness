package com.grabermusik.fitness.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.grabermusik.fitness.*
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

// ================= Herz
@Composable
fun HeartCard(d: AppData, nav: Nav, modifier: Modifier = Modifier) {
    val p = LocalPal.current
    val h = remember(d) { Heart.compute(d) } ?: return
    CardBox(modifier, onClick = { nav.go("herz") }, pad = 16.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ring(h.score / 100f, if (h.score >= 70) p.accent else p.warn, 72.dp, 8.dp) { T("${h.score}", 20, FontWeight.Bold) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Lbl("Herzgesundheit"); T(h.label, 17, FontWeight.SemiBold)
                h.dip?.let { Lbl("Puls sinkt nachts um ${it.roundToInt()} %") }
            }
        }
    }
}

@Composable
fun HeartScreen(d: AppData, nav: Nav) {
    val p = LocalPal.current
    val h = remember(d) { Heart.compute(d) }
    Page {
        BackRow("Gesundheit", nav.back)
        H1("Herz")
        if (h == null) { Lbl("Für den Herzwert braucht die App Ruhepuls, HRV und ein paar Tage Tagespuls."); return@Page }
        HeartCard(d, nav)
        CardBox(pad = 12.dp) {
            h.parts.forEachIndexed { i, pt ->
                Column(Modifier.padding(vertical = 6.dp)) {
                    Row { T(pt.name, 14, FontWeight.SemiBold, modifier = Modifier.weight(1f)); T("${pt.score}", 14, FontWeight.Bold, if (pt.score >= 70) p.accentText else p.warn) }
                    Lbl(pt.value); Spacer(Modifier.height(4.dp)); Bar(pt.score / 100f, if (pt.score >= 70) p.accent else p.warn, 4.dp)
                    pt.tip?.let { Spacer(Modifier.height(4.dp)); T(it, 13, color = p.accentText) }
                }
            }
        }
        Lbl("Nach dem Vorbild von Samsungs Gefäßbelastung und Heart Health Score: nächtliches Absinken des Pulses, Ruhepuls, HRV, VO₂max, Blutdruck, Bauchfett und Ausdauer. Keine medizinische Diagnose.")
    }
}

// ================= Beschwerden
@Composable
fun SymptomWarningCard(d: AppData, nav: Nav, modifier: Modifier = Modifier) {
    val p = LocalPal.current
    val w = remember(d) { Symptoms.warning(d) } ?: return
    CardBox(modifier, onClick = { nav.go("beschwerden") }, pad = 16.dp, border = p.warn) {
        Lbl("Frühwarnung · ${w.similarity} % ähnlich", p.warn); T("Muster wie vor „${w.symptom}“", 16, FontWeight.SemiBold); T(w.text, 13)
    }
}

@Composable
fun SymptomsScreen(vm: MainVm, d: AppData, nav: Nav) {
    var day by remember { mutableStateOf(today()) }
    val cur = d.symptoms[day].orEmpty()
    val pats = remember(d) { Symptoms.patterns(d) }
    Page {
        BackRow("Gesundheit", nav.back)
        H1("Beschwerden")
        SymptomWarningCard(d, nav)
        Segmented(listOf("Gestern", "Heute"), if (day == today()) "Heute" else "Gestern") { day = if (it == "Heute") today() else dateMinus(today(), 1) }
        CardBox(pad = 14.dp) {
            Lbl("Was hast du?")
            Spacer(Modifier.height(8.dp))
            Pills(Symptoms.LIST, { it in cur }) { s -> vm.update { a -> val l = a.symptoms[day].orEmpty(); a.copy(symptoms = a.symptoms + (day to if (s in l) l - s else l + s)) } }
        }
        if (pats.isNotEmpty()) Lbl("Was die App gelernt hat")
        pats.forEach { pt -> CardBox(pad = 14.dp) { T(pt.symptom, 15, FontWeight.SemiBold); Lbl("${pt.n} Episoden"); T(pt.text, 13) } }
        val hist = d.symptoms.filter { it.value.isNotEmpty() }.toSortedMap(compareByDescending { it }).entries.take(10)
        if (hist.isNotEmpty()) CardBox(pad = 12.dp) { Lbl("Verlauf"); hist.forEachIndexed { i, (k, v) -> Row2(fmtDate(k), v.joinToString(", "), i == hist.size - 1) } }
        Lbl("Ab zwei Episoden einer Beschwerde lernt die App, wie sich Ruhepuls, HRV, Temperatur und Atmung vorher verändern, und warnt, wenn das Muster wieder auftaucht.")
    }
}

// ================= Jetlag
@Composable
fun JetlagCard(d: AppData, nav: Nav, modifier: Modifier = Modifier) {
    val p = LocalPal.current
    val t = d.trip ?: return
    if (!Jetlag.active(t)) return
    val i = Jetlag.dayIndex(t)
    val plan = remember(d) { Jetlag.plan(d, t) }
    val today = plan.firstOrNull { it.day == i } ?: return
    CardBox(modifier, onClick = { nav.go("jetlag") }, pad = 16.dp, border = p.blue) {
        Lbl(if (i < 0) "Reisevorbereitung · noch ${-i} Tag(e)" else "Jetlag-Plan · Tag ${i + 1} von ${Jetlag.daysNeeded(t)}", p.blue)
        T("Ins Bett ${today.bed} · aufstehen ${today.wake}", 16, FontWeight.SemiBold)
        Lbl("${today.light} · ${today.avoid}")
    }
}

@Composable
fun JetlagScreen(vm: MainVm, d: AppData, nav: Nav) {
    val p = LocalPal.current
    var zone by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.now().plusDays(3).toString()) }
    val t = d.trip
    Page {
        BackRow("Gesundheit", nav.back)
        H1("Jetlag")
        if (t != null && Jetlag.active(t)) {
            T("${if (t.deltaH > 0) "Richtung Osten" else "Richtung Westen"}: ${abs(t.deltaH).de(0)} Std. Zeitunterschied", 16, FontWeight.SemiBold)
            Lbl("Etwa ${Jetlag.daysNeeded(t)} Tage bis dein Körper umgestellt ist.")
            Jetlag.plan(d, t).forEach { dp ->
                val now = dp.day == Jetlag.dayIndex(t)
                CardBox(pad = 14.dp, border = if (now) p.accent else null) {
                    Lbl(if (dp.day < 0) "${-dp.day} Tag(e) vor der Reise" else "Tag ${dp.day + 1}" + if (now) " · heute" else "")
                    T("Ins Bett ${dp.bed} · aufstehen ${dp.wake}", 15, FontWeight.SemiBold)
                    Lbl("☀ ${dp.light}"); Lbl("✕ ${dp.avoid}"); Lbl("☕ ${dp.caffeine}"); Lbl("🏃 ${dp.training}")
                }
            }
            OutlineButton("Plan beenden") { vm.update { it.copy(trip = null) } }
        } else Lbl("Gerade keine Reise. Wechselt dein Handy die Zeitzone um mindestens 2 Stunden, startet der Plan automatisch.")
        CardBox(pad = 14.dp) {
            T("Reise vorab planen", 15, FontWeight.SemiBold)
            Lbl("Zielzone, z. B. America/New_York, Asia/Bangkok, Europe/London")
            Field("Zeitzone", zone, { zone = it })
            Field("Abreise (JJJJ-MM-TT)", date, { date = it })
            BigButton("Plan anlegen", enabled = runCatching { java.time.ZoneId.of(zone.trim()); LocalDate.parse(date) }.isSuccess) {
                val here = java.time.ZoneId.systemDefault().id
                val delta = Jetlag.offsetH(zone.trim()) - Jetlag.offsetH(here)
                if (abs(delta) < 2) vm.toast = "Unter 2 Stunden Unterschied – kein Plan nötig"
                else vm.update { it.copy(trip = Trip(date, here, zone.trim(), delta, planned = true)) }
            }
        }
        Lbl("Licht ist der stärkste Taktgeber: Nach Osten hilft Morgenlicht, nach Westen Abendlicht. Nach Osten stellt sich der Körper um etwa 1 Stunde pro Tag um, nach Westen um etwa 1,5.")
    }
}

// ================= Abzeichen
@Composable
fun BadgesSection(d: AppData, nav: Nav) {
    val p = LocalPal.current
    val st = remember(d) { Badges.streaks(d) }
    val ch = remember(d) { Badges.challenge(d) }
    val bs = remember(d) { Badges.all(d) }
    CardBox(onClick = { nav.go("abzeichen") }, pad = 14.dp) {
        Lbl("Monats-Challenge"); T(ch.title, 16, FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp)); Bar((ch.have / ch.target).toFloat())
        Lbl("${ch.have.de(if (ch.unit == "km") 1 else 0)} von ${ch.target.de(0)} ${ch.unit}")
    }
    if (st.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        st.take(3).forEach { s -> CardBox(Modifier.weight(1f), onClick = { nav.go("abzeichen") }, pad = 12.dp) { T("🔥 ${s.days}", 20, FontWeight.Bold); Lbl(s.name) } }
    }
    Lbl("${bs.count { it.earned != null }} von ${bs.size} Abzeichen · alle ansehen ›", p.accentText, Modifier.clickable { nav.go("abzeichen") }.padding(vertical = 6.dp))
}

@Composable
fun BadgesScreen(d: AppData, nav: Nav) {
    val p = LocalPal.current
    val st = remember(d) { Badges.streaks(d) }
    val bs = remember(d) { Badges.all(d) }
    val ch = remember(d) { Badges.challenge(d) }
    Page {
        BackRow("Ziele", nav.back)
        H1("Abzeichen")
        CardBox(pad = 14.dp, border = if (ch.have >= ch.target) p.accent else null) {
            Lbl("Monats-Challenge"); T(ch.title, 17, FontWeight.SemiBold); Lbl(ch.text)
            Spacer(Modifier.height(6.dp)); Bar((ch.have / ch.target).toFloat()); Lbl("${ch.have.de(if (ch.unit == "km") 1 else 0)} von ${ch.target.de(0)} ${ch.unit}")
        }
        if (st.isNotEmpty()) CardBox(pad = 12.dp) { Lbl("Serien"); st.forEachIndexed { i, s -> Row2(s.name, "${s.days} ${s.unit}", i == st.size - 1, "Rekord ${s.best}" + if (s.todayOpen) " · heute noch offen" else "") } }
        bs.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { b ->
                    CardBox(Modifier.weight(1f), pad = 12.dp, border = if (b.earned != null) p.accent else null) {
                        Box(Modifier.size(44.dp).clip(RoundedCornerShape(22.dp)).background(if (b.earned != null) p.accent else p.line), contentAlignment = Alignment.Center) {
                            T(if (b.earned != null) "★" else "${(b.progress * 100).roundToInt()}%", if (b.earned != null) 20 else 11, FontWeight.Bold, if (b.earned != null) p.onAccent else p.muted)
                        }
                        Spacer(Modifier.height(6.dp)); T(b.title, 14, FontWeight.SemiBold); Lbl(b.text)
                        b.earned?.let { Lbl(fmtDate(it), p.accentText) }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

// ================= Frag deine Daten
@Composable
fun AskCard(nav: Nav, modifier: Modifier = Modifier) {
    val p = LocalPal.current
    Row(modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(26.dp)).background(p.card).clickable { nav.go("frag") }.padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        T("✦", 16, FontWeight.Bold, p.accentText); Spacer(Modifier.width(10.dp)); T("Frag deine Daten …", 15, color = p.muted)
    }
}

@Composable
fun AskScreen(d: AppData, nav: Nav, act: Actions? = null) {
    val p = LocalPal.current
    var q by rememberSaveable { mutableStateOf("") }
    val chat = remember { mutableStateListOf<Pair<String, String>>() }
    fun send(text: String) { if (text.isBlank()) return; chat.add(text to Ask.answer(text, d)); q = "" }
    Page {
        BackRow("Zurück", nav.back)
        H1("Frag deine Daten")
        if (chat.isEmpty()) {
            Lbl("Beispiele – antippen:")
            Ask.EXAMPLES.forEach { ex -> Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.card).clickable { send(ex) }.padding(14.dp)) { T(ex, 14) } }
        }
        chat.forEach { (a, b) ->
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) { Box(Modifier.fillMaxWidth(0.85f).clip(RoundedCornerShape(18.dp)).background(p.accent).padding(12.dp)) { T(a, 14, color = p.onAccent) } }
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(p.card).padding(14.dp)) { T(b, 14) }
        }
        Field("Deine Frage", q, { q = it })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (act != null) OutlineButton("🎤 Sprechen", Modifier.weight(1f)) { act.speak { said -> send(said) } }
            BigButton("Fragen", Modifier.weight(1f), enabled = q.isNotBlank()) { send(q) }
        }
        Lbl("Die Antworten kommen aus deinen eigenen Werten und laufen nur auf dem Handy.")
    }
}

package com.grabermusik.fitness.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.grabermusik.fitness.*
import java.time.LocalDate

@Composable
fun RunCoachCard(d: AppData, nav: Nav) {
    val p = LocalPal.current
    if (d.settings.runGoal.isBlank()) {
        CardBox(onClick = { nav.go("laufcoach") }, pad = 14.dp) { T("Lauf-Coach", 15, FontWeight.SemiBold); Lbl("Ziel wählen – die App plant strukturierte Läufe mit Zieltempo, die Uhr führt dich mit Ansagen durch.") }
        return
    }
    val s = remember(d) { RunCoach.today(d) }
    CardBox(onClick = { nav.go("laufcoach") }, pad = 14.dp, border = if (s != null) p.accent else null) {
        Lbl("Lauf-Coach · ${d.settings.runGoal}")
        if (s == null) T(if (RunCoach.week(d).any { it.first == LocalDate.now().dayOfWeek }) "Heute Ruhetag – deine Tagesform braucht Erholung" else "Heute kein Lauf geplant", 15, FontWeight.SemiBold)
        else { T(s.title, 16, FontWeight.SemiBold); Lbl(s.text); Lbl("Auf der Uhr: Training › Lauf-Coach", p.accentText) }
    }
}

@Composable
fun RunCoachScreen(vm: MainVm, d: AppData, nav: Nav) {
    val p = LocalPal.current
    val (p5, src) = remember(d) { RunCoach.pace5k(d) }
    val pc = RunCoach.paces(p5)
    val wk = remember(d) { RunCoach.week(d) }
    val today = remember(d) { RunCoach.today(d) }
    Page {
        BackRow("Fitness", nav.back)
        H1("Lauf-Coach")
        Lbl("Ziel")
        Pills(RunCoach.GOALS, { it == d.settings.runGoal }) { g -> vm.update { it.copy(settings = it.settings.copy(runGoal = g, runStart = if (it.settings.runStart.isBlank() || it.settings.runGoal != g) today() else it.settings.runStart)) } }
        if (d.settings.runGoal.isNotBlank()) {
            Stepper("Läufe pro Woche", null, "${d.settings.runDays}", { vm.update { it.copy(settings = it.settings.copy(runDays = (it.settings.runDays - 1).coerceAtLeast(2))) } }, { vm.update { it.copy(settings = it.settings.copy(runDays = (it.settings.runDays + 1).coerceAtMost(5))) } })
            Toggle("Sprachansagen", "Kilometer, Tempo, Intervalle und Bestmarken – auf Uhr und Handy", d.settings.voice) { v -> vm.update { it.copy(settings = it.settings.copy(voice = v)) } }
        }
        CardBox(pad = 14.dp) {
            Lbl("Deine Form · $src")
            T("5 km in etwa ${RunCoach.fmtPace(p5 * 5)}", 18, FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            listOf("Locker" to pc.easy, "Langer Lauf" to pc.long, "Tempo" to pc.tempo, "1000-m-Intervalle" to pc.k1, "400-m-Intervalle" to pc.m400).forEachIndexed { i, (n, r) ->
                Row2(n, "${RunCoach.fmtPace(r.first)}–${RunCoach.fmtPace(r.second)} /km", i == 4)
            }
        }
        if (today == null && wk.any { it.first == LocalDate.now().dayOfWeek }) Lbl("Heute fällt der Lauf aus: Deine Tagesform ist zu niedrig. Erholung bringt dich mehr voran.", p.warn)
        wk.forEach { (day, s) ->
            val isToday = day == LocalDate.now().dayOfWeek
            CardBox(pad = 14.dp, border = if (isToday) p.accent else null) {
                Lbl(day.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.GERMANY) + if (isToday) " · heute" else "")
                val shown = if (isToday && today != null) today else s
                T(shown.title, 16, FontWeight.SemiBold); Lbl(shown.text)
                Spacer(Modifier.height(6.dp))
                shown.steps.forEach { st -> Lbl("• " + RunCoach.describe(st)) }
            }
        }
        if (wk.isNotEmpty()) Lbl("Der Plan steigert sich jede Woche um etwa 8 %, jede vierte Woche ist leichter. Das Zieltempo passt sich nach jedem Lauf an deine Form an. Gestartet wird auf der Uhr unter Training › Lauf-Coach.")
    }
}

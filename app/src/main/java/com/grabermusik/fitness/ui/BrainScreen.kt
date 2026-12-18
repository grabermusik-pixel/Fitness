package com.grabermusik.fitness.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.grabermusik.fitness.*
import kotlin.math.abs
import kotlin.math.roundToInt

private val BGood = Color(0xFF7FC8A9); private val BWarn = Color(0xFFE59A85); private val BMid = Color(0xFFD9C98A)
private fun num(v: Double) = (if (abs(v) >= 10) abs(v).roundToInt().toString() else ((abs(v) * 10).roundToInt() / 10.0).toString().replace('.', ','))
private fun signed(v: Double) = (if (v >= 0) "+" else "−") + num(v)

/** Startseite: das wichtigste Muster des Tages in einem Satz – Tippen öffnet die ganze Analyse. */
@Composable
fun BrainCard(vm: MainVm, d: AppData, nav: Nav) {
    val r = rememberAsync(d.days.size to d.day(today())) { Brain.analyze(d) } ?: return
    val f = r.findings.firstOrNull() ?: return
    // Gelesen oder weggeklickt: für heute ausblenden – erst ein neues Muster erscheint wieder
    val key = today() + "|" + f.title
    if (d.brainSeen == key) return
    fun seen() = vm.update { it.copy(brainSeen = key) }
    val col = when (f.level) { 2 -> BWarn; 1 -> BMid; else -> BGood }
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp).clip(RoundedCornerShape(22.dp)).background(Color.Black.copy(alpha = 0.38f))
        .border(1.dp, col.copy(alpha = 0.5f), RoundedCornerShape(22.dp)).clickable { seen(); nav.go("brain") }.padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            T("Heute erklärt", 12, FontWeight.SemiBold, col, Modifier.weight(1f)); T("Analyse ›", 12, color = Color.White.copy(alpha = 0.7f))
            Spacer(Modifier.width(10.dp))
            Box(Modifier.size(28.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Color.White.copy(alpha = 0.12f)).clickable { seen() }, contentAlignment = Alignment.Center) { T("✕", 12, color = Color.White) }
        }
        Spacer(Modifier.height(4.dp))
        T(f.title, 17, FontWeight.SemiBold, Color.White)
        T(f.text, 14, color = Color.White.copy(alpha = 0.85f), lh = 1.35f)
        val tg = androidx.compose.runtime.remember(d.days) { Insights.strainTarget(d, d.day(today()).form) }
        Spacer(Modifier.height(8.dp)); T("Belastung heute: ${tg.low.roundToInt()}–${tg.high.roundToInt()} · ${tg.text}", 13, FontWeight.Medium, col, lh = 1.3f)
        r.tomorrow?.let { Spacer(Modifier.height(4.dp)); T("Vorhersage Tagesform morgen: ${it.form}", 13, color = Color.White.copy(alpha = 0.75f)) }
    }
}

@Composable
fun BrainScreen(vm: MainVm, d: AppData, nav: Nav) {
    val p = LocalPal.current
    val r = rememberAsync(d) { Brain.analyze(d) }
    Page {
        BackRow("Zurück", nav.back)
        H1("Analyse")
        Lbl("Verknüpft alle Werte und lernt aus deinen eigenen Tagen. Läuft nur auf deinem Handy.")
        if (r == null) { Lbl("Rechne …"); return@Page }

        T("Heute erklärt", 13, FontWeight.SemiBold, p.muted, Modifier.padding(start = 4.dp, top = 6.dp))
        r.findings.forEach { f ->
            val col = when (f.level) { 2 -> BWarn; 1 -> BMid; else -> BGood }
            CardBox(pad = 14.dp, border = col, onClick = f.route?.let { rt -> { nav.go(rt) } }) {
                T(f.title, 16, FontWeight.SemiBold)
                T(f.text, 14, color = p.text.copy(alpha = 0.85f), lh = 1.4f)
                f.evidence.forEach { Lbl("• $it") }
            }
        }

        if (r.drivers.isNotEmpty()) {
            T("Was deine Tagesform heute bewegt hat", 13, FontWeight.SemiBold, p.muted, Modifier.padding(start = 4.dp, top = 6.dp))
            CardBox(pad = 14.dp) {
                r.drivers.take(6).forEach { x ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { T(x.name, 14, FontWeight.Medium); Lbl("gestern: ${x.value}") }
                        T("${signed(x.points)} Punkte", 14, FontWeight.SemiBold, if (x.points >= 0) BGood else BWarn)
                    }
                }
                Lbl("Beitrag gegenüber einem durchschnittlichen Tag.")
            }
        }

        r.tomorrow?.let { t ->
            T("Morgen", 13, FontWeight.SemiBold, p.muted, Modifier.padding(start = 4.dp, top = 6.dp))
            CardBox(pad = 14.dp) {
                Row(verticalAlignment = Alignment.Bottom) { T("${t.form}", 34, FontWeight.Light); Spacer(Modifier.width(8.dp)); Lbl("erwartete Tagesform · ${t.basis}", modifier = Modifier.padding(bottom = 8.dp)) }
                if (t.levers.isNotEmpty()) { Spacer(Modifier.height(6.dp)); T("Was daran dreht", 13, FontWeight.SemiBold) }
                t.levers.forEach { l -> Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) { T(l.text, 14, modifier = Modifier.weight(1f)); T("${signed(l.delta)} Punkte", 14, FontWeight.SemiBold, if (l.delta >= 0) BGood else BWarn) } }
            }
        }

        T("Was bei dir wirkt", 13, FontWeight.SemiBold, p.muted, Modifier.padding(start = 4.dp, top = 6.dp))
        if (r.links.isEmpty()) CardBox(pad = 14.dp) { Lbl("Noch keine gesicherten Zusammenhänge. Ein Zusammenhang zählt erst, wenn er neue Tage besser vorhersagt als dein Durchschnitt – dafür braucht es etwa drei Wochen Daten, mit Tagebuch geht es schneller.") }
        else r.links.groupBy { it.target }.forEach { (target, ls) ->
            CardBox(pad = 14.dp) {
                T("$target am nächsten Morgen", 15, FontWeight.SemiBold)
                ls.take(6).forEach { l -> Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { T(l.cause, 14); Lbl(l.perText) }
                    T("${signed(l.effect)} ${l.unit}", 14, FontWeight.SemiBold, if (l.good) BGood else BWarn) } }
                Lbl("Gelernt aus ${ls.first().n} Tagen.")
            }
        }

        T("Wie verlässlich ist das?", 13, FontWeight.SemiBold, p.muted, Modifier.padding(start = 4.dp, top = 6.dp))
        CardBox(pad = 14.dp) {
            r.fits.forEach { f -> Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                T(f.target.name, 14, modifier = Modifier.weight(1f))
                T(if (f.ok) "${(f.skill * 100).roundToInt()} % besser als Durchschnitt" else "noch nicht besser als Durchschnitt", 13, color = if (f.ok) BGood else p.muted) } }
            if (r.fits.isEmpty()) Lbl("Noch zu wenige Tage (mindestens 21).")
            r.accuracy?.let { a -> Spacer(Modifier.height(6.dp))
                Lbl("Selbstkontrolle: ${a.n} Vorhersagen geprüft, im Mittel ${num(a.mae)} Punkte daneben" + (if (a.naive > 0) " (einfach „morgen wie heute“: ${num(a.naive)})" else "") + ".") }
                ?: Lbl("Selbstkontrolle: Jede Vorhersage wird gespeichert und am nächsten Tag mit dem echten Wert verglichen. Ergebnis nach 5 Tagen.")
        }

        T("Datenqualität", 13, FontWeight.SemiBold, p.muted, Modifier.padding(start = 4.dp, top = 6.dp))
        CardBox(pad = 14.dp) { r.quality.forEach { q -> Row(Modifier.padding(vertical = 2.dp)) { T(if (q.ok) "✓" else "!", 14, FontWeight.Bold, if (q.ok) BGood else BMid); Spacer(Modifier.width(8.dp)); T(q.text, 13, color = p.text.copy(alpha = 0.85f)) } } }
    }
}

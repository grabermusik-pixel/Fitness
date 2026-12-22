package com.grabermusik.fitness

import java.time.DayOfWeek
import java.time.LocalDate
import com.grabermusik.fitness.ui.fmtDate
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * „Frag deine Daten“: versteht einfache Fragen auf Deutsch und beantwortet sie aus deinen eigenen Werten.
 * Läuft komplett auf dem Handy, ohne Internet.
 */
object Ask {
    val EXAMPLES = listOf("Warum war meine Tagesform gestern so schlecht?", "Wie habe ich heute geschlafen?", "Wann sollte ich heute ins Bett?", "Was beeinflusst meinen Schlaf?",
        "Wie war meine Woche?", "Wie viele Schritte diese Woche gegen letzte?", "Was war mein bester Schlafwert im Monat?", "Wie hoch war mein Ruhepuls gestern?", "Wann bewege ich mich am meisten?", "Wie fit ist mein Herz?", "Bin ich überlastet?", "Wie entwickelt sich mein Gewicht?")

    internal fun findDate(q: String, d: AppData): LocalDate? {
        // Nach Mitternacht läuft dein Tag weiter: „gestern“ ist dann vorgestern im Kalender
        val now = LocalDate.now(); val t = LocalDate.parse(Situ.currentDate(d))
        if ("vorgestern" in q) return t.minusDays(2)
        if ("gestern" in q) return t.minusDays(1)
        if ("heute" in q || "heut" in q) return now
        val days = mapOf("montag" to DayOfWeek.MONDAY, "dienstag" to DayOfWeek.TUESDAY, "mittwoch" to DayOfWeek.WEDNESDAY, "donnerstag" to DayOfWeek.THURSDAY, "freitag" to DayOfWeek.FRIDAY, "samstag" to DayOfWeek.SATURDAY, "sonntag" to DayOfWeek.SUNDAY)
        days.entries.firstOrNull { it.key in q }?.let { (_, dw) -> var x = t.minusDays(1); while (x.dayOfWeek != dw) x = x.minusDays(1); return x }
        Regex("(\\d{1,2})\\.(\\d{1,2})\\.?").find(q)?.let { m -> return try { LocalDate.of(t.year, m.groupValues[2].toInt(), m.groupValues[1].toInt()).let { if (it.isAfter(t)) it.minusYears(1) else it } } catch (e: Exception) { null } }
        return null
    }

    private fun name(x: LocalDate) = when (x) { LocalDate.now() -> "Heute"; LocalDate.now().minusDays(1) -> "Gestern"; else -> x.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.GERMANY) + ", " + x.dayOfMonth + "." + x.monthValue + "." }

    internal val METRIC_WORDS = listOf("schritt" to "Schritte", "ruhepuls" to "Ruhepuls", "hrv" to "HRV", "kalorien" to "Aktive Kalorien", "kilometer" to "Distanz", "distanz" to "Distanz", "strecke" to "Distanz",
        "etagen" to "Etagen", "stockwerk" to "Etagen", "belastung" to "Belastung", "tagesform" to "Tagesform", "schlafwert" to "Schlafwert", "energie" to "Energie", "körperfett" to "Körperfett", "gewicht" to "Gewicht",
        "atmung" to "Atmung", "temperatur" to "Temperatur", "stress" to "Stress", "geschlafen" to "Schlaf", "schlaf" to "Schlaf", "aktive minuten" to "Aktive Minuten", "puls" to "Ruhepuls")
    private val QUERY_WORDS = listOf("wie viel", "wieviel", "wie hoch", "wie lang", "schnitt", "beste", "bester", "höchst", "meiste", "rekord", "niedrigst", "schlechtest", "wenigste", "vergleich", "gegen", "unterschied", "mehr als", "weniger als")

    /** Zahlenfragen: Wert an einem Tag, Schnitt, Bestwert oder Vergleich zweier Zeiträume. */
    private fun numbers(q: String, d: AppData, date: LocalDate?): String? {
        if (QUERY_WORDS.none { it in q }) return null
        val key = METRIC_WORDS.firstOrNull { it.first in q }?.second ?: return null
        val m = com.grabermusik.fitness.ui.metricDefs()[key] ?: return null
        fun f(v: Double) = (if (m.unit == "Std.") hm(v * 60) + " Std." else v.de(m.dec) + if (m.unit.isNotEmpty()) " ${m.unit}" else "")
        // Der laufende Tag ist bei Tagessummen (Schritte, Kalorien) noch nicht fertig und zählt in Schnitt und Vergleich nicht mit
        val off = if (m.sum) 1L else 0L
        fun vals(from: Long, n: Long) = (from until from + n).mapNotNull { i -> val k = dateMinus(today(), i); m.value(d, d.day(k))?.let { k to it } }
        val span = when { "jahr" in q -> 365L; "monat" in q -> 30L; "woche" in q -> 7L; else -> null }
        val spanName = when (span) { 365L -> "12 Monate"; 30L -> "30 Tage"; 7L -> "7 Tage"; else -> "" }
        val extreme = when { listOf("beste", "bester", "höchst", "meiste", "rekord").any { it in q } -> 1; listOf("niedrigst", "schlechtest", "wenigste").any { it in q } -> -1; else -> 0 }
        if (extreme != 0) {
            val l = vals(if (extreme < 0) off else 0L, span ?: 90).ifEmpty { return "Zu $key habe ich in diesem Zeitraum keine Werte." }
            val (k, v) = if (extreme > 0) l.maxBy { it.second } else l.minBy { it.second }
            return "${if (extreme > 0) "Höchster" else "Niedrigster"} Wert bei $key in den letzten ${span ?: 90} Tagen: ${f(v)} am ${fmtDate(k)}."
        }
        if (span != null) {
            val a = vals(off, span); val b = vals(off + span, span)
            if (a.isEmpty()) return "Zu $key habe ich in den letzten $spanName keine Werte."
            val x = a.map { it.second }.average()
            val head = "$key, letzte $spanName: ${f(x)} im Schnitt" + (if (m.sum) " pro Tag, ${f(a.sumOf { it.second })} insgesamt (ohne heute)" else "") + "."
            if (b.isEmpty()) return head
            // Vergleich je Tag, nicht als Summe – sonst zählt eine Woche mit Messlücken automatisch als schlechter
            val y = b.map { it.second }.average(); val diff = x - y
            val good = m.higherBetter?.let { if (it) diff >= 0 else diff <= 0 }
            return head + "\nDie $spanName davor: ${f(y)} im Schnitt. Das sind ${if (diff >= 0) "+" else "−"}${f(abs(diff))}" + (if (y != 0.0) " (${if (diff >= 0) "+" else "−"}${abs(diff / y * 100).roundToInt()} %)" else "") +
                when (good) { true -> " – eine Verbesserung."; false -> " – ein Rückgang."; null -> "." }
        }
        if ("schnitt" in q) { val l = vals(off, 30); return if (l.isEmpty()) "Zu $key habe ich noch keine Werte." else "$key im Schnitt der letzten 30 Tage: ${f(l.map { it.second }.average())} (${l.size} Tage mit Werten)." }
        val x = date ?: LocalDate.now()
        val v = m.value(d, d.day(x.toString())) ?: return "Für ${name(x).lowercase()} habe ich keinen Wert zu $key."
        val avg = vals(1, 30).map { it.second }.takeIf { it.size >= 4 }?.average()
        return "${name(x)}: $key ${f(v)}." + (avg?.let { " Dein 30-Tage-Schnitt liegt bei ${f(it)}." } ?: "")
    }

    fun answer(raw: String, d: AppData): String {
        val q = raw.lowercase()
        val date = findDate(q, d)
        numbers(q, d, date)?.let { return it }
        val e = Eff(d.settings, d)
        fun has(vararg w: String) = w.any { it in q }
        return when {
            has("ins bett", "schlafen gehen", "schlafenszeit", "wann schlaf") -> SleepLearn.tonight(d)?.let { "Heute zwischen ${Insights.clock(it.from)} und ${Insights.clock(it.to)} einschlafen.\n\n${it.reason}" } ?: "Dafür brauche ich noch ein paar Nächte mit Einschlaf- und Aufwachzeit."
            has("beeinflusst", "was hilft", "was schadet", "warum schlafe", "einfluss") -> influence(d, if (has("schlaf")) "Schlafwert" else "Tagesform")
            has("woche") -> Review.week(d, if (has("letzte woche", "vorige")) 1 else 0).let { w -> w.headline + "\n\n" + w.lines.joinToString("\n") { l -> "• ${l.name}: ${l.now}" + (l.delta?.takeIf { l.moved != 0 }?.let { " (${if (it >= 0) "+" else "−"}${abs(it).de(l.dec)})" } ?: "") } + (w.focus?.let { "\n\nFokus: $it" } ?: "") }
            has("bewege", "aktivste", "rhythmus", "sitz") -> Rhythm.insights(d).takeIf { it.isNotEmpty() }?.joinToString("\n\n") { "${it.title}: ${it.text}" } ?: "Nach etwa einer Woche mit der Uhr kenne ich deinen Rhythmus."
            has("herz") -> Heart.compute(d)?.let { h -> "Herzwert ${h.score} – ${h.label}.\n\n" + h.parts.joinToString("\n") { "• ${it.name}: ${it.value} (${it.score})" } + (h.parts.firstOrNull { it.tip != null }?.tip?.let { "\n\nGrößter Hebel: $it" } ?: "") } ?: "Für den Herzwert fehlen noch Daten (Ruhepuls, HRV, Tagespuls)."
            has("überlast", "ueberlast", "zu viel training", "trainingszustand", "erholt genug") -> Insights.status(d).let { s -> "${s.name}. ${s.text}" + (if (s.recoveryH > 0) "\n\nErholungszeit: noch ${s.recoveryH} Std." else "\n\nDu bist erholt.") }
            has("gewicht", "abnehm", "zunehm", "fett", "muskel") -> listOfNotNull(Coach.weightTrend(d)?.text, Body.recomp(d)?.text).joinToString("\n\n").ifBlank { "Noch zu wenige Messungen der Waage." }
            has("alt", "alter") && has("bio", "biolog", "wie alt") -> Insights.bioAge(d)?.let { b -> "Biologisch etwa ${b.age.de(1)} Jahre (${if (b.age <= b.real) "jünger" else "älter"} als dein Alter ${b.real}).\n\n" + b.parts.take(4).joinToString("\n") { "• ${it.name}: ${if (it.years <= 0) "−" else "+"}${abs(it.years).de(1)} J. (${it.value})" } } ?: "Trag dein Geburtsjahr in den Einstellungen ein."
            has("stress") -> Insights.stress(d).let { s -> "${s.dayText}. Stress ${s.stressMin?.roundToInt() ?: 0} min, Erholung ${s.recoveryMin?.roundToInt() ?: 0} min." + (s.resilience?.let { "\nResilienz: $it" } ?: "") + (s.cumulative?.let { "\nKumulativer Stress: $it – ${s.cumulativeText}" } ?: "") }
            has("krank", "erkält", "symptom") -> Symptoms.warning(d)?.text ?: Symptoms.patterns(d).takeIf { it.isNotEmpty() }?.joinToString("\n") { "• ${it.symptom}: ${it.text}" }?.let { "Gerade kein auffälliges Muster.\n\nGelernt:\n$it" } ?: "Gerade nichts Auffälliges. Trag Beschwerden ein, dann lerne ich, was ihnen vorausgeht."
            has("schlaf", "geschlafen", "nacht") -> explain(d, date ?: LocalDate.now(), "Schlafwert")
            has("energie") -> explain(d, date ?: LocalDate.now(), "Energie")
            else -> explain(d, date ?: LocalDate.now(), "Tagesform")
        }
    }

    private fun influence(d: AppData, target: String): String {
        val m = Coach.train(d, target) ?: return "Dafür brauche ich etwa zwei Wochen mit $target und Tagespuls. Das Tagebuch macht es genauer."
        val pos = m.effects.filter { it.impact > 0 }.take(3); val neg = m.effects.filter { it.impact < 0 }.take(3)
        return "Gelernt aus ${m.n} Tagen:\n\n" + (if (neg.isNotEmpty()) "Senkt deinen $target:\n" + neg.joinToString("\n") { "• ${it.name} (−${abs(it.impact).roundToInt()})" } + "\n\n" else "") +
            (if (pos.isNotEmpty()) "Hebt deinen $target:\n" + pos.joinToString("\n") { "• ${it.name} (+${it.impact.roundToInt()})" } else "") +
            SleepLearn.findings(d).filter { it.tip != null }.take(2).takeIf { target == "Schlafwert" && it.isNotEmpty() }?.joinToString("") { "\n\n${it.title}: ${it.text} ${it.tip}" }.orEmpty()
    }

    /** Erklärt einen Tag: Abweichungen von deiner Basis, schwächste Faktoren und was am Vortag anders war. */
    private fun explain(d: AppData, x: LocalDate, what: String): String {
        val k = x.toString(); val day = d.day(k); val prev = d.day(dateMinus(k, 1))
        val r = Scores.compute(d, k)
        val v = when (what) { "Schlafwert" -> r.sleep; "Energie" -> r.energy; else -> r.form } ?: return "Für ${name(x).lowercase()} habe ich keinen $what."
        val base = (1L..14L).mapNotNull { n -> d.days[dateMinus(k, n)]?.let { if (what == "Schlafwert") it.sleepScore else if (what == "Energie") it.energy else it.form } }.takeIf { it.size >= 3 }?.average()
        val sb = StringBuilder("${name(x)}: $what $v")
        base?.let { sb.append(" (Schnitt ${it.roundToInt()}, ${if (v >= it) "+" else "−"}${abs(v - it).roundToInt()})") }
        sb.append(".\n")
        // Was am meisten kostet, hängt auch vom Gewicht ab: 60 Punkte beim Gesamtschlaf wiegen mehr als 40 bei einem kleinen Faktor
        val parts = (if (what == "Schlafwert") r.sleepParts else r.formParts).filter { it.weight > 0 }.sortedByDescending { it.weight * (100 - it.score) }
        if (what == "Energie") r.energyParts.forEach { sb.append("• ${it.name}: ${it.value}\n") }
        if (parts.isNotEmpty() && what != "Energie") {
            parts.filter { it.score < 90 }.take(3).takeIf { it.isNotEmpty() }?.let { l -> sb.append("\nAm meisten gekostet:\n"); l.forEach { sb.append("• ${it.name}: ${it.value} (${it.score} Punkte)\n") } }
            parts.maxByOrNull { it.score }?.let { sb.append("Stärkster Faktor: ${it.name} (${it.score}).\n") }
        }
        val reasons = mutableListOf<String>()
        Scores.monitor(d, k).signals.filter { abs(it.z) >= 1.5 }.forEach { reasons += "${it.name} auffällig: ${it.value}" }
        val (_, usualBed) = Rhythm.wakeBed(d)
        Situ.bed(day)?.let { if (it - usualBed >= 0.75) reasons += "spät ins Bett (${Insights.clock(it)} statt sonst ${Insights.clock(usualBed)})" }
        Insights.strain(prev.trimpAll)?.let { s -> val avg = (2L..15L).mapNotNull { Insights.strain(d.day(dateMinus(k, it)).trimpAll) }.takeIf { it.size >= 4 }?.average(); if (avg != null && s > avg + 4) reasons += "hohe Belastung am Vortag (${s.de(1)} statt Ø ${avg.de(1)})" }
        d.journal[dateMinus(k, 1)]?.takeIf { it.isNotEmpty() }?.let { reasons += "Tagebuch am Vortag: ${it.joinToString(", ")}" }
        d.symptoms[k]?.takeIf { it.isNotEmpty() }?.let { reasons += "Beschwerden: ${it.joinToString(", ")}" }
        prev.stressNet?.let { if (it > 90) reasons += "viel Stress am Vortag (${it.roundToInt()} min)" }
        val lateW = d.workouts.filter { val t = java.time.Instant.ofEpochMilli(it.start).atZone(java.time.ZoneId.systemDefault()); t.toLocalDate() == x.minusDays(1) && t.hour >= 19 }
        if (lateW.isNotEmpty()) reasons += "spätes Training am Vortag (${lateW.joinToString { it.sport }})"
        if (reasons.isNotEmpty()) sb.append("\nWas anders war:\n" + reasons.joinToString("\n") { "• $it" }) else if (base != null && v < base - 5) sb.append("\nIch finde keinen klaren Auslöser in deinen Daten. Trag im Tagebuch ein, was los war – dann lerne ich es.")
        if (base != null && v < base - 5) Coach.recommendations(d).firstOrNull()?.let { sb.append("\n\nVorschlag: ${it.title}. ${it.text}") }
        return sb.toString().trim()
    }
}

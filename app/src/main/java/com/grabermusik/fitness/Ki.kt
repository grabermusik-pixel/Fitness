package com.grabermusik.fitness

import com.grabermusik.fitness.ui.currentWeight
import com.grabermusik.fitness.ui.metricDefs
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt

@Serializable
data class ChatMsg(val q: String, val a: String, val time: Long = 0, val rule: Boolean = false)

/**
 * Der lokale Helfer. Arbeitsteilung: Die App rechnet und liefert die Fakten, das Sprachmodell auf dem Handy formuliert daraus die Antwort.
 * Hier liegt alles, was ohne Modell auskommt: Fakten zusammenstellen, Zahlen gegenprüfen, Einträge erkennen und prüfen.
 */
object Ki {
    val PAGES = linkedMapOf("Schlaf" to "schlaf", "Tagesform" to "form", "Stress" to "stress", "Belastung" to "belastung", "Körper" to "koerper", "Herz" to "herz", "Training" to "training", "Studio" to "studio",
        "Tagebuch" to "tagebuch", "Stimmung" to "stimmung", "Beschwerden" to "beschwerden", "Befunde" to "befunde", "Laborwerte" to "labor", "Wochenrückblick" to "woche", "Lauf-Coach" to "laufcoach", "Tagesziele" to "tagesziele", "Einstellungen" to "einstellungen", "Atemübung" to "atem")

    // Beide Anweisungen sind mit dem echten Modell ausprobiert: Beispiele für Einträge dürfen nicht in die Frage-Anweisung, sonst schreibt es sie ab
    val SYSTEM = """Du bist der persönliche Fitness-Helfer in einer App. Du sprichst natürliches Deutsch und duzt.
Regeln:
- Beantworte genau die Frage in höchstens drei kurzen Sätzen. Der erste Satz ist die Antwort, danach der wichtigste Grund.
- Nenne nur ein bis zwei passende Werte aus DATEN und schreibe sie genau ab. Rechne nicht selbst. Fehlt ein Wert, sage das.
- Was unter EMPFEHLUNG und AUSWERTUNG steht, gilt: erkläre es, widersprich nicht und urteile nicht strenger oder milder.
- „läuft noch“ heißt: Der Tag ist nicht zu Ende. Solche Werte sind kein Problem und nicht mit ganzen Tagen vergleichbar.
- Fragt der Nutzer etwas Allgemeines, antworte allgemein und ohne Werte.
- ÄRZTLICHE VORGABEN gehen vor: Schlage nichts vor, was ihnen widerspricht.
- Keine Diagnosen. Bei starken oder anhaltenden Beschwerden rate zum Arzt.
- Keine Klammern, keine Listen, keine Sternchen."""
    val ENTRY = """Du trägst in einer Fitness-App ein, was der Nutzer sagt. Antworte nur mit einer Zeile in genau einer dieser Formen:
AKTION: gewicht | Zahl in kg | Tag
AKTION: tagebuch | Eintrag | Tag
AKTION: beschwerde | Beschwerde | Tag
AKTION: tagschlaf | HH:MM–HH:MM | Tag
AKTION: training | Sportart | Minuten | Tag
AKTION: keine
Einträge fürs Tagebuch: Alkohol, Koffein nach 14 Uhr, Spät gegessen, Bildschirm im Bett, Training am Abend, Auftritt / lange Nacht, Stress bei der Arbeit, Meditation, Sauna, Draußen gewesen, Reise, Krank.
Beschwerden: Erkältung, Halsschmerzen, Kopfschmerzen, Müdigkeit, Fieber, Gliederschmerzen, Magen-Darm, Allergie, Migräne, Rückenschmerzen.
Tag ist heute, gestern oder vorgestern. Passt nichts, schreibe AKTION: keine."""

    private fun f(m: com.grabermusik.fitness.ui.MetricDef, v: Double) = if (m.unit == "Std.") hm(v * 60) + " Std." else v.de(m.dec) + if (m.unit.isNotEmpty()) " ${m.unit}" else ""

    private val BASE = listOf("Tagesform", "Schlafwert", "Energie", "Schlaf", "Ruhepuls", "HRV", "Stress", "Schritte", "Aktive Kalorien", "Belastung")

    private val NIGHT = setOf("Schlaf", "Schlafwert", "Ruhepuls", "HRV", "Atmung", "Temperatur")
    /** Eine Zeile je Kennzahl in ganzen Sätzen, mit fertiger Einordnung – das Modell soll nicht selbst vergleichen. */
    private fun line(d: AppData, key: String): String? {
        val m = metricDefs()[key] ?: return null; val t = today()
        fun v(n: Long) = m.value(d, d.day(dateMinus(t, n)))?.takeIf { it.isFinite() }
        val h = (1L..30L).mapNotNull { v(it) }; val avg = h.takeIf { it.size >= 7 }?.average()
        val sd = avg?.let { a -> kotlin.math.sqrt(h.sumOf { (it - a) * (it - a) } / h.size) } ?: 0.0
        fun rate(x: Double): String { if (avg == null) return ""; val z = x - avg
            return if (abs(z) <= maxOf(sd * 0.7, abs(avg) * 0.02)) ", das ist wie üblich" else when (m.higherBetter) { null -> if (z > 0) ", das ist höher als üblich" else ", das ist niedriger als üblich"; else -> if ((z > 0) == m.higherBetter) ", das ist besser als üblich" else ", das ist schlechter als üblich" } }
        val (now, before) = if (key in NIGHT) "letzte Nacht" to "Nacht davor" else "heute" to "gestern"
        val p = listOfNotNull(v(0)?.let { if (m.sum || key == "Stress" || key == "Belastung") "heute bisher ${f(m, it)}, läuft noch" else "$now ${f(m, it)}${rate(it)}" }, v(1)?.let { "$before ${f(m, it)}" + if (m.sum || key == "Stress" || key == "Belastung" || v(0) == null) rate(it) else "" }, avg?.let { "üblich ${f(m, it)}" })
        return if (p.isEmpty()) null else "$key: ${p.joinToString("; ")}."
    }

    private fun safe(b: () -> String?): String? = try { b()?.trim()?.takeIf { it.isNotEmpty() } } catch (_: Exception) { null }

    /** Alles, was für die Frage wichtig ist – das Wichtigste zuerst, denn das Modell kann nur wenige Seiten auf einmal lesen. */
    fun facts(d: AppData, question: String, max: Int = 6000): String {
        val q = question.lowercase(); fun has(vararg w: String) = w.any { it in q }
        val s = d.settings; val out = mutableListOf<String>()
        fun add(title: String, b: () -> String?) { safe(b)?.let { out += "[$title]\n$it" } }
        val now = java.time.LocalTime.now()
        add("Jetzt") { LocalDate.now().dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.GERMANY) + ", ${com.grabermusik.fitness.ui.fmtDate(today())}, %02d:%02d Uhr".format(now.hour, now.minute) }
        if (d.aiNotes.isNotEmpty()) add("Vom Nutzer gemerkt") { d.aiNotes.takeLast(15).joinToString("\n") { "- $it" } }
        add("EMPFEHLUNG") { listOfNotNull(Balance.text(d)?.plus("."), Coach.briefing(d).let { "${it.title}. ${it.text}" }).joinToString("\n") }
        if (d.findings.any { it.active }) add("ÄRZTLICHE VORGABEN – immer beachten, nicht selbst deuten") { Findings.facts(d) }
        add("AUSWERTUNG zur Frage") { Ask.answer(question, d).take(1500) }
        val named = Ask.METRIC_WORDS.filter { it.first in q }.map { it.second }
        add("Werte") { (named + BASE).distinct().mapNotNull { k -> safe { line(d, k) } }.joinToString("\n") }
        // ein bestimmter Tag ist gefragt
        Ask.findDate(q, d)?.toString()?.takeIf { it != today() }?.let { k -> add("Tag ${com.grabermusik.fitness.ui.fmtDate(k)}") {
            val x = d.day(k); metricDefs().values.mapNotNull { m -> m.value(d, x)?.let { "${m.key} ${f(m, it)}" } }.joinToString(", ") } }
        add("Person") { listOfNotNull(Insights.age(s)?.let { "$it Jahre" }, s.heightCm.takeIf { it > 0 }?.let { "$it cm" }, s.sex.takeIf { it.isNotBlank() }, currentWeight(d)?.let { "${it.de(1)} kg" }, s.coachFocus.takeIf { it.isNotBlank() }?.let { "Fokus $it" },
            d.goal?.let { g -> "Ziel ${g.title.ifBlank { g.type }} ${g.target.de(1)} ${g.unit} bis ${g.endDate}" }).joinToString(", ") }
        if (has("anstreng", "erhol", "ausgleich", "gelernt", "reagier")) add("Was die App über deine Erholung gelernt hat") { Balance.insight(d) }
        if (has("schlaf", "bett", "müde", "nacht", "wach")) { add("Empfohlene Schlafenszeit für heute Abend") { SleepLearn.tonight(d)?.let { "${Insights.clock(it.from)} bis ${Insights.clock(it.to)}. ${it.reason}" } }
            add("Schlafzeiten") { (0L..6L).mapNotNull { n -> val x = d.day(dateMinus(today(), n)); val b = Situ.bed(x); val w = x.wakeH; if (b == null || w == null) null else "${com.grabermusik.fitness.ui.fmtDate(x.date)}: ${Insights.clock(b)} bis ${Insights.clock(w)}" }.joinToString("\n") } }
        if (has("train", "lauf", "sport", "kraft", "studio", "übung", "gerät", "muskel", "belast", "erhol", "fit")) {
            add("Letzte Trainings") { d.workouts.sortedByDescending { it.start }.take(6).joinToString("\n") { w -> java.time.Instant.ofEpochMilli(w.start).atZone(ZoneId.systemDefault()).toLocalDate().let { com.grabermusik.fitness.ui.fmtDate(it.toString()) } + ": ${w.sport} ${w.durationMin.roundToInt()} min" + (w.distanceKm?.let { ", ${it.de(1)} km" } ?: "") + (w.avgHr?.let { ", Puls ${it.roundToInt()}" } ?: "") } }
            add("Trainingszustand") { Insights.status(d).let { "${it.name}. ${it.text}" } }
            add("Studio") { (GymStats.trend(d)?.text?.plus("\n") ?: "") + GymStats.keys(d).take(8).mapNotNull { k -> GymStats.sessions(d, k).lastOrNull()?.let { "${GymStats.name(d, k)}: zuletzt ${it.topKg.de(1)} kg" } }.joinToString("\n") }
            if (s.runGoal.isNotBlank()) add("Laufplan heute") { RunCoach.today(d)?.toString() ?: "kein Lauf" } }
        if (has("gewicht", "abnehm", "zunehm", "fett", "muskel", "körper", "waage")) add("Körper") { listOfNotNull(Coach.weightTrend(d)?.text, Body.recomp(d)?.text, Body.latest(d, 30).entries.take(12).joinToString(", ") { (k, v) -> "$k ${v.second.de(1)}" }).joinToString("\n") }
        if (has("herz", "blutdruck", "puls")) add("Herz") { Heart.compute(d)?.let { h -> "Herzwert ${h.score}, ${h.label}. " + h.parts.joinToString(", ") { "${it.name} ${it.value}" } } }
        if (has("labor", "blut", "cholesterin", "vitamin", "zucker")) add("Laborwerte") { d.labs.groupBy { it.key }.values.map { l -> l.maxBy { it.date } }.joinToString("\n") { "${it.key}: ${it.value.de(1)}${it.value2?.let { v -> "/${v.de(1)}" } ?: ""} (${it.date})" } }
        add("Tagebuch") { (0L..6L).mapNotNull { n -> val k = dateMinus(today(), n); d.journal[k]?.takeIf { it.isNotEmpty() }?.let { "${com.grabermusik.fitness.ui.fmtDate(k)}: ${it.joinToString(", ")}" } }.joinToString("\n") }
        if (has("stimmung", "gefühl", "fühle", "laune", "mental", "psych", "angst", "traurig", "glücklich")) add("Stimmung, vom Nutzer eingetragen") { Mood.fact(d) }
        add("Beschwerden") { (0L..13L).mapNotNull { n -> val k = dateMinus(today(), n); d.symptoms[k]?.takeIf { it.isNotEmpty() }?.let { "${com.grabermusik.fitness.ui.fmtDate(k)}: ${it.joinToString(", ")}" } }.joinToString("\n") }
        add("Aus deinen Daten gelernt") { Coach.train(d, if (has("schlaf")) "Schlafwert" else "Tagesform")?.effects?.sortedByDescending { abs(it.impact) }?.take(5)?.joinToString("\n") { "${it.name}: ${if (it.impact >= 0) "+" else "−"}${abs(it.impact).roundToInt()} Punkte ${it.unit.let { "" }}".trim() } }
        add("Empfehlungen der App") { Coach.recommendations(d).take(3).joinToString("\n") { "${it.title}: ${it.text}" } }
        // ganze Abschnitte weglassen statt mitten im Satz abzuschneiden
        val sb = StringBuilder(); for (b in out) { if (sb.length + b.length + 2 > max) continue; sb.append(b).append("\n\n") }
        // „5:52 Std.“ liest das Modell manchmal als 552 Minuten – darum ausgeschrieben
        return sb.toString().trim().ifEmpty { out.first().take(max) }.replace(Regex("(\\d{1,2}):(\\d{2}) Std\\.?")) { "${it.groupValues[1]} Stunden ${it.groupValues[2].toInt()} Minuten" }
    }

    /** Verlauf nur kurz: genug für Rückfragen wie „und gestern?“, ohne den Platz für die Daten zu verbrauchen. */
    fun prompt(facts: String, history: List<ChatMsg>, q: String): String {
        val recent = history.filter { System.currentTimeMillis() - it.time < 30 * 60_000L }.takeLast(2)
        return "DATEN\n$facts\n\n" + (if (recent.isEmpty()) "" else "BISHERIGES GESPRÄCH\n" + recent.joinToString("\n") { "Nutzer: ${it.q.take(200)}\nDu: ${it.a.take(300)}" } + "\n\n") + "FRAGE\n${q.take(600)}"
    }

    // ---------------- Antwort säubern und Zahlen gegenprüfen
    fun clean(raw: String): String = raw.lineSequence().filterNot { it.trim().trimStart('*', '-', ' ').startsWith("AKTION", true) }.joinToString("\n").replace("**", "").replace(Regex("(?m)^#+\\s*"), "").replace(Regex("(?m)^\\*\\s+"), "• ").trim()

    private val NUM = Regex("\\d{1,2}:\\d{2}|\\d{1,3}(?:\\.\\d{3})+(?:,\\d+)?|\\d+(?:,\\d+)?")
    private fun value(s: String) = if (':' in s) null else s.replace(".", "").replace(",", ".").toDoubleOrNull()

    /** Zahlen in der Antwort, die weder in den Daten noch in der Frage vorkommen. Rundungen und allgemeine Tipps („20 Minuten“) sind erlaubt. */
    fun strangeNumbers(answer: String, source: String): List<String> {
        val src = NUM.findAll(source).map { it.value }.toList()
        val text = src.toSet() + Regex("(\\d{1,2}) Stunden (\\d{1,2}) Minuten").findAll(source).map { "${it.groupValues[1]}:${it.groupValues[2].padStart(2, '0')}" }; val nums = src.mapNotNull { value(it) }
        return NUM.findAll(answer).filter { m ->
            val s = m.value; if (s in text) return@filter false
            val v = value(s) ?: return@filter true
            if (v <= 10 && ',' !in s) return@filter false
            val after = answer.substring(m.range.last + 1).take(16).trim().lowercase()
            if (v <= 60 && v % 5 == 0.0 && (after.startsWith("min") || after.startsWith("sek") || after.startsWith("prozent") || after.startsWith("wiederhol"))) return@filter false
            val tol = if (',' in s) 0.051 else if (v >= 1000) v * 0.01 else 0.51
            nums.none { abs(it - v) <= tol }
        }.map { it.value }.distinct().toList()
    }

    // ---------------- Einträge
    data class Action(val type: String, val a: String, val b: String = "", val date: String = today()) {
        fun label(): String { val w = if (date == today()) "heute" else com.grabermusik.fitness.ui.fmtDate(date)
            return when (type) { "gewicht" -> "Gewicht $a kg für $w eintragen"; "tagebuch" -> "„$a“ für $w ins Tagebuch"; "beschwerde" -> "Beschwerde „$a“ für $w eintragen"; "tagschlaf" -> "Tagschlaf $a für $w eintragen"
                "training" -> "$a, $b min für $w eintragen"; "merken" -> "Merken: $a"; else -> "$a öffnen" } }
    }

    private fun day(w: String, d: AppData): String { val c = Situ.currentDate(d); return when { "vorgestern" in w -> dateMinus(c, 2); "gestern" in w -> dateMinus(c, 1); else -> c } }
    private fun num(s: String) = s.replace("kg", "").trim().replace(",", ".").toDoubleOrNull()

    /** Liest die AKTION-Zeile des Modells. Streng: Unbekanntes fällt weg, und Zahlen müssen aus der Frage stammen – das Modell darf nichts erfinden. */
    fun parseAction(raw: String, q: String, d: AppData): Action? {
        val l = raw.lineSequence().map { it.trim().trimStart('*', '-', ' ') }.lastOrNull { it.startsWith("AKTION", true) } ?: return null
        val p = l.substringAfter(':').split('|').map { it.trim().trim('*', '.', '"', '„', '“') }
        val qn = NUM.findAll(q).mapNotNull { value(it.value.let { s -> if (s.count { c -> c == '.' } == 1 && s.length <= 5) s.replace('.', ',') else s }) }.toList() + Regex("\\d+\\.\\d{1,2}\\b").findAll(q).mapNotNull { it.value.toDoubleOrNull() }
        val a = p.getOrNull(1).orEmpty(); val dt = day(q.lowercase(), d)
        return when (p[0].lowercase()) {
            "gewicht" -> num(a)?.takeIf { v -> v in 30.0..250.0 && qn.any { abs(it - v) < 0.01 } }?.let { Action("gewicht", it.de(1), date = dt) }
            "tagebuch" -> Insights.HABITS.firstOrNull { it.equals(a, true) }?.let { Action("tagebuch", it, date = dt) }
            "beschwerde" -> Symptoms.LIST.firstOrNull { it.equals(a, true) }?.let { Action("beschwerde", it, date = dt) }
            "tagschlaf" -> nap(a)?.takeIf { n -> n.split("–").all { h -> qn.any { it == h.substringBefore(':').toDouble() } || h in q || h.trimStart('0') in q } }?.let { Action("tagschlaf", it, date = dt) }
            "training" -> p.getOrNull(2)?.filter { it.isDigit() }?.toDoubleOrNull()?.takeIf { v -> v in 1.0..600.0 && qn.any { it == v } && a.length in 3..30 }?.let { Action("training", sport(a), it.roundToInt().toString(), dt) }
            "oeffnen", "öffnen" -> PAGES.keys.firstOrNull { it.equals(a, true) }?.let { Action("oeffnen", it) }
            else -> null
        }
    }
    /** Klingt der Satz nach einem Eintrag? Nur dann bekommt das Modell die Eintrag-Anweisung. */
    fun isEntry(q: String): Boolean { val l = q.trim().lowercase()
        return '?' !in l && !Regex("^(warum|wie|was|wann|wieso|soll|kann|darf|welche|bin|ist|habe ich)\\b").containsMatchIn(l) && Regex("\\b(trag|trage|notier|notiere|markier|markiere|schreib|schreibe|speicher|speichere|ich habe|ich hab|ich hatte|ich war|hatte|war|wiege)\\b").containsMatchIn(l) }
    /** „joggen“ → Laufen: gleiche Namen wie im Rest der App, sonst zählt der Eintrag nicht zu deinen Läufen */
    private fun sport(a: String): String { val l = a.lowercase()
        return SPORT_CATALOG.firstOrNull { it.name.equals(a, true) }?.name ?: when { "jog" in l || "lauf" in l || "gerannt" in l -> "Laufen"; "rad" in l || "fahrrad" in l || "bike" in l -> "Radfahren"; "spazier" in l || "geh" in l || "walk" in l -> "Gehen"; "schwimm" in l -> "Schwimmen"; "kraft" in l || "studio" in l || "gym" in l -> "Krafttraining"; else -> a.replaceFirstChar { it.uppercase() } } }
    private fun nap(s0: String): String? { val s = s0.replace(Regex("halb (\\d{1,2})", RegexOption.IGNORE_CASE)) { "${it.groupValues[1].toInt() - 1}:30" }
        val m = Regex("(\\d{1,2})(?::(\\d{2}))?\\s*(?:uhr)?\\s*(?:–|-|bis)\\s*(\\d{1,2})(?::(\\d{2}))?", RegexOption.IGNORE_CASE).find(s) ?: return null
        val (h1, m1, h2, m2) = m.destructured; val a = h1.toInt() * 60 + (m1.toIntOrNull() ?: 0); val b = (h2.toInt() * 60 + (m2.toIntOrNull() ?: 0)).let { if (it <= a && h2.toInt() < 12) it + 720 else it }   // „14 bis halb 3“
        return if (h1.toInt() > 23 || h2.toInt() > 23 || b - a !in 5..300) null else "%02d:%02d–%02d:%02d".format(a / 60, a % 60, b / 60, b % 60) }

    /** Klare Sätze erkennt die App selbst – ohne Modell und ohne Rätselraten. */
    fun quick(q0: String, d: AppData): Action? {
        val q = q0.trim(); val l = q.lowercase()
        Regex("^(?:bitte )?merk(?:e)?(?: dir)?[,:]?\\s+(?:dass\\s+)?(.{4,})$", RegexOption.IGNORE_CASE).find(q)?.let { return Action("merken", it.groupValues[1].trim().take(200)) }
        val dt = day(l, d)
        Regex("^(?:öffne|zeig(?:e)?(?: mir)?)\\s+(?:die |den |das |meine |meinen |mein )?(.+?)(?:seite)?$").find(l)?.let { m -> PAGES.keys.firstOrNull { it.lowercase() == m.groupValues[1].trim() }?.let { return Action("oeffnen", it) } }
        if ('?' in q || Regex("^(warum|wie|was|wann|wieso|soll|kann|darf|welche)").containsMatchIn(l)) return null
        if (Regex("\\b(kein|keine|keinen|nicht|ohne)\\b").containsMatchIn(l)) return null
        val write = Regex("\\b(trag|trage|eintragen|notier|notiere|markier|markiere|ich habe|ich hab|habe|hab|hatte|war|wiege|gewicht)\\b").containsMatchIn(l)
        if (!write) return null
        Regex("(\\d{2,3}(?:[,.]\\d{1,2})?)\\s*kg").find(l)?.let { m -> if (listOf("bank", "gerät", "hantel", "press", "satz", "sätze", "wiederhol", "geschafft", "gehoben").none { it in l }) num(m.groupValues[1])?.takeIf { it in 30.0..250.0 }?.let { return Action("gewicht", it.de(1), date = dt) } }
        if ("wiege" in l) Regex("wiege\\D{0,20}(\\d{2,3}(?:[,.]\\d{1,2})?)(?![\\d:])").find(l)?.let { m -> num(m.groupValues[1])?.takeIf { it in 30.0..250.0 }?.let { return Action("gewicht", it.de(1), date = dt) } }
        if (listOf("geschlafen", "nickerchen", "mittagsschlaf", "tagschlaf").any { it in l }) nap(l)?.takeIf { it.substringBefore(':').toInt() in 9..20 }?.let { return Action("tagschlaf", it, date = dt) }
        Symptoms.LIST.firstOrNull { it.lowercase() in l }?.let { return Action("beschwerde", it, date = dt) }
        Insights.HABITS.firstOrNull { it.lowercase() in l }?.let { return Action("tagebuch", it, date = dt) }
        if (Regex("(alkohol|bier|wein|getrunken)").containsMatchIn(l) && "wasser" !in l) return Action("tagebuch", "Alkohol", date = dt)
        return null
    }

    fun apply(d: AppData, x: Action): AppData = when (x.type) {
        "gewicht" -> d.copy(measures = d.measures + Measure(x.date, weight = num(x.a.replace(".", ""))), weightIgnore = d.weightIgnore - x.date)
        "tagebuch" -> d.copy(journal = d.journal + (x.date to (d.journal[x.date].orEmpty() + x.a).distinct()))
        "beschwerde" -> d.copy(symptoms = d.symptoms + (x.date to (d.symptoms[x.date].orEmpty() + x.a).distinct()))
        "tagschlaf" -> d.copy(manualNaps = d.manualNaps + (x.date to (d.manualNaps[x.date].orEmpty() + x.a).distinct()))
        "training" -> { val min = x.b.toDouble()
            val end = if (x.date == today()) System.currentTimeMillis() else LocalDate.parse(x.date).atTime(19, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            d.copy(workouts = listOf(Workout("ki-$end", x.a, end - (min * 60_000).toLong(), min)) + d.workouts) }
        "merken" -> d.copy(aiNotes = (d.aiNotes + x.a).distinct().takeLast(40))
        else -> d
    }
}

/** Selbstprüfung: sucht in den echten Daten nach Werten, die nicht zusammenpassen können. Läuft ohne KI, denn Rechnen muss stimmen. */
object SelfCheck {
    data class Issue(val date: String, val text: String)
    fun run(d0: AppData, days: Long = 60): List<Issue> {
        val d = Situ.stored(d0); val out = mutableListOf<Issue>(); val t = today()
        fun r(v: Double?) = v?.de(1) ?: "–"
        for (n in 0L..days) { val k = dateMinus(t, n); val x = d.days[k] ?: continue; fun bad(s: String) { out += Issue(k, s) }
            listOf("Tagesform" to x.form, "Schlafwert" to x.sleepScore, "Energie" to x.energy).forEach { (a, v) -> if (v != null && v !in 0..100) bad("$a $v liegt nicht zwischen 0 und 100") }
            val sl = x.sleepMin
            if (sl != null) {
                if (sl > 960) bad("Schlaf ${hm(sl)} Std. ist unmöglich lang")
                x.inBedMin?.let { if (sl > it + 10) bad("Mehr Schlaf (${hm(sl)}) als Zeit im Bett (${hm(it)})") }
                ((x.deepMin ?: 0.0) + (x.remMin ?: 0.0)).let { if (it > sl + 10) bad("Tief- und REM-Schlaf zusammen (${hm(it)}) länger als der Schlaf (${hm(sl)})") }
                val b = Situ.bed(x); val w = x.wakeH
                if (b != null && w != null) { val span = (w + 24 - b).let { if (it > 24) it - 24 else it } * 60; if (sl > span + 20) bad("Schlaf ${hm(sl)} passt nicht zwischen ${Insights.clock(b)} und ${Insights.clock(w)}") }
            }
            x.restingHr?.let { if (it !in 28.0..120.0) bad("Ruhepuls ${r(it)} ist unplausibel") }
            x.hrv?.let { if (it !in 4.0..300.0) bad("HRV ${r(it)} ist unplausibel") }
            x.spo2?.let { if (it !in 70.0..100.0) bad("Sauerstoff ${r(it)} % ist unplausibel") }
            x.steps?.let { s -> if (s !in 0..100_000) bad("$s Schritte sind unplausibel"); val h = x.hourSteps.sum(); if (h > s * 1.25 + 500) bad("Stundenschritte ($h) ergeben mehr als der Tag ($s)") }
            val ak = x.activeKcal; val tk = x.totalKcal; if (ak != null && tk != null && tk > 0 && ak > tk + 50) bad("Aktive Kalorien (${ak.roundToInt()}) höher als alle Kalorien (${tk.roundToInt()})")
            ((x.stressMin ?: 0.0) + (x.recoveryMin ?: 0.0)).let { if (it > 1440) bad("Stress und Erholung ergeben mehr als 24 Stunden") }
            x.weight?.takeIf { k !in d.weightIgnore }?.let { w -> val near = (1L..14L).mapNotNull { d.days[dateMinus(k, it)]?.weight }.sorted(); if (near.size >= 3 && abs(near[near.size / 2] - w) > 5) bad("Gewicht ${r(w)} kg weicht stark von den Tagen davor ab (${r(near[near.size / 2])} kg)") }
            if (n <= 2 && !Situ.nightPending(d, k)) { val c = try { Scores.compute(d, k) } catch (e: Exception) { bad("Berechnung bricht ab: ${e.javaClass.simpleName}"); null }
                if (c != null) { fun cmp(a: String, s: Int?, v: Int?) { if (s != null && v != null && abs(s - v) > 1) bad("$a gespeichert $s, neu gerechnet $v") }
                    cmp("Tagesform", x.form, c.form); cmp("Schlafwert", x.sleepScore, c.sleep); if (n > 0) cmp("Energie", x.energy, c.energy) } }
        }
        d.days.keys.filter { it > t }.forEach { out += Issue(it, "Eintrag in der Zukunft") }
        val w = d.workouts.filter { it.start >= System.currentTimeMillis() - days * 86_400_000L }.sortedBy { it.start }
        w.zipWithNext().forEach { (a, b) -> val o = minOf(a.start + a.durationMin * 60_000, b.start + b.durationMin * 60_000) - b.start
            if (a.durationMin > 0 && b.durationMin > 0 && o > 0 && WorkoutMerge.same(a, b) && WorkoutMerge.same(b, a)) out += Issue(java.time.Instant.ofEpochMilli(b.start).atZone(ZoneId.systemDefault()).toLocalDate().toString(), "Zwei Trainings überschneiden sich: ${a.sport} (${a.source}) und ${b.sport} (${b.source})") }
        return out
    }
    fun report(l: List<Issue>, version: String) = "Selbstprüfung Fitness $version\n" + if (l.isEmpty()) "keine Auffälligkeiten" else l.joinToString("\n") { "${it.date}: ${it.text}" }
}

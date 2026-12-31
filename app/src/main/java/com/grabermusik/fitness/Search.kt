package com.grabermusik.fitness

/** Suche über alle Seiten, Werte, Geräte und Befunde. Läuft nur auf dem Handy. */
object Search {
    data class Entry(val title: String, val sub: String, val route: String, val words: String = "", val group: String = "")

    val PAGES = listOf(
        Entry("Schlaf", "Nächte, beste Schlafenszeit, Tagschlaf", "schlaf", "nacht bett mittagsschlaf nickerchen schlafdefizit einschlafen", "Gesundheit"),
        Entry("Stimmung", "Wie du dich fühlst, mit Verlauf", "stimmung", "mental psyche gefühl gefühle laune angst traurig glücklich emotion mentale gesundheit", "Gesundheit"),
        Entry("Tagesform", "Woraus sich deine Tagesform ergibt", "form", "erholung readiness bereitschaft", "Gesundheit"),
        Entry("Stress", "Stress heute und im Verlauf", "stress", "anspannung entspannung", "Gesundheit"),
        Entry("Stressbewältigung", "Resilienz und kumulativer Stress", "stressbew", "belastbarkeit langfristig", "Gesundheit"),
        Entry("Atemübung", "Zur Ruhe kommen", "atem:Entspannen", "atmen meditation pause", "Gesundheit"),
        Entry("Herz", "Puls, Herzalter und Verlauf", "herz", "herzfrequenz kardio puls", "Gesundheit"),
        Entry("Körper", "Gewicht, Fett, Muskeln und Trend", "koerper", "gewicht bmi körperfett waage muskelmasse wasser knochen grundumsatz abnehmen", "Gesundheit"),
        Entry("Health Radar", "Auffällige Werte und Anzeichen", "monitor", "monitor krank krankheit infekt symptommelder fieber", "Gesundheit"),
        Entry("Beschwerden", "Symptome eintragen", "beschwerden", "symptome schmerzen kopfschmerzen rückenschmerzen erkältung krank", "Gesundheit"),
        Entry("Befunde", "MRT, Röntgen, Arztberichte", "befunde", "mrt röntgen arzt bericht diagnose rücken wirbelgleiten bild video pdf", "Gesundheit"),
        Entry("Laborwerte und Blutdruck", "Werte eintragen und einordnen", "labor", "blut blutdruck cholesterin zucker vitamin", "Gesundheit"),
        Entry("Biologisches Alter", "Wie alt dein Körper wirkt", "bioalter", "körperalter jünger älter", "Gesundheit"),
        Entry("Tagesrhythmus", "Wann du aktiv bist und wann ruhig", "rhythmus", "chronotyp gewohnheit sitzen", "Gesundheit"),
        Entry("Jetlag", "Umstellung auf Reisen", "jetlag", "reise zeitzone flug", "Gesundheit"),
        Entry("Aktivität", "Heute, Verlauf und Belastung", "aktivitaet", "bewegung schritte kalorien", "Fitness"),
        Entry("Verlauf", "Alles, was du zuletzt gemacht hast", "verlauf", "zuletzt trainings liste", "Fitness"),
        Entry("Belastung und Erholung", "Trainingszustand und Zielbereich", "belastung", "überlastung strain erholungszeit", "Fitness"),
        Entry("Training starten", "Sportart auf der Uhr starten", "training", "sport uhr workout", "Fitness"),
        Entry("Im Studio", "Plan, Geräte und Gewichte", "studio", "fitnessstudio krafttraining geräte plan muskeln dehnen übungen gym rumpf", "Fitness"),
        Entry("Kraftverlauf", "Deine Gewichte je Gerät", "studioverlauf", "stärker gewichte steigerung", "Fitness"),
        Entry("Lauf-Coach", "Laufplan und Einheiten", "laufcoach", "laufen joggen marathon intervalle", "Fitness"),
        Entry("Rekorde", "Bestwerte aus allen Tagen", "rekorde", "bestleistung", "Fitness"),
        Entry("Sportarten", "Favoriten und eigene Aktivitäten", "sportarten", "sport favoriten", "Fitness"),
        Entry("Trainingsplan", "Deine Woche", "plan", "woche einheiten hauptziel", "Ziele"),
        Entry("Tagesziele", "Schritte, Kalorien, Ruhetag", "tagesziele", "schrittziel ziel ruhetag", "Ziele"),
        Entry("Neues Ziel", "Gewicht, Meilenstein oder Eigenes", "zielneu", "hauptziel zielgewicht", "Ziele"),
        Entry("Meilensteine", "Erreicht und als Nächstes", "erfolge", "erfolge fortschritt", "Ziele"),
        Entry("Abzeichen", "Serien und Auszeichnungen", "abzeichen", "serie challenge belohnung", "Ziele"),
        Entry("Coach", "Empfehlungen und Tagesplan", "coach", "tipps empfehlung rat", "Auswertung"),
        Entry("Helfer", "Fragen an die KI auf dem Handy", "ki", "ki frage modell gemma selbstprüfung", "Auswertung"),
        Entry("Heute erklärt", "Was heute anders ist und warum", "brain", "analyse zusammenhang warum", "Auswertung"),
        Entry("Analyse", "Tag, Woche, Monat und Jahr", "analyse", "vergleich statistik diagramm", "Auswertung"),
        Entry("Wochenrückblick", "Diese Woche gegen die davor", "woche", "rückblick vergleich", "Auswertung"),
        Entry("Tagebuch", "Alkohol, Koffein, Auftritt und ihre Wirkung", "tagebuch", "gewohnheiten alkohol koffein auftritt sauna notiz", "Auswertung"),
        Entry("Einstellungen", "Profil und alles Weitere", "einstellungen", "profil größe geburtsjahr", "Einstellungen"),
        Entry("Benachrichtigungen", "Welche Hinweise kommen", "hinweise", "hinweise meldungen erinnerung coach-check-ins", "Einstellungen"),
        Entry("Datenquellen", "Uhr, Ring und Waage", "quellen", "health connect quelle gerät", "Einstellungen"),
        Entry("Oura", "Verbindung zum Ring", "oura", "ring anmelden", "Einstellungen"),
        Entry("Sicherung und Export", "Sichern, wiederherstellen, exportieren", "export", "backup csv json wiederherstellen", "Einstellungen"),
        Entry("Darstellung", "Farben, hell und dunkel", "darstellung", "farbe design dunkel hell akzent", "Einstellungen"),
        Entry("Startseite anpassen", "Karten sortieren und ausblenden", "anpassen", "karten reihenfolge", "Einstellungen"),
        Entry("Vitalwerte anpassen", "Kacheln ein- und ausblenden", "vitalanpassen", "kacheln", "Einstellungen"),
        Entry("Einrichtungs-Check", "Läuft alles?", "check", "berechtigung freigabe fehler akku", "Einstellungen"),
        Entry("Stimmung eintragen", "Antippen, wie es dir geht", "stimmungneu", "gefühl laune", "Eintragen"),
        Entry("Gewicht eintragen", "Messwert von Hand", "nachtragen:Messwert", "wiegen waage körperfett ruhepuls messung", "Eintragen"),
        Entry("Training nachtragen", "Von Hand eintragen", "nachtragen:Training", "sport vergessen", "Eintragen"),
        Entry("Tagschlaf eintragen", "Zeit angeben", "napfrage", "nickerchen mittagsschlaf", "Eintragen"),
    )
    /** Einzelne Messwerte öffnen ihre Detailansicht. */
    val VALUES = listOf("Ruhepuls" to "herz nacht", "HRV" to "herzfrequenzvariabilität hfv", "Schritte" to "gehen laufen", "Energie" to "akku kraft", "Schlafwert" to "schlafscore", "Atmung" to "atemfrequenz", "SpO2" to "sauerstoff sättigung", "VO2max" to "ausdauer", "Temperatur" to "haut fieber")
        .map { (k, w) -> Entry(k, "Messwert mit Verlauf", "wert:$k", w, "Messwerte") }

    fun norm(s: String) = s.lowercase().replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss")
    private fun split(s: String) = norm(s).split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }
    private val SKIP = setOf("wo", "ist", "sind", "finde", "ich", "mein", "meine", "meinen", "der", "die", "das", "den", "und", "im", "in", "zu", "wie", "war", "ein", "eine", "einen", "kann")

    private fun mine(d: AppData): List<Entry> =
        d.machines.map { Entry(it.name, "Gerät im Studio", "geraet:${it.id}", "gerät studio " + Gym.kindOf(it)?.groups.orEmpty().joinToString(" "), "Von dir") } +
        d.findings.map { Entry(it.title.ifBlank { it.area }.ifBlank { "Befund" }, "Befund vom " + it.date.split("-").reversed().joinToString("."), "befund:${it.id}", "befund arzt ${it.area}", "Von dir") }

    /** Höchstens ein Tippfehler (falscher, fehlender oder zusätzlicher Buchstabe) */
    private fun near(a: String, b: String): Boolean {
        if (kotlin.math.abs(a.length - b.length) > 1) return false
        var i = 0; while (i < a.length && i < b.length && a[i] == b[i]) i++
        return a.drop(i + 1) == b.drop(i + 1) || a.drop(i) == b.drop(i + 1) || a.drop(i + 1) == b.drop(i)
    }
    fun find(d: AppData, q: String): List<Entry> {
        val all = split(q); val tokens = all.filter { it !in SKIP }.ifEmpty { all }; if (tokens.isEmpty()) return emptyList()
        return (PAGES + VALUES + mine(d)).mapNotNull { e ->
            val title = split(e.title); val words = split(e.words + " " + e.sub)
            val s = tokens.map { t -> when {
                title.firstOrNull() == t -> 10; title.any { it == t } -> 9; title.any { it.startsWith(t) } -> 8; words.any { it == t } -> 6; words.any { it.startsWith(t) } -> 5
                t.length >= 3 && (title + words).any { t in it } -> 3
                t.length >= 4 && (title + words).any { w -> near(t, w) || (w.length > t.length && near(t, w.take(t.length))) } -> 2
                else -> 0 } }
            if (s.any { it == 0 }) null else e to s.sum()
        }.sortedByDescending { it.second }.map { it.first }.distinctBy { it.route }.take(12)
    }
}

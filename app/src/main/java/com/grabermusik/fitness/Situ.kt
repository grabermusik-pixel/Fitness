package com.grabermusik.fitness

import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Situationen, die die Messwerte allein nicht erklären: Auftritt, Alkohol, Sauna, Krankheit, Reise, Ring nicht getragen,
 * Krafttraining, fremde Person auf der Waage. Ist die App unsicher, fragt sie nach – die Antwort steuert die Auswertung.
 */
object Situ {
    const val GIG = "Auftritt / lange Nacht"
    data class Q(val id: String, val title: String, val text: String, val options: List<Pair<String, String>>)

    fun has(a: AppData, date: String, tag: String) = a.journal[date].orEmpty().contains(tag)
    private fun tag(a: AppData, date: String, t: String) = a.copy(journal = a.journal + (date to (a.journal[date].orEmpty() + t).distinct()))
    private fun strength(w: Workout) = w.sport.contains("Kraft", true) || w.sport.contains("Gewicht", true)
    private fun dayOf(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate().toString()

    /** Stressminuten, die in die Zeit eines Auftritts fallen (Abend ab 20 Uhr und die Stunden bis 6 Uhr danach). */
    fun gigStress(a: AppData, date: String): Double {
        val d = a.days[date] ?: return 0.0
        var m = 0.0
        if (has(a, date, GIG)) m += (20..23).sumOf { d.hourStress.getOrElse(it) { 0.0 } }
        if (has(a, dateMinus(date, 1), GIG)) m += (0..5).sumOf { d.hourStress.getOrElse(it) { 0.0 } }
        return m
    }
    /** Zusätzliche Belastung für Krafttraining: der Puls allein unterschätzt es. Punkte je Minute nach deiner Einschätzung. */
    private fun strengthExtra(a: AppData, date: String): Double = a.workouts.filter { strength(it) && dayOf(it.start) == date }.sumOf { w ->
        w.durationMin * when (a.asked["kraft:${w.id}"]) { "leicht" -> 0.3; "mittel" -> 0.8; "hart" -> 1.4; else -> 0.0 } }

    /** Antworten in die Tage einrechnen. Mehrfach aufrufbar, das Ergebnis bleibt gleich. */
    fun apply(a: AppData): AppData {
        var days = a.days
        for (n in 0L..6L) { val k = dateMinus(today(), n); val d = days[k] ?: continue
            // Stress ist Stress, auch beim Auflegen: die Minuten eines Auftritts zählen voll mit (früher wurden sie abgezogen)
            val g: Double? = null; val x = strengthExtra(a, k).takeIf { it > 0 }
            if (d.stressGigMin != g || d.trimpExtra != x) days = days + (k to d.copy(stressGigMin = g, trimpExtra = x)) }
        val z = if (a.zone.isEmpty()) ZoneId.systemDefault().id else a.zone
        return if (days === a.days && z == a.zone) a else a.copy(days = days, zone = z)
    }

    /**
     * Schläfst du in dieser Stunde? Einschlafzeit: 12–24 = am Abend davor (oder Hauptschlaf am selben Tag), ab 24 = nach Mitternacht (28 = 4 Uhr).
     * Der Ring zählt Schritte nur, solange du wach bist – ohne feste Uhrzeiten.
     */
    fun asleep(days: Map<String, Day>, date: String, h: Double): Boolean {
        val today = days[date]; val next = days[dateMinus(date, -1)]
        val wake = today?.wakeH; val bed = today?.bedH
        if (wake != null) {
            if (bed == null) { if (h < wake) return true }
            else if (bed >= 24) { if (h >= bed - 24 && h < wake) return true }      // nach Mitternacht eingeschlafen: vorher warst du wach
            else if (bed < wake) { if (h >= bed && h < wake) return true }          // Hauptschlaf am Tag (z. B. 13–18 Uhr nach einer langen Nacht)
            else if (h < wake) return true                                          // am Vorabend eingeschlafen
        }
        // Nacht, die an diesem Abend beginnt (gehört zum nächsten Tag)
        val nb = next?.bedH; val nw = next?.wakeH
        return nb != null && nb < 24 && (nw == null || nb > nw) && h >= nb
    }

    /** Als Fahrt gemeldete Stunden: „Datum|Stunde“. Kennung der Frage: fahrt:Datum:von-bis */
    fun rideHours(a: AppData): Set<String> = a.asked.filter { it.key.startsWith("fahrt:") && it.value == "fahrt" }.keys.flatMap { id ->
        val p = id.split(":"); val r = p.getOrNull(2)?.split("-")?.mapNotNull { it.toIntOrNull() }
        if (p.size == 3 && r != null && r.size == 2) (r[0]..r[1]).map { "${p[1]}|$it" } else emptyList() }.toSet()

    /** Größter zusammenhängender Block, in dem nur der Ring Schritte gezählt hat (ab 1.000 Schritten). */
    fun ringBlock(d: Day): Triple<Int, Int, Int>? {
        var best: Triple<Int, Int, Int>? = null; var start = -1; var sum = 0
        for (h in 0..24) {
            if (h < 24 && h in d.ringHours) { if (start < 0) { start = h; sum = 0 }; sum += d.hourSteps.getOrElse(h) { 0 } }
            else if (start >= 0) { if (sum >= 1000 && sum > (best?.third ?: 0)) best = Triple(start, h - 1, sum); start = -1 }
        }
        return best
    }

    /** Offene Rückfragen, wichtigste zuerst. */
    fun open(a1: AppData): List<Q> {
        val a = stored(a1)
        val out = mutableListOf<Q>(); val t = today(); val y = dateMinus(t, 1); val now = LocalTime.now().hour
        val td = a.day(t); val yd = a.day(y)
        // Kein Schlaf und kein Hinweis auf eine durchgemachte Nacht: Ring nicht getragen?
        if (now >= 11 && td.sleepMin == null && td.oSleepMin == null && t !in a.noSleep)
            out += Q("schlaf:$t", "Kein Schlaf von letzter Nacht", "Vom Ring ist nichts angekommen. Was war los?", listOf("Ring nicht getragen" to "ringlos", "Nicht geschlafen" to "wach", "Kommt noch" to "spaeter"))
        // Auffällige Werte: gab es einen harmlosen Grund?
        // Wer sich krank gemeldet hat, wird drei Tage lang nicht jeden Morgen wieder gefragt
        if (Scores.monitor(a, t).level >= 1 && listOf("Alkohol", "Sauna").none { has(a, y, it) || has(a, t, it) } && (0L..3L).none { n -> dateMinus(t, n).let { has(a, it, "Krank") || Symptoms.ill(a, it) } } && a.tags.none { it.date == t })
            out += Q("grund:$t", "Deine Werte sind heute auffällig", "Ruhepuls, HRV oder Temperatur weichen ab. Gab es gestern einen Grund dafür? Die Antwort steht dann als Erklärung dabei – die Bewertung bleibt.", listOf("Alkohol" to "alkohol", "Sauna / heißes Bad" to "sauna", "Ich bin krank" to "krank", "Nichts davon" to "nein"))
        // Keine Rückfrage mehr nach einem Auftritt: Stress und späte Schlafenszeit zählen so, wie sie gemessen wurden.
        // Die Markierung „Auftritt / lange Nacht“ schaltet nur noch die Hinweise am Abend ab.
        // Krafttraining: der Puls sagt wenig über die Anstrengung
        a.workouts.filter { strength(it) && dayOf(it.start).let { k -> k == t || k == y } }.forEach { w ->
            out += Q("kraft:${w.id}", "Wie anstrengend war das Krafttraining?", "${w.durationMin.roundToInt()} Minuten. Beim Krafttraining unterschätzt der Puls die Belastung – deine Einschätzung gleicht das aus.", listOf("Leicht" to "leicht", "Mittel" to "mittel", "Hart" to "hart")) }
        // Zeitzone gewechselt
        val zone = ZoneId.systemDefault().id
        if (a.zone.isNotEmpty() && a.zone != zone)
            out += Q("zone:$zone:$t", "Neue Zeitzone erkannt", "Dein Handy läuft jetzt in einer anderen Zeitzone. Ich vermerke das bei deinen Schlafzeiten – gewertet werden sie wie gemessen.", listOf("Ja, ich bin auf Reise" to "ja", "Nein" to "nein"))
        // Gewichtssprung: warst das du?
        for (k in listOf(t, y)) { val w = a.days[k]?.weight ?: continue
            if (k in a.weightIgnore) continue
            val prev = (1L..30L).mapNotNull { n -> dateMinus(k, n).let { p -> a.days[p]?.weight?.takeIf { p !in a.weightIgnore } } }.take(5)
            if (prev.size < 3) continue
            val med = prev.sorted()[prev.size / 2]
            if (abs(w - med) >= maxOf(3.0, med * 0.04))
                out += Q("gewicht:$k", "Gewicht ${String.format(java.util.Locale.GERMANY, "%.1f", w)} kg – warst das du?", "Das weicht stark von deinen letzten Messungen ab (zuletzt etwa ${String.format(java.util.Locale.GERMANY, "%.1f", med)} kg).", listOf("Ja, das bin ich" to "ja", "Nein, jemand anderes" to "nein")) }
        // Nur der Ring hat Schritte gezählt: zu Fuß – oder Erschütterungen im Auto, Zug oder auf dem Rad?
        if (a.asked["fahrt:aus"] == null) for (k in listOf(t, y)) { val b = a.days[k]?.let { ringBlock(it) } ?: continue
            if (a.asked.keys.any { it.startsWith("fahrt:$k:") }) continue      // je Tag nur eine Frage
            out += Q("fahrt:$k:${b.first}-${b.second}", (if (k == t) "Heute" else "Gestern") + " ${b.first}–${b.second + 1} Uhr: zu Fuß oder Fahrt?",
                "In dieser Zeit hat nur der Ring Schritte gezählt (${b.third}). Bei einer Fahrt können das Erschütterungen sein – dann zähle ich sie nicht.",
                listOf("Zu Fuß" to "fuss", "War eine Fahrt" to "fahrt", "Nicht mehr fragen" to "aus"))
            break }
        return out.filter { it.id !in a.asked }
    }

    /** Antwort speichern und die Auswertung entsprechend anpassen. „skip“ heißt weggeklickt. */
    fun answer(a0: AppData, id: String, ans: String): AppData {
        // „Nicht mehr fragen“ darf beim Aufräumen alter Antworten nicht verloren gehen
        var a = a0.copy(asked = (a0.asked + (id to ans)).toList().let { l -> (l.filter { it.first == "fahrt:aus" } + l.filter { it.first != "fahrt:aus" }.takeLast(200)).toMap() })
        if (id.startsWith("fahrt:") && ans == "aus") a = a.copy(asked = a.asked + ("fahrt:aus" to "1"))
        val key = id.substringAfter(':'); val t = today(); val y = dateMinus(t, 1)
        when (id.substringBefore(':')) {
            "gig" -> if (ans == "ja") a = tag(a, key, GIG)
            "grund" -> when (ans) { "alkohol" -> a = tag(a, y, "Alkohol"); "sauna" -> a = tag(a, y, "Sauna"); "krank" -> a = tag(a, t, "Krank") }
            "schlaf" -> if (ans == "wach") a = a.copy(noSleep = (a.noSleep - "!$key" + key).distinct().takeLast(60))
            // auch weggeklickt gilt die neue Zeitzone als bekannt – sonst käme die Frage bei der Rückreise nie wieder
            "zone" -> { a = a.copy(zone = ZoneId.systemDefault().id); if (ans == "ja") a = tag(a, t, "Reise") }
            "gewicht" -> if (ans == "nein") a = a.copy(weightIgnore = (a.weightIgnore + key).distinct().takeLast(60))
        }
        return Scores.recomputeRecent(apply(a), 3)
    }

    /**
     * Die Nacht steht noch aus: Nach Mitternacht liegt für den neuen Tag höchstens ein kurzes Stück Schlaf vor (auf dem Sofa
     * eingenickt, unter 3 Std., vor 5 Uhr zu Ende). Das ist nicht „die Nacht“ – Schlafwert, Tagesform und Health Radar
     * warten, bis der richtige Schlaf da ist. Ab 12 Uhr gilt, was gemessen wurde.
     */
    fun nightPending(a: AppData, date: String, hour: Int = LocalTime.now().hour): Boolean {
        if (date != today() || hour >= 12 || date in a.noSleep) return false
        val d = a.days[date] ?: return false
        // Noch gar kein Schlaf, aber schon einzelne Werte des neuen Tages (z. B. Temperatur, Sauerstoff): daraus entsteht keine Tagesform.
        // Sonst startet die Energie um 0 Uhr mit einem viel zu niedrigen Wert
        val sl = d.sleepMin ?: d.oSleepMin ?: return a.asked["schlaf:$date"] != "ringlos" && (hour < 5 || listOf(d.restingHr, d.oRhr, d.hrv, d.oHrv).all { it == null })
        return sl < 180 && (d.wakeH?.let { it < 5.0 } ?: (hour < 6))
    }

    /**
     * Dein Tag endet erst mit dem Schlafen, spätestens um 4 Uhr. Bist du nach Mitternacht noch wach, zeigt die App weiter den
     * laufenden Tag: die Werte von gestern, dazu alles, was seit Mitternacht gemessen wurde. Gespeichert wird weiter je Kalendertag –
     * das hier ist nur die Sicht für Startseite, Widget und Uhr.
     */
    fun lateView(a: AppData, hour: Int = LocalTime.now().hour, minute: Int = LocalTime.now().minute): AppData {
        if (hour >= 4) return a
        val t = today(); val yd = a.days[dateMinus(t, 1)] ?: return a
        val td = a.days[t] ?: Day(t)
        if (td.carry) return a
        // schon richtig geschlafen (früh ins Bett, früh wieder auf): der neue Tag hat begonnen
        if ((td.sleepMin ?: td.oSleepMin) != null && !nightPending(a, t, hour)) return a
        fun sum(x: Double?, y: Double?) = if (x == null && y == null) null else (x ?: 0.0) + (y ?: 0.0)
        val m = yd.copy(date = t, carry = true,
            steps = if (yd.steps == null && td.steps == null) null else (yd.steps ?: 0) + (td.steps ?: 0),
            activeKcal = sum(yd.activeKcal, td.activeKcal), distanceM = sum(yd.distanceM, td.distanceM), floors = sum(yd.floors, td.floors),
            activeMin = sum(yd.activeMin, td.activeMin), azm = sum(yd.azm, td.azm), trimp = sum(yd.trimp, td.trimp),
            stressMin = sum(yd.stressMin, td.stressMin), recoveryMin = sum(yd.recoveryMin, td.recoveryMin),
            zoneMin = if (yd.zoneMin.size == 5 && td.zoneMin.size == 5) yd.zoneMin.zip(td.zoneMin) { p, q -> p + q } else yd.zoneMin,
            // immer: Stand um Mitternacht minus echter Verbrauch seitdem – nie ein für den neuen Tag geschätzter Startwert
            energy = yd.energy?.let { (it - Scores.sinceMidnight(td, hour, minute)).roundToInt().coerceIn(0, 100) }, hrLast = td.hrLast ?: yd.hrLast, hrLastAt = td.hrLastAt ?: yd.hrLastAt)
        return a.copy(days = a.days + (t to m))
    }

    /**
     * Daten ohne die Nacht-Ansicht: Läuft der Tag nach Mitternacht weiter, steckt „gestern“ zweimal in den Daten (als gestern und als heute).
     * Alles, was über mehrere Tage rechnet, nimmt diese Fassung – sonst zählt der Tag doppelt.
     */
    fun stored(a: AppData): AppData = if (a.days[today()]?.carry == true) a.copy(days = a.days - today()) else a
    /** Der Tag, um den es gerade geht: nach Mitternacht (Tag läuft weiter) noch gestern. */
    fun currentDate(a: AppData): String = if (a.days[today()]?.carry == true) dateMinus(today(), 1) else today()
    /** Einschlafzeit auf einer durchgehenden Skala: 23,5 = 23:30, 28 = 4 Uhr, 37 = 13 Uhr (Hauptschlaf erst am nächsten Tag). */
    fun bed(d: Day): Double? = d.bedH?.let { b -> val x = if (b < 12) b + 24 else b; val w = d.wakeH; if (x < 24 && w != null && w > x) x + 24 else x }

    /** Erklärung zum Tag aus deinen Angaben – ändert keine Bewertung. */
    fun note(a: AppData, date: String): String? = when {
        (0L..2L).any { has(a, dateMinus(date, it), "Reise") } -> "auf Reise"
        has(a, dateMinus(date, 1), GIG) -> "nach Auftritt"
        else -> null
    }
    /** Tage, die nicht in deine Normalwerte gehören: krank gemeldet oder deutlich erhöhte Temperatur. */
    fun sickDay(a: AppData, date: String) = has(a, date, "Krank") || Symptoms.ill(a, date) || (a.days[date]?.tempDev ?: 0.0) >= 0.6
}

package com.grabermusik.fitness

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Kennzahlen für Heute, Vitalwerte und Gesundheit – alle aus Uhr, Ring und Waage. */
object Daily {
    private fun dd(d: AppData, date: String, back: Long) = d.day(dateMinus(date, back))
    private fun sd(xs: List<Double>): Double { if (xs.size < 2) return 0.0; val m = xs.average(); return sqrt(xs.sumOf { (it - m) * (it - m) } / xs.size) }

    /** Tagschlaf eines Schlaftags: aus Health Connect, bestätigt erkannt und von dir eingetragen – überall gleich gezählt */
    fun napTotal(d: AppData, date0: String): Double {
        val x = d.day(date0); val date = if (x.carry) dateMinus(date0, 1) else date0
        fun ok(v: Double?) = v?.takeIf { it.isFinite() }?.coerceIn(0.0, 720.0) ?: 0.0
        /** "13:00–13:40" → Minuten des Tages (Beginn, Ende) */
        fun span(t: String): Pair<Int, Int>? = try {
            val (p, q) = t.trim().split("–").map { it.trim().split(":").let { v -> val h = v[0].toInt(); val m = v[1].toInt(); require(h in 0..23 && m in 0..59); h * 60 + m } }
            p to (if (q < p) q + 1440 else q)
        } catch (_: Exception) { null }
        // Gemessener Tagschlaf (Geräte; sonst bestätigte Puls-Schätzung) mit seinen Zeitfenstern
        val measured = mutableListOf<Triple<Int, Int, Double>>()
        fun addMeasured(text: String?, total: Double) {
            val spans = text.orEmpty().split(",").mapNotNull { span(it) }
            val len = spans.sumOf { it.second - it.first }.coerceAtLeast(1)
            if (spans.isEmpty()) { if (total > 0) measured += Triple(-1, -1, total); return }
            spans.forEach { sp -> measured += Triple(sp.first, sp.second, total * (sp.second - sp.first) / len) }
        }
        if (ok(x.napMin) > 0) addMeasured(x.napText, ok(x.napMin))
        else if (ok(x.oNapMin) > 0 && d.napOk[date] != false) addMeasured(x.oNapText, ok(x.oNapMin))   // vom Ring erkannt: zählt automatisch
        else if (d.napOk[date] == true) addMeasured(x.napGuess, ok(x.napGuessMin))
        // Von Hand eingetragen: überschneidet es einen gemessenen Tagschlaf, ist es derselbe → Mittelwert, sonst zusätzlich
        val manual = d.manualNaps[date].orEmpty().mapNotNull { e -> span(e)?.let { Triple(it.first, it.second, NapEntry.minutes(e)) } }
        var total = 0.0
        val usedManual = HashSet<Int>()
        measured.forEach { m ->
            val same = manual.withIndex().filter { (i, h) -> i !in usedManual && m.first >= 0 && h.first < m.second && m.first < h.second }
            same.forEach { usedManual += it.index }
            total += if (same.isEmpty()) m.third else (listOf(m.third) + same.map { it.value.third }).average()
        }
        manual.withIndex().filter { it.index !in usedManual }.forEach { total += it.value.third }
        return total.coerceIn(0.0, 1440.0)
    }

    /** Tagschlaf gesamt und die Stunde, in der der letzte endete */
    fun napInfo(d: AppData, date0: String): Pair<Double, Int?> {
        val x = d.day(date0); val date = if (x.carry) dateMinus(date0, 1) else date0
        val texts = listOfNotNull(x.napText, x.oNapText.takeIf { (x.napMin ?: 0.0) < 10 && d.napOk[date] != false }, x.napGuess.takeIf { d.napOk[date] == true && (x.napMin ?: 0.0) < 10 }) + d.manualNaps[date].orEmpty()
        val end = texts.flatMap { it.split(",") }.mapNotNull { it.substringAfterLast('–').trim().substringBefore(':').toIntOrNull() }.filter { it in 0..23 }.maxOrNull()
        return napTotal(d, date) to end
    }

    // ---------------- Aktivität
    /** Ein Faktor für alle Tagesziele – Handy, Uhr und Zifferblatt rechnen damit gleich. */
    fun factor(d: AppData, date: String = today()): Double {
        if (!d.settings.adaptGoals) return 1.0
        // Tagesform mal Ausgleich: nach einem anstrengenden Tag ruhiger, nach einem ruhigen darf es mehr sein
        return (formFactor(d, date) * Balance.factor(d, date)).coerceIn(0.6, 1.2)
    }
    private fun formFactor(d: AppData, date: String): Double {
        if (LocalDate.parse(date).dayOfWeek.value == d.settings.restDay) return 0.5   // Ruhetag: mit jedem Ausgleich ergibt das 0,6
        // Zeigt das Health Radar Belastung (z. B. erhöhte Temperatur), sinkt das Ziel – egal wie gut die Tagesform aussieht
        // und auch dann, wenn für heute noch keine Tagesform da ist (gestriger Befund gilt weiter)
        val radar = Scores.monitor(d, date).level
        if (radar >= 2) return 0.7
        val f = d.day(date).form ?: return if (radar == 1) 0.85 else 1.0
        if (radar == 1) return minOf(0.85, when { f >= 70 -> 1.0; f >= 55 -> 0.85; else -> 0.7 })
        return when { f >= 85 -> 1.1; f >= 70 -> 1.0; f >= 55 -> 0.85; else -> 0.7 }
    }
    /** Steht das Kalorienziel noch auf der Werkseinstellung, gilt es nicht als „eigenes Ziel“ – dann zählt dein persönlicher Schnitt. */
    fun ownKcalGoal(d: AppData) = d.settings.goals["Aktive Kalorien"]?.let { it > 0 && it != DEFAULT_GOALS["Aktive Kalorien"] } == true
    fun base(d: AppData, key: String) = (d.settings.goals[key]?.takeIf { it > 0 && it.isFinite() && (key != "Aktive Kalorien" || ownKcalGoal(d)) } ?: personalKcal(d, key) ?: DEFAULT_GOALS[key] ?: mapOf("Trainingstage" to 3.0, "Aktivzonen" to 150.0)[key] ?: 1.0)
    /** Ohne eigenes Kalorienziel: wie Oura aus dem eigenen 60-Tage-Schnitt (rund das 1,35-Fache), auf 25 gerundet */
    private fun personalKcal(d: AppData, key: String): Double? {
        if (key != "Aktive Kalorien") return null
        val v = (1L..60L).mapNotNull { dd(d, today(), it).activeKcal?.takeIf { k -> k > 0 } }
        if (v.size < 14) return null
        return (Math.round(v.average() * 1.35 / 25.0) * 25.0).coerceIn(300.0, 900.0)
    }
    /** Tagesziel nach Tagesform; Schlaf und Etagen bleiben fest */
    fun goal(d: AppData, key: String, date: String = today()) = (base(d, key) * (if (key == "Schlaf" || key == "Etagen") 1.0 else factor(d, date))).coerceAtLeast(1.0)
    fun kcalTarget(d: AppData, date: String = today()): Double = goal(d, "Aktive Kalorien", date).roundToInt().toDouble()
    fun targetText(d: AppData, date: String = today()): Pair<String, String> {
        val t = d.day(date); val target = kcalTarget(d, date); val k = t.activeKcal ?: 0.0
        // Überschrift nach Tageszeit und Tempo: Wo stehst du im Vergleich zu dem, was um diese Uhrzeit üblich wäre?
        val isToday = date == today()
        // läuft der Tag nach Mitternacht weiter, ist es „25 Uhr“ – nicht der Morgen eines neuen Tages
        val nowH = if (isToday) java.time.LocalTime.now().let { it.hour + it.minute / 60.0 + (if (t.carry) 24 else 0) } else 23.0
        // Nach einer langen Nacht beginnt der Tag später: bis 15 Uhr gilt die echte Aufwachzeit, der Tag endet dann entsprechend später
        val wake = (t.wakeH ?: 7.0).coerceIn(4.0, 15.0)
        val expected = ((nowH - wake) / (maxOf(22.0, wake + 12).coerceAtMost(24.0) - wake)).coerceIn(0.05, 1.0)       // Anteil des Ziels, der jetzt geschafft sein sollte
        val pace = k / (target * expected).coerceAtLeast(1.0)
        val easy = Scores.monitor(d, date).level >= 1 || Balance.level(d, date) > 0 || LocalDate.parse(date).dayOfWeek.value == d.settings.restDay
        val head = when {
            k >= target -> if (k >= target * 1.3) "Ziel übertroffen" else "Ziel erreicht"
            !isToday -> if (k >= target * 0.6) "Knapp verfehlt" else "Ruhiger Tag"
            nowH < maxOf(11.0, wake + 2) -> if (pace >= 1.0) "Starker Start" else "Der Tag beginnt"
            nowH >= 19 -> when { k >= target * 0.8 -> "Fast geschafft"; k >= target * 0.5 -> "Endspurt"; easy -> "Erholung geht vor"; else -> "Ruhiger Tag" }
            pace >= 1.15 -> "Voraus im Plan"
            pace >= 0.85 -> "Gut im Plan"
            pace >= 0.5 -> if (easy) "Ruhig, aber in Bewegung" else "Etwas hinterher"
            else -> if (easy) "Erholung geht vor" else "Noch viel Luft"
        }
        val f = t.form
        val rest = LocalDate.parse(date).dayOfWeek.value == d.settings.restDay
        val why = when {
            rest && d.settings.adaptGoals -> "Heute ist dein Ruhetag. Leichte Bewegung reicht, dein Ziel ist entsprechend niedriger."
            !d.settings.adaptGoals -> "Dein Aktivitätsziel ist fest eingestellt."
            Scores.monitor(d, date).level >= 1 -> "Dein Aktivitätsziel ist heute niedriger, weil das Health Radar Anzeichen von Belastung zeigt."
            Balance.level(d, date) != 0 -> Balance.text(d, date)!! + ". Dein Aktivitätsziel ist angepasst."
            f == null -> "Dein Aktivitätsziel richtet sich nach deinem Basiswert."
            f >= 85 -> "Dein Aktivitätsziel liegt über deinem Basiswert, weil deine Tagesform optimal ist."
            f >= 70 -> "Das heutige Aktivitätsziel entspricht deinem Basiswert, da deine Tagesform gut ist."
            else -> "Dein Aktivitätsziel ist heute niedriger, damit sich dein Körper erholen kann."
        }
        return head to why
    }

    data class Part(val name: String, val score: Int, val value: String)
    /** Aktivitätsbewertung 0–100 aus sechs Bausteinen über die letzten 7 Tage */
    fun activityScore(d: AppData, date: String = today()): Pair<Int, List<Part>>? {
        // Läuft der Tag nach Mitternacht weiter, ist „gestern“ derselbe Tag – nicht doppelt zählen
        val offs = if (d.day(date).carry) listOf(0L) + (2L..7L) else (0L..6L).toList()
        val days = offs.map { dd(d, date, it) }
        if (days.none { it.steps != null || it.activeKcal != null }) return null
        val parts = mutableListOf<Part>()
        // Tagesziele erreichen
        // Der laufende Tag wird an dem gemessen, was um diese Uhrzeit üblich wäre – sonst zieht jeder Morgen den Wert nach unten
        // gleiche Tageslänge wie in der Überschrift: Aufwachen bis 15 Uhr zählt, der Tag endet entsprechend später
        val nowShare = if (date == today() && !d.day(date).carry) java.time.LocalTime.now().let { n -> val w = (d.day(date).wakeH ?: 7.0).coerceIn(4.0, 15.0)
            ((n.hour + n.minute / 60.0 - w) / (maxOf(22.0, w + 12).coerceAtMost(24.0) - w)).coerceIn(0.1, 1.0) } else 1.0
        // Tage ohne Messung (keine Kalorien) sind unbekannt und zählen nicht als verfehlt
        val hit = offs.mapNotNull { i -> val x = dd(d, date, i); if (x.activeKcal == null && i > 0) null
            else ((x.activeKcal ?: 0.0) / (kcalTarget(d, x.date) * (if (i == 0L) nowShare else 1.0))).coerceIn(0.0, 1.0) }
        val full = days.count { x -> (x.activeKcal ?: 0.0) >= kcalTarget(d, x.date) }
        parts += Part("Tagesziele erreichen", (hit.average() * 100).roundToInt(), "$full von ${hit.size} Tagen")
        // Regelmäßig bewegen: Stunden mit Bewegung zwischen 9 und 17 Uhr
        val hourly = days.mapNotNull { Activity.hourly(it) }.takeIf { it.isNotEmpty() }
        val hToday = Activity.hourly(days.first())
        hourly?.let { h -> val r = h.map { it.done / it.of.toDouble() }.average(); parts += Part("Regelmäßig bewegen", (r * 100).roundToInt(), hToday?.let { "${it.done} von ${it.of} Stunden bisher" } ?: "Heute noch offen") }
        // Aktiv bleiben: lange Sitzphasen
        val t = d.day(date)
        if (t.hourSteps.size == 24 && t.hourSteps.sum() > 0) {      // ohne Schrittdaten unbekannt, nicht „den ganzen Tag ruhig“
            // die laufende Stunde ist noch nicht vorbei und zählt nicht als ruhig
            val wake = (t.wakeH ?: 7.0).toInt().coerceIn(0, 21); val now = if (date == today() && !t.carry) java.time.LocalTime.now().hour - 1 else 22
            val idle = (wake + 1..minOf(now, 22)).count { t.hourSteps[it] < 100 }
            // Wie bei Oura: einige ruhige Stunden gehören zu jedem Tag. Bis 4 Std. volle Punkte, danach 9 je weitere Stunde.
            parts += Part("Aktiv bleiben", (100 - (idle - 4).coerceAtLeast(0) * 9).coerceIn(0, 100), "$idle Std. ruhig")
        }
        // Trainingshäufigkeit und -umfang
        // Umfang je Tag: Zonenminuten der Uhr oder die Dauer erfasster Trainings – das Größere. Sonst zählen Tage ohne Uhr
        // als Trainingstag (Häufigkeit), aber mit 0 Minuten (Umfang), und beide Zeilen widersprechen sich.
        val zm = days.map { maxOf(Activity.zoneMinutes(it) ?: 0, WorkoutMerge.activeMin(d.workouts, LocalDate.parse(it.date)).roundToInt().coerceAtMost(180)) }
        val zone = java.time.ZoneId.systemDefault()
        val wDays = d.workouts.map { java.time.Instant.ofEpochMilli(it.start).atZone(zone).toLocalDate().toString() }.toSet()
        val trainDays = days.indices.count { i -> days[i].date in wDays || zm[i] >= 20 }
        val tdGoal = base(d, "Trainingstage").coerceAtLeast(1.0); val zGoal = base(d, "Aktivzonen").coerceAtLeast(1.0)
        parts += Part("Trainingshäufigkeit", (trainDays / tdGoal * 100).roundToInt().coerceAtMost(100), "$trainDays Tage mit viel Bewegung · Ziel ${tdGoal.roundToInt()}")
        parts += Part("Trainingsumfang", (zm.sum() / zGoal * 100).roundToInt().coerceAtMost(100), "${zm.sum()} von ${zGoal.roundToInt()} Min. in 7 Tagen")
        // Erholungszeit: mindestens ein ruhiger Tag
        // Nur Tage mit Messung zählen als ruhig – ein Tag ohne Uhr ist unbekannt, kein Ruhetag. Heute zählt erst am Abend mit.
        // Ein Spaziergang ist kein Training: er nimmt dem Tag nicht die Erholung, solange die Belastung niedrig bleibt
        val hard = d.workouts.filter { w -> listOf("geh", "spazier", "walk").none { w.sport.contains(it, true) } }.map { java.time.Instant.ofEpochMilli(it.start).atZone(zone).toLocalDate().toString() }.toSet()
        val rest = days.withIndex().count { (i, x) -> (i > 0 || date != today() || java.time.LocalTime.now().hour >= 20) &&
            x.trimpAll != null && Brain.watchWorn(x) && (Insights.strain(x.trimpAll) ?: 0.0) < 6 && x.date !in hard }
        parts += Part("Erholungszeit", if (rest >= 1) 100 else 60, if (rest == 1) "1 Tag ohne harte Belastung" else "$rest Tage ohne harte Belastung")
        // Gewichte nach Namen – fehlt ein Baustein (keine Stundenwerte), verrutschen die übrigen sonst
        val w = mapOf("Tagesziele erreichen" to 25, "Regelmäßig bewegen" to 15, "Aktiv bleiben" to 15, "Trainingshäufigkeit" to 15, "Trainingsumfang" to 20, "Erholungszeit" to 10)
        val score = parts.sumOf { p -> p.score * (w[p.name] ?: 10) } / parts.sumOf { w[it.name] ?: 10 }
        return score to parts
    }

    /** Cardio-Anstrengung heute: Stufe 0–4 aus den Zonenminuten */
    fun cardioEffort(d: AppData, date: String = today()): Pair<Int, Int> {
        val m = Activity.zoneMinutes(d.day(date)) ?: 0
        return m to when { m >= 60 -> 4; m >= 35 -> 3; m >= 15 -> 2; m >= 5 -> 1; else -> 0 }
    }

    // ---------------- Schlaf
    /** Innere Uhr: liegt die Schlafmitte bei deiner üblichen Zeit? */
    fun innerClock(d: AppData, date: String = today()): Pair<String, Double>? {
        val mid = d.day(date).sleepMid ?: return null
        val usual = (1L..21L).mapNotNull { dd(d, date, it).sleepMid }.sorted().takeIf { it.size >= 5 }?.let { it[it.size / 2] } ?: return null
        val diff = mid - usual
        return (if (abs(diff) <= 0.75) "Übereinstimmend" else if (diff > 0) "Später als üblich" else "Früher als üblich") to diff
    }
    /** Schlafzeitenkonstanz über 14 Tage */
    fun regularity(d: AppData, date: String = today()): Triple<String, Int, List<Double>>? {
        val s0 = Situ.stored(d)
        val beds = (13L downTo 0L).mapNotNull { Situ.bed(dd(s0, date, it)) }
        if (beds.size < 5) return null
        val s = sd(beds)
        val score = (100 - s * 60).roundToInt().coerceIn(0, 100)
        return Triple(when { s < 0.5 -> "Optimal"; s < 0.8 -> "Gut"; s < 1.2 -> "Mittelmäßig"; else -> "Luft nach oben" }, score, beds)
    }
    /** Schlafdefizit der letzten 14 Tage gegen dein Schlafziel; Nickerchen zählen mit */
    /** Langzeit-Stress: die letzten 4 Wochen gegen deine 4 Wochen davor. Stichtag ist der letzte Montag – der Wert ändert sich also nur wöchentlich. */
    class LongStress(val level: Int, val label: String, val text: String, val parts: List<Pair<String, String>>, val weeks: List<Double>)
    fun longStress(d: AppData): LongStress? {
        val e = Eff(d.settings, d)
        val anchor = LocalDate.now().let { it.minusDays((it.dayOfWeek.value - 1).toLong()) }.toString()
        fun span(a: Long, b: Long, f: (Day) -> Double?) = (a..b).mapNotNull { f(d.day(dateMinus(anchor, it))) }
        // nur Tage mit Tagespuls: ohne Uhr gibt es keine Stressmessung
        val st = span(1, 28) { x -> x.stressNet?.takeIf { x.stressCurve.count { q -> q >= 0 } >= 24 } }
        if (st.size < 10) return null
        val stOld = span(29, 56) { x -> x.stressNet?.takeIf { x.stressCurve.count { q -> q >= 0 } >= 24 } }
        var pts = 0.0; val parts = mutableListOf<Pair<String, String>>()
        val avg = st.average()
        pts += when { avg >= 150 -> 2.0; avg >= 80 -> 1.0; else -> 0.0 }
        parts += "Stress am Tag" to "Ø ${avg.roundToInt()} Min." + (if (stOld.size >= 10) " · davor ${stOld.average().roundToInt()}" else "")
        if (stOld.size >= 10 && avg > stOld.average() * 1.3 && avg - stOld.average() >= 20) pts += 0.5
        val hv = span(1, 28) { e.hrv(it) }; val hvOld = span(29, 84) { e.hrv(it) }
        if (hv.size >= 10 && hvOld.size >= 14) { val ch = (hv.average() - hvOld.average()) / hvOld.average() * 100
            pts += when { ch <= -10 -> 1.5; ch <= -5 -> 0.75; else -> 0.0 }
            parts += "HRV nachts" to "${hv.average().roundToInt()} ms · ${if (ch >= 0) "+" else ""}${ch.roundToInt()} % zu vorher" }
        val rh = span(1, 28) { e.rhr(it) }; val rhOld = span(29, 84) { e.rhr(it) }
        if (rh.size >= 10 && rhOld.size >= 14) { val ch = rh.average() - rhOld.average()
            pts += when { ch >= 3 -> 1.0; ch >= 1.5 -> 0.5; else -> 0.0 }
            parts += "Ruhepuls nachts" to "${rh.average().roundToInt()} bpm · ${if (ch >= 0) "+" else ""}${n1(ch)} zu vorher" }
        val sl = span(1, 28) { it.sleepScore?.toDouble() }
        if (sl.size >= 10) { val low = sl.count { it < 70 } * 100 / sl.size
            pts += when { low >= 50 -> 1.0; low >= 30 -> 0.5; else -> 0.0 }
            parts += "Nächte mit schwachem Schlaf" to "$low %" }
        val level = when { pts >= 3.0 -> 2; pts >= 1.5 -> 1; else -> 0 }
        val weeks = (0..3).map { w -> span(1L + w * 7, 7L + w * 7) { it.stressNet }.let { if (it.isEmpty()) 0.0 else it.average() } }.reversed()
        return LongStress(level, listOf("Niedrig", "Mittel", "Hoch")[level], when (level) {
            2 -> "Über vier Wochen sammelt sich Stress an: viel Anspannung am Tag und die Nacht gleicht es nicht mehr aus. Plane bewusst ruhige Tage und frühere Bettzeiten ein."
            1 -> "Dein Körper trägt etwas mehr Last als sonst. Noch kein Grund zur Sorge – achte auf Pausen und regelmäßigen Schlaf."
            else -> "Stress und Erholung halten sich über die letzten vier Wochen die Waage." }, parts, weeks)
    }
    private fun n1(v: Double) = String.format(java.util.Locale.GERMANY, "%.1f", v)

    fun sleepDebt(d0: AppData, date0: String = today()): Triple<String, Double, List<Double>>? {
        val d = Situ.stored(d0); val date = if (d0.day(date0).carry) dateMinus(date0, 1) else date0
        val e = Eff(d.settings, d); val goal = d.settings.goals["Schlaf"] ?: 480.0
        // steht die Nacht noch aus (nur eingenickt), zählt der neue Tag noch nicht
        val per = (13L downTo 0L).map { dd(d, date, it) }.filterNot { Situ.nightPending(d, it.date) }.mapNotNull { x -> e.sleep(x)?.let { it + napTotal(d, x.date) } }
        if (per.size < 5) return null
        var debt = 0.0; val series = mutableListOf<Double>()
        per.forEach { s -> debt = (debt + (goal * 0.9 - s)).coerceAtLeast(0.0); series += debt }
        return Triple(when { debt < 30 -> "Keine"; debt < 120 -> "Gering"; debt < 300 -> "Mäßig"; else -> "Hoch" }, debt, series)
    }
    /** Atemfrequenz nachts: konstant oder schwankend */
    fun breathing(d: AppData, date: String = today()): String? {
        val e = Eff(d.settings, d)
        val v = e.resp(d.day(date)) ?: return null
        val base = (1L..14L).mapNotNull { e.resp(dd(d, date, it)) }.takeIf { it.size >= 4 } ?: return "Konstant"
        return if (abs(v - base.average()) <= maxOf(0.8, 1.5 * sd(base))) "Konstant" else "Verändert"
    }

    /** Vorherrschende Stufe aller wachen Stunden eines Tages (die Kurve enthält keinen Schlaf) */
    fun dayStress(d: AppData, date: String): Int? {
        val c = d.day(date).stressCurve.filter { it >= 0 }; if (c.size < 8) return null
        return c.average().roundToInt().coerceIn(0, 3)
    }

    // ---------------- Herz
    /** Herz-Kreislauf-Alter (wie Ouras kardiovaskuläres Alter): nur die Herzwerte aus dem biologischen Alter –
     *  Ruhepuls, VO₂max, HRV, Ausdauer, BMI, Blutdruck. Positiv = jünger. */
    private val CARDIO = setOf("Ruhepuls", "HRV", "VO₂max", "Ausdauer", "BMI", "Blutdruck")
    fun cardioAge(d: AppData, back: Long = 0): Double? {
        // Ouras gemessenes kardiovaskuläres Alter (Pulswelle) hat Vorrang vor der Schätzung
        val real = Insights.age(d.settings)
        val oura = (back..back + 30).firstNotNullOfOrNull { dd(d, today(), it).oVascAge }
        if (oura != null && real != null) return real - oura
        return Insights.bioAge(d, back)?.let { b -> -b.parts.filter { it.name in CARDIO }.sumOf { it.years } }
    }
    fun endurance(vo2: Double): String = when { vo2 >= 48 -> "Sehr hoch"; vo2 >= 42 -> "Hoch"; vo2 >= 36 -> "Gut"; vo2 >= 30 -> "Mittel"; else -> "Niedrig" }
    fun lastVo2(d: AppData): Double? = (0L..90L).firstNotNullOfOrNull { dd(d, today(), it).vo2 } ?: (0L..180L).firstNotNullOfOrNull { dd(d, today(), it).oVo2 }
    /** Letzter Puls des Tages von der Uhr, mit Stunde */
    fun currentHr(d: AppData, date: String = today()): Pair<Int, Int>? {
        val t = d.day(date)
        // Der letzte Messwert sagt mehr über „jetzt“ als der Stundenschnitt – solange er nicht älter als 3 Stunden ist
        if (date == today() && t.hrLast != null && t.hrLastAt != null && t.hrLast in 25.0..230.0 && System.currentTimeMillis() - t.hrLastAt < 3 * 3600_000L)
            return t.hrLast.roundToInt() to java.time.Instant.ofEpochMilli(t.hrLastAt).atZone(java.time.ZoneId.systemDefault()).hour
        val h = t.hourHr; val i = h.indexOfLast { it > 0 }
        if (i >= 0) return h[i].roundToInt() to i
        // Morgens, bevor die Uhr Tagespuls liefert: letzter Wert des Rings aus der Nacht (wie Oura)
        val wake = (t.wakeH ?: 7.0).toInt().coerceIn(0, 23)
        val n = t.nightHr.indexOfLast { it > 0 }
        if (n >= 0) return t.nightHr[n] to wake
        // sonst wenigstens der Ruhepuls der Nacht
        return (t.restingHr ?: t.oRhr)?.roundToInt()?.let { it to wake }
    }

    // ---------------- Datenlücken: kurz sagen, warum Werte fehlen oder ungewöhnlich sind
    /**
     * Durchgemachte Nacht selbst erkennen: kein Schlaf aufgezeichnet, aber zwischen 1 und 6 Uhr in mindestens drei Stunden
     * Schritte oder ein Puls wie am Tag. Gilt für heute (ab 9 Uhr) und gestern. „!Datum“ heißt: du hast widersprochen.
     */
    fun detectNoSleep(a: AppData): AppData {
        val e = Eff(a.settings, a); var out = a.noSleep
        val base = (1L..30L).mapNotNull { e.rhr(a.day(dateMinus(today(), it))) }.takeIf { it.size >= 3 }?.average()
        for (n in 0L..1L) {
            val k = dateMinus(today(), n); val t = a.days[k] ?: continue
            if (k in out || "!$k" in out || t.sleepMin != null || t.oSleepMin != null) continue
            if (n == 0L && java.time.LocalTime.now().hour < 9) continue
            val awakeHours = (1..5).count { h -> t.hourSteps.getOrElse(h) { 0 } >= 60 || (base != null && t.hourHr.getOrElse(h) { 0.0 } >= base + 15) }
            // Uhr (Schritte, Puls) oder Ring (Pulswerte als „wach“ gekennzeichnet) – eines von beiden genügt
            // Spät ins Bett ist keine durchgemachte Nacht: Solange der Schlaf noch nicht übertragen ist, sieht beides gleich aus.
            // Darum gilt die Uhr nur, wenn seit 1 Uhr keine vier Stunden am Stück Ruhe war (sonst hast du vermutlich geschlafen).
            fun quiet(h: Int) = t.hourSteps.getOrElse(h) { 0 } < 30 && (base == null || t.hourHr.getOrElse(h) { 0.0 } < base + 10)
            val until = if (n == 0L) java.time.LocalTime.now().hour - 1 else 14
            var run = 0; var longest = 0
            for (h in 1..until) { if (quiet(h)) { run++; longest = maxOf(longest, run) } else run = 0 }
            if ((awakeHours >= 3 && longest < 4) || (t.oAwakeNightH ?: 0) >= 3) out = out + k
        }
        // erledigte Einträge aufräumen: sobald Schlaf für den Tag da ist, braucht es die Markierung nicht mehr
        out = out.filter { x -> a.days[x.removePrefix("!")]?.let { it.sleepMin == null && it.oSleepMin == null } ?: false }.takeLast(60)
        return if (out == a.noSleep) a else a.copy(noSleep = out)
    }

    data class Gap(val text: String, val route: String?, val action: String? = null)
    fun gaps(d: AppData, now: java.time.LocalTime = java.time.LocalTime.now()): List<Gap> {
        val t = d.day(today()); val out = mutableListOf<Gap>()
        val hourNow = now.hour
        val noSl = t.sleepMin == null && t.oSleepMin == null
        if (today() in d.noSleep && noSl) out += Gap("Nacht durchgemacht erkannt – Schlaf zählt heute als 0", null, "geschlafen")
        else if (d.asked["schlaf:${today()}"] == "ringlos" && noSl) out += Gap("Ring letzte Nacht nicht getragen – heute ohne Schlafwert und Tagesform", null)
        else if (hourNow >= 9 && noSl) out += Gap("Schlaf noch nicht da – öffne kurz die Oura-App, dann kommt er an", "quellen")
        if (d.lastSync > 0 && System.currentTimeMillis() - d.lastSync > 6 * 3600_000L) out += Gap("Letzter Abgleich vor über 6 Stunden – zum Aktualisieren nach unten ziehen", null)
        return out
    }

    // ---------------- Langfristig (Gesundheit)
    /** pos: Lage auf der Skala 0 (braucht Aufmerksamkeit) … 1 (in Bestform), fein abgestuft für die Spur „woher“ */
    data class Area(val key: String, val title: String, val icon: String, val status: String, val rank: Int, val chip: String, val pos: Float = (rank + 0.5f) / 4f)
    private fun lerp(v: Double, xs: List<Double>): Float {
        val ys = listOf(0f, 0.25f, 0.5f, 0.75f, 1f)
        if (v <= xs.first()) return 0f; if (v >= xs.last()) return 1f
        val i = (0 until xs.size - 1).first { v < xs[it + 1] }
        return ys[i] + ((v - xs[i]) / (xs[i + 1] - xs[i])).toFloat() * 0.25f
    }
    private val LABELS = listOf("BRAUCHT AUFMERKSAMKEIT", "IM AUGE BEHALTEN", "SIEHT GUT AUS", "IN BESTFORM")
    /** rank: 0 braucht Aufmerksamkeit … 3 in Bestform; [back] Tage zurück (für den Vergleich mit früher) */
    fun areas(d: AppData, back: Long = 0): List<Area> {
        val out = mutableListOf<Area>()
        val end = dateMinus(today(), back); val endDate = LocalDate.now().minusDays(back)
        val sleeps = (0L..29L).mapNotNull { dd(d, end, it).sleepScore }
        if (sleeps.size >= 5) { val m = sleeps.average().roundToInt()
            val r = when { m >= 82 -> 3; m >= 74 -> 2; m >= 65 -> 1; else -> 0 }
            out += Area("schlaf", "Schlafgesundheit", "☾", LABELS[r], r, "Üblicher Schlafwert: $m", lerp(m.toDouble(), listOf(50.0, 65.0, 74.0, 82.0, 95.0))) }
        StressLogic.cumulativeScore(d, endDate)?.let { c -> val l = StressLogic.cumulativeLevel(c); val res = StressLogic.resilience(d, endDate)?.level ?: 2
            val r = when { l == 0 && res >= 2 -> 3; l == 0 -> 2; l == 1 -> 1; else -> 0 }
            val within = ((50 - c) / 250f).coerceIn(-0.1f, 0.1f)
            out += Area("stress", "Stressbewältigung", "≈", LABELS[r], r, "Kumulativer Stress: ${StressLogic.CUM[l]}", ((r + 0.5f) / 4f + within).coerceIn(0f, 1f)) }
        cardioAge(d, back)?.let { a ->
            val r = when { a >= 3 -> 3; a >= -1 -> 2; a >= -4 -> 1; else -> 0 }
            out += Area("herz", "Herzgesundheit", "♡", LABELS[r], r,
                "Herz-Kreislauf-Alter: " + (if (a >= 0) "${a.de(1)} Jahre jünger" else "${(-a).de(1)} Jahre älter"), lerp(a, listOf(-8.0, -4.0, -1.0, 3.0, 8.0))) }
        return out
    }
    data class Habit(val title: String, val icon: String, val value: String, val unit: String, val text: String, val avg30: Double?, val avg60: Double?, val goal: Double?, val areas: List<String>)
    fun habits(d: AppData): List<Habit> {
        fun avg(n: Long, f: (Day) -> Double?) = (1L..n).mapNotNull { f(dd(d, today(), it)) }.filter { it > 0 }   /* der laufende Tag ist noch nicht fertig */ .takeIf { it.size >= 3 }?.average()
        val out = mutableListOf<Habit>()
        val kGoal = base(d, "Aktive Kalorien")
        avg(30) { it.activeKcal }?.let { a -> out += Habit("AKTIVER KALORIENVERBRAUCH", "♨", a.roundToInt().de(), "Kalorien/Tag",
            if (a >= kGoal) "Du erreichst dein Basisziel im Schnitt. So unterstützt du Herz und Stoffwechsel." else "Messwerte wie diese schwanken. Für Herz und Stoffwechsel hilft ein Aktivitätsniveau, das sich am jeweiligen Tag richtig anfühlt.",
            a, avg(60) { it.activeKcal }, kGoal, listOf("Herz", "Stoffwechsel")) }
        val sGoal = base(d, "Schritte")
        avg(30) { it.steps?.toDouble() }?.let { a -> out += Habit("DURCHSCHN. SCHRITTE", "👣", a.roundToInt().de(), "Schritte/Tag",
            if (a >= sGoal) "Du hältst einen Schrittdurchschnitt über deinem Basisziel. Weiter so!" else "Bewegung ist ein wichtiger Faktor für langfristige Gesundheit. Jeder zusätzliche Spaziergang zählt.",
            a, avg(60) { it.steps?.toDouble() }, sGoal, listOf("Herz", "Stoffwechsel")) }
        regularity(d)?.let { (l, _, _) -> out += Habit("SCHLAFZEITENKONSTANZ", "☾", l, "",
            if (l == "Optimal" || l == "Gut") "Dein Schlafrhythmus war in den letzten zwei Wochen ziemlich konstant. Bleib bei regelmäßigen Schlafens- und Aufstehzeiten." else "Deine Schlafenszeiten schwanken. Feste Zeiten, auch am Wochenende, verbessern die Schlafqualität.",
            null, null, null, listOf("Schlaf")) }
        return out
    }
}

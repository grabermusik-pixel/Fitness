package com.grabermusik.fitness

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Auswertungen nach dem Vorbild von Oura, Whoop und Garmin. Alles aus deinen eigenen Daten berechnet. */
object Insights {
    private fun d(data: AppData, n: Long) = data.day(dateMinus(today(), n))
    private fun List<Double>.avg() = if (isEmpty()) null else average()
    fun age(s: Settings) = if (s.birthYear > 0) LocalDate.now().year - s.birthYear else null
    fun hrMax(s: Settings) = 208 - 0.7 * (age(s) ?: 35)

    // ---------------- Belastung (wie Whoop Strain, 0–21)
    fun strain(trimp: Double?): Double? = trimp?.let { 21 * (1 - exp(-it / 180)) }

    data class StrainTarget(val low: Double, val high: Double, val text: String)
    fun strainTarget(form: Int?): StrainTarget = when {
        form == null -> StrainTarget(8.0, 12.0, "Noch keine Tagesform – mittlere Belastung")
        form >= 85 -> StrainTarget(14.0, 18.0, "Sehr gut erholt – heute darf es fordernd werden")
        form >= 70 -> StrainTarget(10.0, 14.0, "Gut erholt – normales Training")
        form >= 55 -> StrainTarget(6.0, 10.0, "Mäßig erholt – locker bleiben")
        else -> StrainTarget(0.0, 6.0, "Erholung zuerst – Spaziergang, Dehnen, Ruhe")
    }

    /** Tagesziel für die Belastung: Tagesform, dazu Health Radar und die Belastung der letzten 7 Tage. */
    fun strainTarget(data: AppData, form: Int?, date: String = today()): StrainTarget {
        val lv = Balance.level(data, date); val bt = Balance.text(data, date)
        val shift = when (lv) { 2 -> -4.0; 1 -> -2.0; -1 -> 2.0; else -> 0.0 }
        val base = strainTarget(form).let { b -> if (lv == 0 || bt == null) b else StrainTarget((b.low + shift).coerceIn(0.0, 16.0), (b.high + shift).coerceIn(4.0, 19.0), bt) }
        val radar = Scores.monitor(data, date).level
        if (radar >= 2) return StrainTarget(0.0, 5.0, "Dein Körper ist belastet – heute nur Ruhe und leichte Bewegung")
        if (radar == 1 && base.high > 10.0) return StrainTarget(6.0, 10.0, "Erste Anzeichen von Belastung – heute locker bleiben")
        // Gleicher Ruhetag wie beim Aktivitätsziel – sonst heißt es dort „Ruhetag“ und hier „normales Training“
        if (data.settings.adaptGoals && LocalDate.parse(date).dayOfWeek.value == data.settings.restDay && base.high > 6.0)
            return StrainTarget(0.0, 6.0, "Heute ist dein Ruhetag – leichte Bewegung reicht")
        if (date != today()) return base
        val ratio = status(data).ratio
        return when {
            ratio != null && ratio > 1.5 && base.high > 10.0 -> StrainTarget(6.0, 10.0, "Die letzten 7 Tage waren sehr fordernd – heute locker, damit die Erholung nachkommt")
            lv <= 0 && ratio != null && ratio < 0.6 && form != null && form >= 70 && base.high < 18.0 -> StrainTarget(base.low + 1, base.high + 1, base.text + " – und du hast zuletzt wenig trainiert, es darf etwas mehr sein")
            else -> base
        }
    }

    // ---------------- Trainingszustand (wie Garmin)
    data class Status(val name: String, val text: String, val acute: Double, val chronic: Double, val ratio: Double?, val focus: List<Double>, val recoveryH: Int, val vo2: Double?, val vo2Estimated: Boolean)
    fun status(data0: AppData): Status {
        val data = Situ.stored(data0)
        // Nur Tage, an denen die Uhr getragen wurde: ein Tag ohne Uhr ist „unbekannt“, kein Ruhetag.
        // Der laufende Tag zählt erst ab dem Abend mit, sonst sieht jeder Vormittag wie ein Einbruch aus.
        val first = if (java.time.LocalTime.now().hour >= 19) 0L else 1L
        fun load(n: Long) = d(data, n).let { x -> if (Brain.watchWorn(x) || (x.trimpAll ?: 0.0) > 0) x.trimpAll ?: 0.0 else null }
        val a7 = (first..first + 6).mapNotNull { load(it) }; val c28 = (first..first + 27).mapNotNull { load(it) }
        val acute = if (a7.size >= 4) a7.average() * 7 else 0.0
        val chronic = if (c28.size >= 10) c28.average() * 7 else 0.0
        val ratio = if (chronic > 30 && a7.size >= 4) acute / chronic else null
        val strained = Scores.monitor(data, today()).level >= 1
        val hrv7 = (0L..6L).mapNotNull { Eff(data.settings, data).hrv(d(data, it)) }.avg()
        val hrv28 = (0L..27L).mapNotNull { Eff(data.settings, data).hrv(d(data, it)) }.avg()
        val tired = hrv7 != null && hrv28 != null && hrv7 < hrv28 * 0.9
        // „Überlastet“ heißt: viel trainiert UND der Körper zeigt es. Viel Training allein ist noch keine Überlastung.
        val rhr7 = (0L..6L).mapNotNull { Eff(data.settings, data).rhr(d(data, it)) }.avg()
        val rhr28 = (0L..27L).mapNotNull { Eff(data.settings, data).rhr(d(data, it)) }.avg()
        val form3 = (0L..2L).mapNotNull { d(data, it).form?.toDouble() }.avg()
        val form28 = (3L..27L).mapNotNull { d(data, it).form?.toDouble() }.takeIf { it.size >= 5 }?.avg()
        val signs = listOfNotNull(
            "deine HRV sinkt".takeIf { tired },
            "dein Ruhepuls steigt".takeIf { rhr7 != null && rhr28 != null && rhr7 > rhr28 + 2 },
            "deine Tagesform lässt nach".takeIf { form3 != null && (form3 < 60 || (form28 != null && form3 < form28 - 8)) },
            "das Health Radar zeigt Belastung".takeIf { strained })
        val seen = if (signs.size > 1) signs.dropLast(1).joinToString(", ") + " und " + signs.last() else signs.firstOrNull()
        val known = hrv7 != null || rhr7 != null || form3 != null
        val (name, text) = when {
            ratio == null -> "Aufbau" to "Noch zu wenig Trainingsdaten. Nach etwa zwei Wochen mit Training gibt es einen Zustand."
            ratio > 1.5 && seen != null -> "Überlastung" to "Deine Belastung der letzten 7 Tage liegt weit über deinem Schnitt, und $seen. Plane Ruhetage ein."
            ratio > 1.5 -> "Viel trainiert" to "Deine Belastung der letzten 7 Tage liegt weit über deinem Schnitt. " + (if (known) "Dein Körper hält bisher gut mit. Ein ruhiger Tag hilft, dass das so bleibt." else "Ob dein Körper mithält, zeigen die nächsten Nächte.")
            ratio > 1.15 && seen != null -> "Angestrengt" to "Du trainierst viel, aber $seen. Der Körper kommt mit der Erholung nicht nach."
            ratio > 1.15 -> "Produktiv" to "Mehr Belastung als üblich und der Körper hält mit – so wird deine Form besser."
            ratio >= 0.85 -> "Halten" to "Belastung wie gewohnt. Deine Form bleibt stabil."
            strained && ratio < 0.85 -> "Erholung" to "Weniger Belastung als üblich – das passt, solange das Health Radar Anzeichen von Belastung zeigt. Erst wieder steigern, wenn die Werte ruhig sind."
            ratio >= 0.6 -> "Erholung" to "Weniger Belastung als üblich. Gut nach harten Wochen, danach wieder steigern."
            else -> "Abbau" to "Deutlich weniger Training als sonst. Ohne Steigerung baut die Form ab."
        }
        val z = (0L..27L).map { d(data, it).zoneMin }.filter { it.size == 5 }
        val low = z.sumOf { it[0] + it[1] }; val high = z.sumOf { it[2] + it[3] }; val ana = z.sumOf { it[4] }
        val tot = low + high + ana
        val focus = if (tot > 0) listOf(low / tot, high / tot, ana / tot) else emptyList()
        // Erholungszeit: abklingende Belastung der letzten 3 Tage, verlängert bei schlechter Tagesform
        val hourNow = java.time.LocalTime.now().hour
        var load = 0.0
        (0L..2L).forEach { n -> val tr = d(data, n).trimpAll ?: 0.0; val hoursAgo = (n * 24 + hourNow - 12).coerceAtLeast(0); load += tr * exp(-hoursAgo / 30.0) }
        val form = d(data, 0).form ?: 75
        val rec = (load * 0.35 * (1.6 - form / 100.0) - 6).coerceIn(0.0, 72.0).roundToInt()
        val vo2m = (0L..89L).firstNotNullOfOrNull { d(data, it).vo2 } ?: (0L..179L).firstNotNullOfOrNull { d(data, it).oVo2 }
        val rhr = (0L..13L).mapNotNull { Eff(data.settings, data).rhr(d(data, it)) }.avg()
        val vo2 = vo2m ?: rhr?.takeIf { it > 25 }?.let { (15.3 * hrMax(data.settings) / it).coerceIn(15.0, 90.0) }
        return Status(name, text, acute, chronic, ratio, focus, rec, vo2, vo2m == null && vo2 != null)
    }

    // ---------------- Stress tagsüber, Resilienz, kumulativer Stress (wie Oura)
    data class Stress(val stressMin: Double?, val recoveryMin: Double?, val dayText: String, val resilience: String?, val resilienceScore: Int?, val cumulative: String?, val cumulativeScore: Int?, val cumulativeText: String)
    fun stress(data: AppData): Stress {
        val t = d(data, 0)
        val sn = t.stressNet
        val dayText = when {
            sn == null -> "Noch kein Tagespuls von heute"
            sn < 30 && (t.recoveryMin ?: 0.0) > 60 -> "Entspannter Tag"
            sn > (t.recoveryMin ?: 0.0) * 1.5 && sn > 60 -> "Stressiger Tag – plane eine Pause ein"
            else -> "Ausgeglichen"
        }
        // Resilienz und kumulativer Stress kommen aus einer Quelle (StressLogic), damit Seiten, Coach und Fragen dasselbe sagen
        val rs = StressLogic.resilience(data)
        val res = rs?.score; val resName = rs?.let { StressLogic.RES[it.level] }
        val cum = StressLogic.cumulativeScore(data, java.time.LocalDate.now())
        val cumName = cum?.let { StressLogic.CUM[StressLogic.cumulativeLevel(it)] }
        val cumText = when (cum?.let { StressLogic.cumulativeLevel(it) }) {
            null -> "Braucht mindestens drei Tage mit Tagespuls."
            2 -> "Der Stress hat sich diese Woche angestaut. Mehr Schlaf, weniger Intensität."
            1 -> "Etwas Stress hat sich angesammelt. Plane bewusst Erholung ein."
            else -> "Dein Körper baut Stress gut ab."
        }
        return Stress(t.stressNet, t.recoveryMin, dayText, resName, res, cumName, cum, cumText)
    }

    // ---------------- Biologisches Alter (wie Whoop Healthspan)
    data class AgePart(val name: String, val value: String, val years: Double)
    data class BioAge(val age: Double, val real: Int, val parts: List<AgePart>, val pace: Double?)
    fun bioAge(data: AppData, offset: Long = 0): BioAge? {
        val real = age(data.settings) ?: return null
        val e = Eff(data.settings, data)
        fun span(f: (Day) -> Double?) = (offset..offset + 29).mapNotNull { f(d(data, it)) }.avg()
        val parts = mutableListOf<AgePart>()
        span { e.rhr(it) }?.let { parts += AgePart("Ruhepuls", "${it.roundToInt()} bpm", ((it - 60) * 0.25).coerceIn(-3.0, 4.0)) }
        span { e.hrv(it) }?.let { val norm = (62 - 0.7 * (real - 20)).coerceAtLeast(18.0); parts += AgePart("HRV", "${it.roundToInt()} ms · Altersnorm ${norm.roundToInt()}", (-(it - norm) / norm * 2).coerceIn(-1.5, 1.5)) }  // HRV ist sehr persönlich – Altersnorm nur schwach gewichtet
        // gleiche Reihenfolge wie überall: Uhr, sonst Ouras Messwert, erst dann die Schätzung aus dem Ruhepuls
        val vo2 = (offset..offset + 89).firstNotNullOfOrNull { d(data, it).vo2 } ?: (offset..offset + 179).firstNotNullOfOrNull { d(data, it).oVo2 } ?: span { e.rhr(it) }?.takeIf { it > 25 }?.let { (15.3 * hrMax(data.settings) / it).coerceIn(15.0, 90.0) }
        vo2?.let { val norm = (if (data.settings.sex == "Weiblich") 43.0 else 50.0) - 0.35 * (real - 20); parts += AgePart("VO₂max", "${it.de(1)} · üblich ${norm.de(0)}", (-(it - norm) * 0.4).coerceIn(-5.0, 5.0)) }
        span { e.sleep(it) }?.let { h -> val hh = h / 60; parts += AgePart("Schlafdauer", hm(h) + " Std.", if (hh in 7.0..8.75) -0.7 else (abs(hh - 7.8) * 1.2).coerceAtMost(3.0)) }
        val mids = (offset..offset + 13).mapNotNull { d(data, it).sleepMid }
        if (mids.size >= 5) { val m = mids.average(); val sd = sqrt(mids.sumOf { (it - m) * (it - m) } / mids.size); parts += AgePart("Schlafrhythmus", "±${(sd * 60).roundToInt()} min", when { sd < 0.5 -> -0.6; sd < 0.9 -> 0.0; else -> (sd - 0.9) * 2.0 }.coerceAtMost(2.0)) }
        span { it.steps?.toDouble() }?.let { parts += AgePart("Schritte", it.roundToInt().de() + " am Tag", when { it >= 10000 -> -1.0; it >= 7000 -> -0.5; it >= 5000 -> 0.3; else -> 1.5 }) }
        // Tage ohne Uhr sind unbekannt, nicht 0 – auf eine Woche hochgerechnet aus den gemessenen Tagen
        val zs = (offset..offset + 27).mapNotNull { Activity.zoneMinutes(d(data, it))?.toDouble() }; val zMin = if (zs.isEmpty()) 0.0 else zs.average() * 7
        if (zs.size >= 7) parts += AgePart("Ausdauer", "${zMin.roundToInt()} Aktivzonen-Min. pro Woche", when { zMin >= 150 -> -1.2; zMin >= 75 -> -0.3; else -> 1.0 })
        val since = System.currentTimeMillis() - (offset + 28) * 86_400_000L; val until = System.currentTimeMillis() - offset * 86_400_000L
        // zwei Aufzeichnungen am selben Tag sind ein Krafttraining
        val strength = data.workouts.filter { it.start in since..until && (it.sport.contains("Kraft") || it.sport.contains("HIIT") || it.sport.contains("Functional")) }.map { java.time.Instant.ofEpochMilli(it.start).atZone(java.time.ZoneId.systemDefault()).toLocalDate() }.distinct().size / 4.0
        parts += AgePart("Krafttraining", "${strength.de(1)} pro Woche", when { strength >= 2 -> -0.8; strength >= 1 -> -0.3; else -> 0.5 })
        val w = (offset..offset + 29).firstNotNullOfOrNull { e.weight(d(data, it)) }
        if (w != null && data.settings.heightCm > 0) { val bmi = w / (data.settings.heightCm / 100.0).let { it * it }; parts += AgePart("BMI", bmi.de(1), when { bmi < 18.5 -> 0.8; bmi < 25 -> -0.3; bmi < 30 -> 0.8; else -> 2.0 }) }
        val bp = (offset..offset + 89).firstNotNullOfOrNull { n -> d(data, n).bpSys } ?: data.labs.filter { it.key == "Blutdruck" }.maxByOrNull { it.date }?.value
        bp?.let { parts += AgePart("Blutdruck", "${it.roundToInt()} systolisch", when { it >= 140 -> 2.0; it >= 130 -> 1.0; it < 120 -> -0.3; else -> 0.2 }) }
        if (parts.size < 3) return null
        val age = (real + parts.sumOf { it.years }).coerceIn(real - 12.0, real + 12.0)
        val pace = if (offset == 0L) bioAge(data, 30)?.let { prev -> (1 + (age - prev.age) * 2).coerceIn(0.0, 3.0) } else null
        return BioAge(age, real, parts.sortedByDescending { abs(it.years) }, pace)
    }

    // ---------------- Schlafenszeit (wie Oura)
    data class Bedtime(val from: Double, val to: Double, val need: Double, val debt: Double, val wake: Double)
    fun bedtime(data: AppData): Bedtime? {
        SleepLearn.tonight(data)?.let { return Bedtime(it.from, it.to, it.need, it.debt, it.wake) }
        val e = Eff(data.settings, data)
        val wakes = (0L..13L).mapNotNull { d(data, it).wakeH }.sorted()
        if (wakes.size < 3) return null
        val wake = wakes[wakes.size / 2]
        val goal = Daily.base(data, "Schlaf")
        val debt = (0L..6L).map { d(data, it) }.filterNot { Situ.nightPending(data, it.date) }.mapNotNull { x -> e.sleep(x)?.let { it + Daily.napTotal(data, x.date) } }.sumOf { (goal - it).coerceAtLeast(0.0) } / 7
        val need = goal + debt.coerceAtMost(60.0)
        val lat = (0L..13L).mapNotNull { e.latency(d(data, it)) }.avg() ?: 15.0
        val awake = (0L..13L).mapNotNull { e.awake(d(data, it)) }.avg()?.coerceAtMost(60.0) ?: 30.0
        val usual = (0L..13L).mapNotNull { Situ.bed(d(data, it)) }.sorted().let { if (it.isEmpty()) 23.0 else it[it.size / 2] }
        val lo = maxOf(21.0, usual - 1.5)
        val bed = (wake + 24 - (need + lat.coerceAtMost(40.0) + awake * 0.6) / 60).coerceIn(minOf(lo, 27.0), minOf(28.0, maxOf(lo, usual + 1.0)))
        return Bedtime(bed - 0.25, bed + 0.25, need, debt, wake)
    }
    fun clock(h: Double): String { val x = ((h % 24) + 24) % 24; return "%02d:%02d".format(x.toInt(), ((x % 1) * 60).roundToInt().coerceAtMost(59)) }

    // ---------------- Tagebuch (wie Oura-Gewohnheiten / Whoop Journal)
    val HABITS = listOf("Alkohol", "Koffein nach 14 Uhr", "Spät gegessen", "Bildschirm im Bett", "Training am Abend", "Auftritt / lange Nacht", "Stress bei der Arbeit", "Meditation", "Sauna", "Draußen gewesen", "Nickerchen", "Reise", "Krank")
    data class Effect(val habit: String, val n: Int, val sleep: Double?, val form: Double?, val hrv: Double?)
    fun effects(data: AppData): List<Effect> {
        val e = Eff(data.settings, data)
        val answered = data.journal.keys
        return HABITS.mapNotNull { h ->
            val yes = answered.filter { data.journal[it]!!.contains(h) }
            val no = answered.filter { !data.journal[it]!!.contains(h) }
            if (yes.size < 4 || no.size < 4) return@mapNotNull null
            fun next(k: String) = data.day(LocalDate.parse(k).plusDays(1).toString())
            fun diff(f: (Day) -> Double?): Double? { val a = yes.mapNotNull { f(next(it)) }; val b = no.mapNotNull { f(next(it)) }; if (a.size < 4 || b.size < 4) return null
                // Nur nennen, was deutlich größer ist als das normale Auf und Ab – aus wenigen Tagen entsteht sonst ein Zusammenhang, den es nicht gibt
                fun v(x: List<Double>) = x.average().let { m -> x.sumOf { (it - m) * (it - m) } / (x.size - 1) } / x.size
                val df = a.average() - b.average(); return df.takeIf { abs(it) >= 1.7 * sqrt(v(a) + v(b)) } }
            Effect(h, yes.size, diff { it.sleepScore?.toDouble() }, diff { it.form?.toDouble() }, diff { e.hrv(it) }).takeIf { it.sleep != null || it.form != null || it.hrv != null }
        }.sortedByDescending { abs(it.form ?: it.sleep ?: 0.0) }
    }

    // ---------------- Laborwerte und Blutdruck
    data class LabDef(val key: String, val unit: String, val low: Double?, val high: Double?, val hint: String, val two: Boolean = false)
    val LABS = listOf(
        LabDef("Blutdruck", "mmHg", 90.0, 129.0, "Optimal unter 120/80", true),
        LabDef("LDL-Cholesterin", "mg/dl", null, 115.0, "Je niedriger, desto besser fürs Herz"),
        LabDef("HDL-Cholesterin", "mg/dl", 40.0, null, "Höher ist besser"),
        LabDef("Gesamtcholesterin", "mg/dl", null, 200.0, "Unter 200 erwünscht"),
        LabDef("Triglyceride", "mg/dl", null, 150.0, "Nüchtern unter 150"),
        LabDef("HbA1c", "%", null, 5.6, "Langzeitzucker, unter 5,7 normal"),
        LabDef("Nüchternzucker", "mg/dl", 70.0, 99.0, "70 bis 99 normal"),
        LabDef("Vitamin D", "ng/ml", 30.0, 100.0, "30 bis 100 ausreichend"),
        LabDef("Ferritin", "ng/ml", 30.0, 300.0, "Eisenspeicher"),
        LabDef("CRP", "mg/l", null, 5.0, "Entzündungswert"),
        LabDef("TSH", "mU/l", 0.4, 4.0, "Schilddrüse"),
        LabDef("Testosteron", "ng/ml", 3.0, 10.0, "Bei Männern"),
    )
    fun labStatus(def: LabDef, v: Double, v2: Double? = null): Int = when {
        def.key == "Blutdruck" -> when { v >= 140 || (v2 ?: 0.0) >= 90 -> 2; v >= 130 || (v2 ?: 0.0) >= 80 -> 1; else -> 0 }
        def.high != null && v > def.high * 1.15 -> 2
        def.low != null && v < def.low * 0.85 -> 2
        (def.high != null && v > def.high) || (def.low != null && v < def.low) -> 1
        else -> 0
    }

    // ---------------- Energie-Konto (wie Bevel Energy Bank): lädt über Nacht, leert sich über den Tag
    data class Bank(val curve: List<Double?>, val start: Double, val now: Double, val load: Double, val stress: Double, val base: Double, val rec: Double, val nap: Double)
    fun energyBank(d: Day, start: Double, isToday: Boolean, napMin: Double = d.napMin ?: 0.0, napEnd: Int? = d.napText?.substringAfterLast('–')?.substringBefore(':')?.toIntOrNull()): Bank? {
        if (d.hourLoad.size != 24) return null
        val wake = (d.wakeH ?: 7.0).toInt().coerceIn(0, 23)      // echte Aufwachzeit, auch nach einer langen Nacht
        val t = java.time.LocalTime.now()
        val live = isToday && !d.carry                          // läuft der Vortag weiter, ist er bis 24 Uhr vollständig
        val end = if (live) t.hour else 23
        val napHour = napEnd
        val napGain = (napMin * 0.2).coerceAtMost(30.0)
        var e = start; var load = 0.0; var stress = 0.0; var base = 0.0; var rec = 0.0; var nap = 0.0
        val curve = MutableList<Double?>(24) { null }
        for (h in wake..end) {
            val frac = if (live && h == end) t.minute / 60.0 else 1.0
            val b = 1.3 * frac; val l = d.hourLoad[h] * 0.22; val s = d.hourStress.getOrElse(h) { 0.0 } * 0.08; val r = d.hourRec.getOrElse(h) { 0.0 } * 0.03
            base += b; load += l; stress += s; rec += r
            e = e - b - l - s + r
            // Schlaf, der nach 18 Uhr endete, gehört zum Vorabend und steckt schon im Startwert
            if (napHour == h && h < 18) { e += napGain; nap = napGain }
            e = e.coerceIn(0.0, 100.0)
            curve[h] = e
        }
        return Bank(curve, start, e, load, stress, base, rec, nap)
    }
}

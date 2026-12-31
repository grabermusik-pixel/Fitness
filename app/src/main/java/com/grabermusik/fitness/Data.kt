package com.grabermusik.fitness

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.text.NumberFormat
import java.time.LocalDate
import java.util.Locale

@Serializable
data class Day(
    val date: String,
    val steps: Long? = null,
    val distanceM: Double? = null,
    val activeKcal: Double? = null,
    val totalKcal: Double? = null,
    val floors: Double? = null,
    val activeMin: Double? = null,
    val sleepMin: Double? = null,
    val deepMin: Double? = null,
    val remMin: Double? = null,
    val awakeMin: Double? = null,
    val inBedMin: Double? = null,
    val wakeUps: Int? = null,
    val sleepMid: Double? = null,
    val napMin: Double? = null,       // Schlaf in Nickerchen tagsüber
    val napText: String? = null,      // z. B. „15:44–17:52“
    val latencyMin: Double? = null,
    val restingHr: Double? = null,
    val hrv: Double? = null,
    val resp: Double? = null,
    val weight: Double? = null,
    val bodyFat: Double? = null,
    // direkt von Oura
    val oHrv: Double? = null,
    val oRhr: Double? = null,
    val oResp: Double? = null,
    val oSleepMin: Double? = null,
    val oDeepMin: Double? = null,
    val oRemMin: Double? = null,
    val oAwakeMin: Double? = null,
    val oLatencyMin: Double? = null,
    val oInBedMin: Double? = null,
    val tempDev: Double? = null,
    val tempDevOura: Double? = null,    // Temperaturabweichung aus Ouras Export
    val tempDevice: Double? = null,     // Mittel der Geräte (ohne eigene Eingabe)
    val tempManual: Double? = null,     // von Hand eingetragen, z. B. Ouras Wert
    // Direkt von der Oura-Schnittstelle
    val oStressMin: Double? = null,     // Ouras „Stress“ tagsüber (Minuten)
    val oRecMin: Double? = null,        // Ouras „Erholt“ tagsüber (Minuten)
    val oResilience: Int? = null,       // 0 begrenzt … 4 außergewöhnlich
    val oVascAge: Double? = null,       // Ouras kardiovaskuläres Alter
    val oVo2: Double? = null,
    val oSpo2: Double? = null,
    val bdi: Double? = null,            // Atemaussetzer-Index (Breathing Disturbance Index)
    val oActivity: Int? = null,         // Ouras Aktivitätswert
    val oActiveKcal: Double? = null,    // Ouras aktive Kalorien des Tages
    val carry: Boolean = false,         // nur in der Anzeige: der Vortag läuft nach Mitternacht weiter (wird nie gespeichert)
    val stressThr: Double? = null,      // ab diesem Puls (im Sitzen) zählt es als Stress
    val hrUsual: Double? = null,        // dein üblicher Puls im Sitzen tagsüber (Median der letzten 14 Tage)
    val stressGigMin: Double? = null,   // Stressminuten während eines Auftritts – zählen nicht als Stress
    val trimpExtra: Double? = null,     // Zusatzbelastung für Krafttraining nach deiner Einschätzung
    val oAwakeNightH: Int? = null,      // Stunden zwischen 1 und 6 Uhr, in denen der Ring dich wach gemessen hat
    val oContrib: Map<String, Int> = emptyMap(),   // Ouras Einzelfaktoren (r_… Tagesform, s_… Schlaf) – nur zur Erklärung
    val oBedFrom: Double? = null,       // Ouras ideale Schlafenszeit (Stunde, z. B. 22.0)
    val oBedTo: Double? = null,
    val tempSrc: String? = null,        // welche Geräte die Temperatur gemessen haben
    val ouraReadiness: Int? = null,
    val ouraSleep: Int? = null,
    // aus dem Tagespuls (Health Connect)
    val trimp: Double? = null,          // Trainingsbelastung nach Banister
    val zoneMin: List<Double> = emptyList(), // Minuten in Zone 1–5 (ganzer Tag)
    val stressMin: Double? = null,      // Minuten mit erhöhtem Puls in Ruhe (tagsüber)
    val recoveryMin: Double? = null,    // Minuten mit entspanntem Puls (tagsüber)
    val wakeH: Double? = null,          // Aufwachzeit in Stunden (z. B. 6,75)
    val bedH: Double? = null,           // Einschlafzeit in Stunden (z. B. 23,5)
    val vo2: Double? = null,
    val bpSys: Double? = null,
    val bpDia: Double? = null,
    val comp: Map<String, Double> = emptyMap(),   // Körperwerte aus Health Connect (Fitdays)
    val hourSteps: List<Int> = emptyList(),
    val ringHours: List<Int> = emptyList(),   // Stunden, deren Schritte nur der Ring gezählt hat
    val spo2: Double? = null,
    val stressFine: List<Int> = emptyList(),  // je 5 Minuten (288): −1 keine Daten, sonst 0–400 stufenlos (0–100 Ruhe … 300–400 Stress)
    val stressCurve: List<Int> = emptyList(), // je Viertelstunde: -1 keine Daten, 0 Ruhe, 1 entspannt, 2 angespannt, 3 Stress
    val stressAfterMin: Double? = null,
    val stressAfterQ: List<Int> = emptyList(),
    val azm: Double? = null,               // Aktivzonenminuten (ab 40 % Herzfrequenzreserve, ab 60 % doppelt)  // Viertelstunden mit erhöhtem Puls nach Aktivität (in der Kurve eigens markiert)        // erhöhter Puls kurz nach Bewegung oder Training            // Sauerstoffsättigung der Nacht (Ring), %
    val hrMin: Double? = null, val hrMax: Double? = null,   // Puls tagsüber (Uhr)
    val hourHr: List<Double> = emptyList(),                 // Puls je Stunde (Uhr)
    val hyp: String? = null,             // Schlafphasen der Nacht in 5-Minuten-Schritten ab Bettzeit: W wach, R REM, L leicht, D tief
    val nightHr: List<Int> = emptyList(), // Puls der Nacht vom Ring, 5-Minuten-Mittel ab Bettzeit
    val napGuess: String? = null,        // aus dem Puls erkannter Tagschlaf, z. B. "15:45–18:40"
    val napGuessMin: Double? = null,
    val oNapText: String? = null,        // vom Ring erkannte Schlafpause (über Oura direkt), z. B. "15:24–16:26"
    val oNapMin: Double? = null,
    val sleepSrc: String? = null,           // Geräte, aus denen der Schlaf stammt (bei mehreren gemittelt)
    val hourLoad: List<Double> = emptyList(),    // Belastung (TRIMP) je Stunde
    val hourStress: List<Double> = emptyList(),  // Stressminuten je Stunde
    val hourRec: List<Double> = emptyList(),     // Erholungsminuten je Stunde
    val hrLast: Double? = null,     // letzter Puls (Mittel der letzten 5 Minuten mit Messung)
    val hrLastAt: Long? = null,     // Zeitpunkt dazu (ms)
    val hrDay: Double? = null,      // Ø Puls wach in Ruhe (7–21 Uhr, ohne Bewegung)
    val hrNight: Double? = null,    // Ø Puls im Schlaf      // Schritte je Stunde 0–23 (Tagesrhythmus)
    // berechnet
    val form: Int? = null,
    val sleepScore: Int? = null,
    val energy: Int? = null,
) {
    /** Stress ohne die Zeit eines Auftritts */
    val stressNet: Double? get() = stressMin?.let { (it - (stressGigMin ?: 0.0)).coerceAtLeast(0.0) }
    /** Belastung aus dem Puls plus Zuschlag für Krafttraining */
    val trimpAll: Double? get() = if (trimp == null && trimpExtra == null) null else (trimp ?: 0.0) + (trimpExtra ?: 0.0)
}

@Serializable
data class Workout(
    val id: String,
    val sport: String,
    val start: Long,
    val durationMin: Double,
    val distanceKm: Double? = null,
    val kcal: Double? = null,
    val avgHr: Double? = null,
    val maxHr: Double? = null,
    val source: String = "Eigene Eingabe",
    val rpe: Int? = null,
    val note: String? = null,
    val zoneMin: List<Double> = emptyList(),
    val sets: Int? = null,
    val hr: List<Int> = emptyList(), val hrStep: Int = 0,      // Pulskurve, ein Wert je hrStep Sekunden (0 = Lücke); hrStep −1: keine Messung vorhanden
    val zones: List<Double> = emptyList(), val zoneLim: List<Int> = emptyList(),   // Minuten in Leicht/Mittel/Intensiv/Höchstleistung und die Pulsgrenzen
    val azm: Double? = null, val load: Double? = null,         // Zonenminuten und Cardio-Belastung dieses Trainings
)

@Serializable
data class Measure(
    val date: String,
    val time: String = "",
    val weight: Double? = null,
    val bodyFat: Double? = null,
    val restingHr: Double? = null,
    val note: String = "",
    val source: String = "Eigene Eingabe",
    val comp: Map<String, Double> = emptyMap(),   // Körperzusammensetzung der Waage (Schlüssel siehe Body.METRICS)
)

@Serializable
data class DayTag(val date: String, val tags: List<String>, val note: String = "")

@Serializable
data class Goal(
    val type: String = "Gewicht",
    val title: String = "",
    val target: Double = 0.0,
    val unit: String = "kg",
    val startValue: Double? = null,
    val startDate: String = "",
    val endDate: String = "",
    val daysPerWeek: Int = 4,
    val sport: String? = null,
)

@Serializable
data class Settings(
    val mode: Int = 0,               // 0 automatisch, 1 hell, 2 dunkel
    val accent: Long = 0xFF7FC8A9,
    val autoAccent: Boolean = false,  // Akzentfarbe folgt der Tagesform
    val goals: Map<String, Double> = DEFAULT_GOALS,
    val adaptGoals: Boolean = true,
    val restDay: Int = 7,
    val notif: Map<String, Boolean> = emptyMap(),
    val sources: Map<String, String> = emptyMap(),
    val ouraImported: Long = 0,
    val ouraClientId: String = "",
    val ouraSecret: String = "",
    val ouraAccess: String = "",
    val ouraRefresh: String = "",
    val ouraExpires: Long = 0,
    val ouraFull: Boolean = false,
    val models: Map<String, ScoreModel> = emptyMap(),   // gelernte Gewichtung je Wert ("form", "sleep")
    val ouraSyncedAt: Long = 0,         // letzter erfolgreicher Abruf
    val ouraError: String = "",         // letzter Fehler beim Abruf      // einmal 120 Tage von Oura geholt und alles neu bewertet
    val onboarded: Boolean = false,
    val heightCm: Int = 0,
    val birthYear: Int = 0,
    val sex: String = "",
    val autoPause: Boolean = true,
    val focus: List<String> = emptyList(),
    val favorites: List<String> = listOf("Laufen", "Radfahren", "Krafttraining", "Schwimmen", "Gehen", "Intervalle"),
    val customSports: List<String> = emptyList(),
    val runGoal: String = "",
    val runDays: Int = 3,
    val runStart: String = "",
    val voice: Boolean = true,
    val lastZone: String = "",
    val bikeAs: String = "Radfahren",   // als was Radfahrten der Uhr gezählt werden
    val coachFocus: String = "",         // worauf der Coach achten soll
    val calib: Map<String, List<Double>> = emptyMap(),  // Abgleich mit Oura: Schlüssel → [a, b, Tage, Abweichung vorher, nachher]
    val backupUri: String = "",          // Ordner für die tägliche Sicherung
    val lastBackup: String = "",
    val hiddenCards: List<String> = emptyList(),
    val hiddenVitals: List<String> = emptyList(),
    val cardOrder: List<String> = emptyList(),   // Reihenfolge der Karten auf der Startseite
    val sectionOrder: List<String> = emptyList(),
)

@Serializable
data class AppData(
    val days: Map<String, Day> = emptyMap(),
    val workouts: List<Workout> = emptyList(),
    val measures: List<Measure> = emptyList(),
    val tags: List<DayTag> = emptyList(),
    val dismissed: List<String> = emptyList(),
    val goal: Goal? = null,
    val planDone: Map<String, Boolean> = emptyMap(),
    val settings: Settings = Settings(),
    val origins: Map<String, List<String>> = emptyMap(),
    val lastSync: Long = 0,
    val lastError: String? = null,
    val notified: List<String> = emptyList(),
    val journal: Map<String, List<String>> = emptyMap(),  // Tagebuch: Datum → Gewohnheiten des Tages
    val labs: List<Lab> = emptyList(),
    val recFeedback: Map<String, Int> = emptyMap(),   // gelernt: welche Empfehlungen dir helfen
    val nudges: List<NudgeLog> = emptyList(),
    val nudgePause: Map<String, Long> = emptyMap(),       // Hinweisart → stumm bis (Zeit in ms), nach „Seltener“
    val hints: List<HomeHint> = emptyList(),
    val brainLog: Map<String, Int> = emptyMap(),
    val machines: List<Machine> = emptyList(),            // deine Geräte im Studio (mit Foto)
    val gymLog: List<GymEntry> = emptyList(),             // Sätze je Gerät/Übung
    val gymPlan: GymPlan? = null,                         // laufendes Studio-Training
    val asked: Map<String, String> = emptyMap(),          // beantwortete Rückfragen: Kennung → Antwort
    val zone: String = "",                                // zuletzt bekannte Zeitzone
    val weightIgnore: List<String> = emptyList(),         // Tage, an denen jemand anderes auf der Waage stand
    val noSleep: List<String> = emptyList(),              // Tage, an denen du die Nacht durchgemacht hast (kein Schlaf – nicht „keine Daten“)
    val brainSeen: String = "",                           // "Datum|Titel" des zuletzt gelesenen oder weggeklickten „Heute erklärt“          // Datum → vorhergesagte Tagesform (zur Selbstkontrolle der Analyse)
    val detected: List<Detected> = emptyList(),           // von Oura erkannte Aktivitäten, noch nicht bestätigt
    val detectedDone: List<String> = emptyList(),         // bestätigte oder verworfene Erkennungen              // Hinweise, die auch auf der Startseite stehen, bis sie angenommen oder weggeklickt werden          // gesendete Hinweise und ob sie gewirkt haben
    val aiNotes: List<String> = emptyList(),              // was sich der Helfer auf deinen Wunsch gemerkt hat
    val aiChat: List<ChatMsg> = emptyList(),              // letzte Fragen und Antworten (nur auf dem Handy)
    val goalLog: List<String> = emptyList(),           // Anpassungen der Tagesziele
    val symptoms: Map<String, List<String>> = emptyMap(), // Datum → Beschwerden
    val moods: List<MoodEntry> = emptyList(),             // Stimmungen mit Gefühlen und Auslösern
    val findings: List<Finding> = emptyList(),            // Befunde mit Bildern, Berichten und ärztlichen Vorgaben
    val trip: Trip? = null,                            // Zeitzonenwechsel für den Jetlag-Plan
    val badges: Map<String, String> = emptyMap(),      // Abzeichen → Datum erreicht
    val napOk: Map<String, Boolean> = emptyMap(),
    val watchBattery: Int? = null, val watchCharging: Boolean = false, val watchBatteryAt: Long = 0,   // Akku der Uhr, von der Uhr gemeldet
    val manualNaps: Map<String, List<String>> = emptyMap(),   // Schlaftag → von dir eingetragene Tagschläfe "HH:mm–HH:mm"      // Datum → erkannten Tagschlaf bestätigt oder abgelehnt
    val sportOverride: Map<String, String> = emptyMap(), // Training → von dir geänderte Sportart
)

@Serializable
data class Trip(val date: String, val from: String, val to: String, val deltaH: Double, val planned: Boolean = false)

@Serializable
data class NudgeLog(val time: Long, val type: String, val steps: Long, val hit: Boolean? = null)

@Serializable
data class Lab(val date: String, val key: String, val value: Double, val value2: Double? = null)

val DEFAULT_GOALS = linkedMapOf(
    "Schritte" to 10000.0,
    "Aktive Kalorien" to 650.0,
    "Aktive Minuten" to 30.0,
    "Etagen" to 10.0,
    "Distanz" to 7.0,
    "Schlaf" to 480.0,
)

const val OURA_API = "oura-api"
const val MANUAL = "manual"

val J = Json { ignoreUnknownKeys = true; encodeDefaults = true }

/**
 * Speicher: Kerndaten in einer Datei, Tageswerte in einer Datei je Monat.
 * Geschrieben wird nur, was sich geändert hat – auf dem Hauptthread im Hintergrund, sonst sofort.
 */
class Store private constructor(private val ctx: Context) {
    private val dir = File(ctx.filesDir, "db").apply { mkdirs() }
    private val legacy = File(ctx.filesDir, "daten.json")
    private val daySer = kotlinx.serialization.builtins.MapSerializer(kotlinx.serialization.serializer<String>(), Day.serializer())
    private var writtenCore: AppData? = null
    private var writtenMonths: Map<String, Map<String, Day>> = emptyMap()
    private val io = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val _data = MutableStateFlow(load())
    val data: StateFlow<AppData> = _data
    val value get() = _data.value

    private fun months(d: AppData) = d.days.entries.groupBy({ it.key.take(7) }, { it.key to it.value }).mapValues { it.value.toMap() }

    private fun load(): AppData {
        val core = File(dir, "kern.json")
        try {
            if (core.exists()) {
                val base = J.decodeFromString(AppData.serializer(), core.readText())
                val days = mutableMapOf<String, Day>()
                dir.listFiles { f -> f.name.startsWith("tage-") && f.name.endsWith(".json") }?.forEach { f ->
                    try { days += J.decodeFromString(daySer, f.readText()) } catch (_: Exception) { }
                }
                val d = base.copy(days = days)
                writtenCore = d.copy(days = emptyMap()); writtenMonths = months(d)
                return d
            }
            if (legacy.exists()) return J.decodeFromString(AppData.serializer(), legacy.readText()).also { write(it) }
        } catch (_: Exception) { }
        return AppData()
    }

    private fun put(name: String, text: String) { val tmp = File(dir, "$name.tmp"); tmp.writeText(text); tmp.renameTo(File(dir, name)) }

    @Synchronized
    private fun write(n: AppData) {
        try {
            val core = n.copy(days = emptyMap())
            if (core != writtenCore) { put("kern.json", J.encodeToString(AppData.serializer(), core)); writtenCore = core }
            val ms = months(n)
            ms.forEach { (m, days) -> if (writtenMonths[m] != days) put("tage-$m.json", J.encodeToString(daySer, days)) }
            (writtenMonths.keys - ms.keys).forEach { File(dir, "tage-$it.json").delete() }
            writtenMonths = ms
        } catch (_: Exception) { }
    }

    @Synchronized
    fun update(f: (AppData) -> AppData) {
        val n = f(_data.value)
        if (n == _data.value) return
        _data.value = n
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) io.execute { write(_data.value) } else write(n)
    }

    fun exportJson(): String = J.encodeToString(AppData.serializer(), _data.value)
    /** Sicherung zurückspielen. */
    fun restore(json: String): Boolean = try { val d = J.decodeFromString(AppData.serializer(), json); update { d }; true } catch (e: Exception) { false }

    companion object {
        @Volatile private var inst: Store? = null
        fun get(ctx: Context): Store = inst ?: synchronized(this) { inst ?: Store(ctx.applicationContext).also { inst = it } }
    }
}

// ---------- Formatierung
private val DE = Locale.GERMANY
fun Double.de(dec: Int = 1): String = String.format(DE, "%,.${dec}f", this)
fun Long.de(): String = NumberFormat.getIntegerInstance(DE).format(this)
fun Int.de(): String = NumberFormat.getIntegerInstance(DE).format(this)
fun hm(min: Double?): String = if (min == null) "–" else "${(min / 60).toInt()}:${"%02d".format((min % 60).toInt())}"
/** Fehlermeldung zum Lesen: technische Texte von Health Connect heißen einfach „nicht abrufbar“ */
fun readableError(e: String): String { val what = e.substringBefore(':'); val rest = e.substringAfter(':', "")
    return if (what.length in 2..25 && (rest.contains("androidx") || rest.contains("Exception") || rest.contains("null") || Regex("(?i)(unsupported|request|record|permission|failed|error|rate|quota|remote|binder)").containsMatchIn(rest)) && !what.startsWith("Oura")) "$what gerade nicht abrufbar" else e }
/** Dauer zum Lesen: unter einer Stunde in Minuten („33 min“), sonst in Stunden */
fun dur(min: Double): String = if (min < 59.5) "${Math.round(min)} min" else Math.round(min).let { "${it / 60}:${"%02d".format(it % 60)} Std." }
fun today(): String = LocalDate.now().toString()
fun dateMinus(d: String, n: Long): String = LocalDate.parse(d).minusDays(n).toString()
fun parseDe(s: String): Double? {
    val t = s.trim()
    return if (t.contains(',')) t.replace(".", "").replace(',', '.').toDoubleOrNull() else t.toDoubleOrNull()
}

fun AppData.day(d: String): Day = days[d] ?: Day(d)

/** Akzentfarbe: fest gewählt oder automatisch nach Tagesform (rot → orange → gelbgrün → grün). */
/** Akzentfarbe im einheitlichen Design: gedeckte Statusfarben wie auf den Oura-artigen Seiten statt grellem Limettengrün. */
const val SAGE = 0xFF7FC8A9
fun accentFor(d: AppData): Long {
    val chosen = d.settings.accent.let { if (it == 0xFFC6F24E) SAGE else it }   // altes Limettengrün → Salbei
    if (!d.settings.autoAccent) return chosen
    val f = d.days[today()]?.form ?: d.days[dateMinus(today(), 1)]?.form ?: return chosen
    return when { f >= 70 -> SAGE; f >= 60 -> 0xFFD9C98A; else -> 0xFFE59A85 }
}

/** Von Hand eingetragener Tagschlaf. Wie bei Oura gehört er zum Folgetag, wenn er nach 18 Uhr endet. */
object NapEntry {
    fun minutes(e: String): Double = try {
        val (a, b) = e.split("–").map { it.trim().split(":").let { p -> val h = p[0].toInt(); val m = p[1].toInt(); require(h in 0..23 && m in 0..59); h * 60 + m } }
        ((b - a + 1440) % 1440).toDouble().coerceAtMost(720.0)
    } catch (_: Exception) { 0.0 }
    fun targetDay(day: java.time.LocalDate, endMin: Int): String = (if (endMin >= 18 * 60) day.plusDays(1) else day).toString()
}

/** Ein Hinweis des Coachs für die Startseite (gleicher Inhalt wie die Meldung). */
@Serializable
data class HomeHint(val id: Int, val type: String? = null, val title: String, val text: String, val route: String, val at: Long)

/** Automatisch erkannte Aktivität (z. B. „Gehen, 12 Min.“), die bestätigt oder bearbeitet werden kann. */
@Serializable
data class Detected(val id: String, val sport: String, val start: Long, val durationMin: Double, val kcal: Double? = null, val source: String = "Oura")

/** Gelernte Rechnung: Wert = b + Σ beta·Faktor. Aus eigenen Faktoren so gewichtet, dass im Mittel Ouras Wert herauskommt. */
@Serializable
data class ScoreModel(val beta: Map<String, Double>, val b: Double, val n: Int, val maeOld: Double, val maeNew: Double, val at: String)

package com.grabermusik.fitness

import kotlin.math.roundToLong
import kotlin.math.roundToInt
import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.*
import androidx.health.connect.client.records.metadata.DataOrigin
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.AggregateGroupByDurationRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId
import kotlin.reflect.KClass

/** Liest alles aus Health Connect: Pixel Watch (über Fitbit), Oura, Fitdays und andere Apps. */
class HealthRepo(private val ctx: Context) {
    val available: Boolean get() = HealthConnectClient.getSdkStatus(ctx) == HealthConnectClient.SDK_AVAILABLE
    private val client by lazy { HealthConnectClient.getOrCreate(ctx) }

    companion object {
        val TYPES: List<KClass<out Record>> = listOf(
            OxygenSaturationRecord::class, StepsRecord::class, DistanceRecord::class, ActiveCaloriesBurnedRecord::class, TotalCaloriesBurnedRecord::class,
            FloorsClimbedRecord::class, ExerciseSessionRecord::class, HeartRateRecord::class, RestingHeartRateRecord::class,
            HeartRateVariabilityRmssdRecord::class, SleepSessionRecord::class, WeightRecord::class, BodyFatRecord::class,
            RespiratoryRateRecord::class, SkinTemperatureRecord::class, Vo2MaxRecord::class, BloodPressureRecord::class,
            LeanBodyMassRecord::class, BoneMassRecord::class, BodyWaterMassRecord::class, BasalMetabolicRateRecord::class,
        )
        val PERMISSIONS: Set<String> = TYPES.map { HealthPermission.getReadPermission(it) }.toSet() +
            "android.permission.health.READ_HEALTH_DATA_HISTORY" + "android.permission.health.READ_HEALTH_DATA_IN_BACKGROUND"

        fun sportOf(t: Int): String = hcSport(t)
        /** Version der Tagespuls-Regeln: steigt sie, wird der Verlauf einmal neu gerechnet */
        const val TP_VERSION = 12  // 12: Stresskurve stufenlos in 5 Minuten · 11: Stress in allen wachen Stunden · 10: Stress an deinem üblichen Puls im Sitzen gemessen · 9: Tagespuls von der Uhr, Ring füllt Lücken · 3: Ruhepuls nur vom Ring · 4: Ruhe bis 8 über dem Ruhepuls · 5: leichte Bewegung ist kein Stress · 6: HRV/SpO2/Atmung nur aus dem Schlaf
        fun needsBackfill(ctx: Context) = ctx.getSharedPreferences("hc", Context.MODE_PRIVATE).getInt("tp", 0) < TP_VERSION
        fun backfillDone(ctx: Context) = ctx.getSharedPreferences("hc", Context.MODE_PRIVATE).edit().putInt("tp", TP_VERSION).apply()
    }

    suspend fun granted(): Set<String> = if (!available) emptySet() else try {
        client.permissionController.getGrantedPermissions()
    } catch (e: Exception) { emptySet() }

    /** Zuletzt gesehene Quellen je Messwert – damit „automatisch“ für Tageswerte die Uhr nimmt */
    private var known: Map<String, List<String>> = emptyMap()
    /** Schlafzeiten der bekannten Tage – der Ring zählt Schritte, solange du nicht schläfst (keine feste Uhrzeit mehr). */
    private var sleepDays: Map<String, Day> = emptyMap()
    private fun asleepAt(z: java.time.ZonedDateTime) = Situ.asleep(sleepDays, z.toLocalDate().toString(), z.hour + 0.5)
    /** Stunden, die du als Fahrt gemeldet hast („Datum|Stunde“): dort zählen die Ring-Schritte nicht. */
    private var rideHours: Set<String> = emptySet()
    private fun ringOff(z: java.time.ZonedDateTime) = asleepAt(z) || "${z.toLocalDate()}|${z.hour}" in rideHours
    /** Welche Stunden der Ring aufgefüllt hat – Grundlage für die Rückfrage „zu Fuß oder Fahrt?“ */
    private val ringHoursTmp = mutableMapOf<String, MutableSet<Int>>()
    private fun origin(s: Settings, metric: String): Set<DataOrigin> {
        val p = s.sources[metric]
        if (p != null && p != "auto" && p != OURA_API && p != MANUAL) return setOf(DataOrigin(p))
        // Was du tagsüber tust, misst die Uhr: Schritte, Strecke, Kalorien, Etagen
        if (metric in setOf("Schritte", "Distanz", "Kalorien", "Etagen")) watchOf(known[metric].orEmpty())?.let { return setOf(DataOrigin(it)) }
        return emptySet()
    }
    // Die Uhr ist die Fitbit-/Google-Health-App. Der eingebaute Schrittzähler des Handys (Health Connect selbst) zählt nicht –
    // er misst nur, wenn das Handy bewegt wird, und erzeugt sonst Schritte wie nachts um 4 Uhr oder viel zu wenige.
    private fun watchOf(pk: List<String>): String? = pk.filterNot { it.contains("ouraring", true) || it == ctx.packageName || it == "android" ||
            it.contains("healthconnect", true) || it.contains("healthdata", true) }
        .sortedByDescending { when { it.contains("fitbit", true) -> 2; it.contains("google", true) -> 1; else -> 0 } }.firstOrNull()

    /** Rohdaten zur Kontrolle: alle Schlaf-Einträge der letzten 3 Tage aus Health Connect, aus jeder Quelle, ungefiltert. */
    suspend fun rawSleep(): List<String> = rawSleepSessions() + rawStored() + rawDayPulse()

    /** Was die App für heute gespeichert hat – zeigt, ob ein Eintrag aus Health Connect übernommen wurde */
    private fun rawStored(): List<String> {
        val st = Store.get(ctx).value; val x = st.day(LocalDate.now().toString())
        val ago = if (st.lastSync == 0L) "nie" else "vor ${(System.currentTimeMillis() - st.lastSync) / 60000} Min."
        return listOf("— In der App gespeichert (letzter Abgleich $ago) —",
            "Nacht ${x.sleepMin?.roundToInt() ?: "–"} min · von ${x.sleepSrc ?: "–"} · Tagschlaf ${x.napMin?.roundToInt() ?: 0} min ${x.napText ?: ""}" +
                (st.lastError?.let { " · Fehler: $it" } ?: ""))
    }

    private suspend fun rawSleepSessions(): List<String> = try {
        val zone = ZoneId.systemDefault()
        val recs = read(SleepSessionRecord::class, Instant.now().minus(Duration.ofDays(3)), Instant.now(), emptySet())
        val f = java.time.format.DateTimeFormatter.ofPattern("dd.MM. HH:mm")
        if (recs.isEmpty()) listOf("Keine Schlaf-Einträge in Health Connect gefunden.")
        else recs.sortedBy { it.startTime }.map { r ->
            val asleep = r.stages.filter { it.stage in setOf(SleepSessionRecord.STAGE_TYPE_DEEP, SleepSessionRecord.STAGE_TYPE_REM, SleepSessionRecord.STAGE_TYPE_LIGHT, SleepSessionRecord.STAGE_TYPE_SLEEPING) }.sumOf { Duration.between(it.startTime, it.endTime).seconds / 60.0 }
            val first = r.stages.minByOrNull { it.startTime }
            "${r.startTime.atZone(zone).format(f)} – ${r.endTime.atZone(zone).format(f)} · ${r.metadata.dataOrigin.packageName.substringAfterLast('.')} · Schlaf ${asleep.toInt()} min · ${r.stages.size} Phasen" +
                (first?.let { " · erste Phase Typ ${it.stage}, ${Duration.between(it.startTime, it.endTime).toMinutes()} min, Beginn +${Duration.between(r.startTime, it.startTime).toMinutes()} min" } ?: "")
        }
    } catch (e: Exception) { listOf("Fehler: ${e.message}") }

    /** Puls und Schritte heute je Stunde und Quelle – zeigt, warum ein Tagschlaf (nicht) erkannt wurde */
    private suspend fun rawDayPulse(): List<String> = try {
        val zone = ZoneId.systemDefault(); val day = LocalDate.now()
        val ds = day.atStartOfDay(zone).toInstant(); val de = Instant.now()
        val hr = read(HeartRateRecord::class, ds, de, emptySet())
        val st = read(StepsRecord::class, ds, de, emptySet())
        val rhr = Store.get(ctx).value.day(day.toString()).restingHr
        // Schritte heute je Quelle – zeigt, ob eine Quelle fehlt oder verspätet ist
        val stepTotals = st.groupBy { it.metadata.dataOrigin.packageName.substringAfterLast('.') }.mapValues { e -> e.value.sumOf { it.count } }
        val lastStep = st.maxOfOrNull { it.endTime }?.atZone(zone)?.toLocalTime()?.let { "%d:%02d".format(it.hour, it.minute) } ?: "–"
        listOf("— Schritte heute je Quelle (letzter Eintrag $lastStep Uhr): " + (if (stepTotals.isEmpty()) "keine" else stepTotals.entries.joinToString(" | ") { "${it.key} ${it.value}" }) + " · in der App ${Store.get(ctx).value.day(day.toString()).steps ?: 0} —") +
        listOf("— Puls heute je Stunde (Ruhepuls ${rhr?.roundToInt() ?: "?"}, Grenze mind. ${rhr?.let { (it + 12).roundToInt() } ?: "?"}) —") +
        (9..20).filter { it <= java.time.LocalTime.now().hour }.map { h ->
            val a = day.atTime(h, 0).atZone(zone).toInstant(); val b = a.plusSeconds(3600)
            val bySrc = hr.flatMap { r -> r.samples.filter { !it.time.isBefore(a) && it.time.isBefore(b) }.map { r.metadata.dataOrigin.packageName.substringAfterLast('.') to it.beatsPerMinute } }.groupBy { it.first }
            val steps = st.filter { !it.startTime.isBefore(a) && it.startTime.isBefore(b) }.sumOf { it.count }
            "%02d Uhr · %s · Schritte %d".format(h, if (bySrc.isEmpty()) "kein Puls" else bySrc.entries.joinToString(" | ") { (k, v) -> "$k ${v.size}× min ${v.minOf { it.second }} Ø ${v.map { it.second }.average().roundToInt()}" }, steps)
        }
    } catch (e: Exception) { listOf("Puls: Fehler ${e.message}") }

    private suspend fun <T : Record> read(type: KClass<T>, start: Instant, end: Instant, orig: Set<DataOrigin>): List<T> {
        val out = mutableListOf<T>()
        var token: String? = null
        do {
            val r = client.readRecords(ReadRecordsRequest(type, TimeRangeFilter.between(start, end), dataOriginFilter = orig, pageToken = token))
            out += r.records
            token = r.pageToken
        } while (token != null && out.size < 20000)
        return out
    }

    // Fehlende Freigabe ist keine Meldung wert, zählt aber wie ein fehlgeschlagener Abruf: bisherige Werte bleiben stehen
    private val DENIED = "ohne-freigabe"
    private inline fun <T> safe(errors: MutableList<String>, what: String, f: () -> T): T? = try {
        f()
    } catch (e: SecurityException) { errors += "$what:$DENIED"; null } catch (e: Exception) { errors += "$what: ${e.message}"; null }

    private suspend fun hourly(from: LocalDate, to: LocalDate, zone: ZoneId, s: Settings): Map<String, List<Int>> {
        val r = client.aggregateGroupByDuration(AggregateGroupByDurationRequest(setOf(StepsRecord.COUNT_TOTAL),
            TimeRangeFilter.between(from.atStartOfDay(zone).toInstant(), to.plusDays(1).atStartOfDay(zone).toInstant()), Duration.ofHours(1), origin(s, "Schritte")))
        val out = mutableMapOf<String, IntArray>()
        var dd0 = from; while (!dd0.isAfter(to)) { ringHoursTmp.remove(dd0.toString()); dd0 = dd0.plusDays(1) }
        r.forEach { b ->
            val z = b.startTime.atZone(zone)
            val arr = out.getOrPut(z.toLocalDate().toString()) { IntArray(24) }
            arr[z.hour] += (b.result[StepsRecord.COUNT_TOTAL] ?: 0L).toInt()
        }
        // Stunden ohne Uhr füllt der Ring (wie bei den Tagessummen) – sonst gelten abgelegte Stunden als „still gesessen“
        val ringPk = (known["Schritte"].orEmpty() + known["Kalorien"].orEmpty()).firstOrNull { it.contains("ouraring", true) }
        if (ringPk != null && (s.sources["Schritte"] ?: "auto") == "auto") try {
            client.aggregateGroupByDuration(AggregateGroupByDurationRequest(setOf(StepsRecord.COUNT_TOTAL),
                TimeRangeFilter.between(from.atStartOfDay(zone).toInstant(), to.plusDays(1).atStartOfDay(zone).toInstant()), Duration.ofHours(1), setOf(DataOrigin(ringPk)))).forEach { b ->
                val z = b.startTime.atZone(zone); val v = (b.result[StepsRecord.COUNT_TOTAL] ?: 0L).toInt()
                val arr = out.getOrPut(z.toLocalDate().toString()) { IntArray(24) }
                if (arr[z.hour] == 0 && v >= 50 && !ringOff(z)) { arr[z.hour] = v; ringHoursTmp.getOrPut(z.toLocalDate().toString()) { mutableSetOf() } += z.hour }
            }
        } catch (_: Exception) { }
        return out.mapValues { it.value.toList() }
    }

    /** Fragt Health Connect, ob seit dem letzten Mal etwas dazugekommen ist (Änderungs-Token). Im Zweifel: ja. */
    suspend fun hasChanges(ctx: Context): Boolean {
        if (!available) return false
        val prefs = ctx.getSharedPreferences("hc", Context.MODE_PRIVATE)
        return try {
            var token = prefs.getString("token", null)
            var changed = token == null
            if (token != null) {
                var more = true
                while (more) {
                    val r = client.getChanges(token!!)
                    if (r.changesTokenExpired) { changed = true; token = null; break }
                    if (r.changes.isNotEmpty()) changed = true
                    token = r.nextChangesToken; more = r.hasMore
                }
            }
            if (token == null) token = client.getChangesToken(androidx.health.connect.client.request.ChangesTokenRequest(TYPES.toSet()))
            prefs.edit().putString("token", token).apply()
            changed
        } catch (e: Exception) { true }
    }

    /** Stundenweise: die Uhr hat Vorrang; Stunden, in denen sie nichts gemessen hat (abgelegt, beim Laden), füllt der Ring.
     *  Nie doppelt gezählt. Ring nur solange du wach bist und Schritte erst ab 50 je Stunde (Umdrehen im Bett ist kein Gehen). */
    private suspend fun ringFill(from: LocalDate, to: LocalDate, zone: ZoneId, s: Settings): Map<String, Pair<Long, Double?>>? {
        if ((s.sources["Schritte"] ?: "auto") != "auto") return null
        val ringPk = (known["Schritte"].orEmpty() + known["Kalorien"].orEmpty()).firstOrNull { it.contains("ouraring", true) } ?: return null
        val watch = origin(s, "Schritte"); if (watch.isEmpty()) return null
        val ring = setOf(DataOrigin(ringPk))
        val range = TimeRangeFilter.between(from.atStartOfDay(zone).toInstant(), to.plusDays(1).atStartOfDay(zone).toInstant())
        suspend fun hours(o: Set<DataOrigin>) = client.aggregateGroupByDuration(androidx.health.connect.client.request.AggregateGroupByDurationRequest(
            setOf(StepsRecord.COUNT_TOTAL, ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL), range, Duration.ofHours(1), o))
            .associate { it.startTime.epochSecond to ((it.result[StepsRecord.COUNT_TOTAL] ?: 0L) to (it.result[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories ?: 0.0)) }
        val w = hours(watch); val r = hours(ring)
        return (w.keys + r.keys).distinct().groupBy { Instant.ofEpochSecond(it).atZone(zone).toLocalDate().toString() }.mapValues { (_, hs) ->
            var steps = 0L; var kW = 0.0; var kR = 0.0
            hs.forEach { h -> val a = w[h]; val b = r[h]; val day = !ringOff(Instant.ofEpochSecond(h).atZone(zone))
                kW += a?.second ?: 0.0; kR += b?.second ?: 0.0
                if (a != null && (a.first > 0 || a.second > 0)) steps += a.first
                else if (b != null && day && b.first >= 50) steps += b.first }
            // Aktive Kalorien: der höchste Tageswert eines Geräts zählt – die anderen werden nicht dazugerechnet
            val kcal = maxOf(kW, kR); val anyK = kcal > 0
            steps to (if (anyK) kcal else null)
        }
    }

    /** Schnell: Schritte, Kalorien, Etagen und aktive Minuten von heute und die Schritte der letzten Stunde. */
    suspend fun quick(store: Store): Long? {
        if (!available) return null
        val zone = ZoneId.systemDefault(); val s = store.value.settings
        known = store.value.origins; sleepDays = store.value.days; rideHours = Situ.rideHours(store.value)
        val start = LocalDate.now().atStartOfDay(zone).toInstant(); val now = Instant.now()
        val r = try { client.aggregate(AggregateRequest(setOf(StepsRecord.COUNT_TOTAL, ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL, FloorsClimbedRecord.FLOORS_CLIMBED_TOTAL, DistanceRecord.DISTANCE_TOTAL),
            TimeRangeFilter.between(start, now), origin(s, "Schritte"))) } catch (e: Exception) { return null }
        val last = try { client.aggregate(AggregateRequest(setOf(StepsRecord.COUNT_TOTAL), TimeRangeFilter.between(now.minus(Duration.ofMinutes(60)), now), origin(s, "Schritte")))[StepsRecord.COUNT_TOTAL] ?: 0L } catch (e: Exception) { 0L }
        val k = LocalDate.now().toString()
        val hs = try { hourly(LocalDate.now(), LocalDate.now(), zone, s)[k] } catch (e: Exception) { null }
        val fill = try { ringFill(LocalDate.now(), LocalDate.now(), zone, s)?.get(k) } catch (e: Exception) { null }
        store.update { d -> val day = d.days[k] ?: Day(k); d.copy(days = d.days + (k to day.copy(hourSteps = hs ?: day.hourSteps, ringHours = if (hs != null) ringHoursTmp[k]?.sorted().orEmpty() else day.ringHours,
            steps = fill?.first ?: r[StepsRecord.COUNT_TOTAL] ?: day.steps, activeKcal = listOfNotNull(fill?.second ?: r[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories ?: day.activeKcal, day.oActiveKcal).maxOrNull().let { WorkoutMerge.dayKcal(it, d.workouts, LocalDate.now()) },
            floors = r[FloorsClimbedRecord.FLOORS_CLIMBED_TOTAL] ?: day.floors, distanceM = r[DistanceRecord.DISTANCE_TOTAL]?.inMeters ?: day.distanceM,
            activeMin = WorkoutMerge.activeMin(WorkoutMerge.dedupe(d.workouts), LocalDate.now())))) }
        return last
    }

    /** Liest die letzten [daysBack] Tage und schreibt sie in den Speicher. Gibt Fehlermeldungen zurück. */
    suspend fun sync(store: Store, daysBack: Int = 30): List<String> {
        val errors = mutableListOf<String>()
        if (!available) return listOf("Health Connect ist nicht verfügbar")
        val s = store.value.settings
        val zone = ZoneId.systemDefault()
        val to = LocalDate.now()
        val from = to.minusDays(daysBack.toLong() - 1)
        val startI = from.atStartOfDay(zone).toInstant()
        val endI = to.plusDays(1).atStartOfDay(zone).toInstant()
        val days = mutableMapOf<String, Day>()
        val firstKey = from.toString()
        // Tage vor dem Zeitraum nie anfassen: Für die erste Nacht wird ab dem Vortag gelesen. Ein Tagschlaf oder Ruhepuls von dort
        // hätte den Vortag sonst auf „nur Tagschlaf“ zurückgesetzt und Schritte, Schlaf und Gewicht gelöscht.
        fun upd(d: String, f: (Day) -> Day) { if (d < firstKey) return; days[d] = f(days[d] ?: (store.value.days[d] ?: Day(d)).copy(
            steps = null, distanceM = null, activeKcal = null, totalKcal = null, floors = null, activeMin = null,
            restingHr = null, hrv = null, resp = null, weight = null, bodyFat = null, sleepMin = null, deepMin = null, comp = emptyMap(),
            remMin = null, awakeMin = null, inBedMin = null, wakeUps = null, sleepMid = null, latencyMin = null, hyp = null, wakeH = null, bedH = null, napMin = null, napText = null)) }
        // Nachtwerte der ersten Nacht beginnen am Abend davor
        val nightI = startI.minus(Duration.ofHours(6))
        var d = from
        while (!d.isAfter(to)) { upd(d.toString()) { it }; d = d.plusDays(1) }

        known = store.value.origins; sleepDays = store.value.days; rideHours = Situ.rideHours(store.value)
        suspend fun agg(metric: String, m: Set<androidx.health.connect.client.aggregate.AggregateMetric<*>>) =
            client.aggregateGroupByPeriod(AggregateGroupByPeriodRequest(m, TimeRangeFilter.between(from.atStartOfDay(), to.plusDays(1).atStartOfDay()), Period.ofDays(1), origin(s, metric)))

        safe(errors, "Schritte") { agg("Schritte", setOf(StepsRecord.COUNT_TOTAL)).forEach { r -> upd(r.startTime.toLocalDate().toString()) { it.copy(steps = r.result[StepsRecord.COUNT_TOTAL]) } } }
        safe(errors, "Distanz") { agg("Distanz", setOf(DistanceRecord.DISTANCE_TOTAL)).forEach { r -> upd(r.startTime.toLocalDate().toString()) { it.copy(distanceM = r.result[DistanceRecord.DISTANCE_TOTAL]?.inMeters) } } }
        safe(errors, "Kalorien") { agg("Kalorien", setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)).forEach { r -> upd(r.startTime.toLocalDate().toString()) { it.copy(activeKcal = r.result[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories) } } }
        // Stunden ohne Uhr füllt der Ring – für Schritte und aktive Kalorien gleich, beim schnellen wie beim vollen Abgleich
        safe(errors, "Auffüllen") { ringFill(from, to, zone, s)?.forEach { (k, v) -> upd(k) { it.copy(steps = v.first, activeKcal = v.second ?: it.activeKcal) } } }
        // … und Ouras eigener Tageswert (direkte Verbindung) zählt als drittes Gerät mit
        safe(errors, "Kalorien max") { var dd = from; while (!dd.isAfter(to)) { upd(dd.toString()) { x -> x.oActiveKcal?.let { o -> x.copy(activeKcal = maxOf(x.activeKcal ?: 0.0, o)) } ?: x }; dd = dd.plusDays(1) } }
        safe(errors, "Kalorien gesamt") { agg("Kalorien", setOf(TotalCaloriesBurnedRecord.ENERGY_TOTAL)).forEach { r -> upd(r.startTime.toLocalDate().toString()) { it.copy(totalKcal = r.result[TotalCaloriesBurnedRecord.ENERGY_TOTAL]?.inKilocalories) } } }
        safe(errors, "Etagen") { agg("Etagen", setOf(FloorsClimbedRecord.FLOORS_CLIMBED_TOTAL)).forEach { r -> upd(r.startTime.toLocalDate().toString()) { it.copy(floors = r.result[FloorsClimbedRecord.FLOORS_CLIMBED_TOTAL]) } } }
        // Gewicht und Körperzusammensetzung nur von der Waage – Uhr-App oder Ring tragen sonst Profilwerte und Grundumsatz bei
        var scalePk: String? = null
        safe(errors, "Gewicht") {
            val recs = read(WeightRecord::class, startI, endI, origin(s, "Gewicht"))
            val pk = recs.map { it.metadata.dataOrigin.packageName }
            scalePk = pk.filterNot { it.contains("ouraring", true) || it.contains("fitbit", true) || it == "com.google.android.apps.fitness" || it == ctx.packageName }
                .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: pk.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
            recs.filter { it.metadata.dataOrigin.packageName == scalePk }.groupBy { it.time.atZone(zone).toLocalDate().toString() }
                .forEach { (k, v) -> upd(k) { it.copy(weight = v.map { r -> r.weight.inKilograms }.average()) } }
        }
        fun <T : Record> scale(recs: List<T>): List<T> = scalePk?.let { p -> recs.filter { it.metadata.dataOrigin.packageName == p } } ?: emptyList()

        // Nachtwerte gehören zum Morgen: alles ab 18 Uhr zählt zum nächsten Tag
        fun nightDate(t: Instant): String { val l = t.atZone(zone); return (if (l.hour >= 18) l.toLocalDate().plusDays(1) else l.toLocalDate()).toString() }
        val origins = store.value.origins.toMutableMap()
        fun seen(metric: String, recs: List<Record>) { origins[metric] = (origins[metric].orEmpty() + recs.map { it.metadata.dataOrigin.packageName }).distinct() }
        // Bei „Automatisch“ nie Geräte mischen: für Nachtwerte zählt der Ring, sonst die Quelle mit den meisten Daten
        fun <T : Record> pref(metric: String, recs: List<T>): List<T> {
            if (origin(s, metric).isNotEmpty()) return recs
            val pk = recs.map { it.metadata.dataOrigin.packageName }
            // Nachtwerte vom Ring; was tagsüber entsteht (Schritte, VO2max), lieber von der Uhr
            val dayMetric = metric in setOf("Schritte", "VO2max")
            val ring = pk.firstOrNull { it.contains("ouraring", true) }
            val other = pk.filterNot { it.contains("ouraring", true) }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
            val p = if (dayMetric) other ?: ring else ring ?: other
            return recs.filter { it.metadata.dataOrigin.packageName == p }
        }

        safe(errors, "Körperfett") {
            val recs = read(BodyFatRecord::class, startI, endI, origin(s, "Körperfett")); seen("Körperfett", recs)
            (if (s.sources["Körperfett"].let { it == null || it == "auto" }) scale(recs).ifEmpty { recs } else recs).groupBy { it.time.atZone(zone).toLocalDate().toString() }.forEach { (k, v) -> upd(k) { it.copy(bodyFat = v.last().percentage.value) } }
        }
        safe(errors, "Temperatur") {
            // Alle Geräte, die Temperatur messen (Ring nachts, Uhr wenn getragen): je Gerät und Nacht ein Mittel,
            // dann der Mittelwert über die Geräte. Misst nur eines, zählt dieses eine.
            val recs = read(SkinTemperatureRecord::class, nightI, endI, emptySet()); seen("Temperatur", recs)
            val src = { r: SkinTemperatureRecord -> r.metadata.dataOrigin.packageName }
            // Geräte ohne Abweichungswerte: Abweichung zur eigenen Basis des Geräts im Zeitraum
            val absBase = recs.filter { it.deltas.isEmpty() && it.baseline != null }.groupBy(src)
                .mapValues { (_, l) -> l.mapNotNull { it.baseline?.inCelsius }.average() }
            recs.groupBy { nightDate(it.startTime) }.forEach { (k, v) ->
                val perDevice = v.groupBy(src).mapNotNull { (pk, l) ->
                    val ds = l.flatMap { r -> r.deltas }.map { x -> x.delta.inCelsius }.filter { it in -5.0..5.0 }
                    val dev = if (ds.isNotEmpty()) ds.average()
                        else absBase[pk]?.let { b -> l.mapNotNull { it.baseline?.inCelsius }.takeIf { it.isNotEmpty() }?.average()?.minus(b) }
                    dev?.let { pk to it }
                }.toMap()
                if (perDevice.isNotEmpty()) upd(k) { day ->
                    // Ouras eigener Wert aus dem Export ersetzt den Ring-Wert und wird mit den anderen Geräten gemittelt
                    val vals = perDevice.filterKeys { !(day.ouraReadiness != null && day.tempDevOura != null && it.contains("ouraring", true)) }.values.toList()
                    // Geräte ohne den Ring merken; Ouras Wert kommt getrennt dazu – sonst zählt der Ring je nach Abgleich einmal oder zweimal
                    val dev = vals.takeIf { it.isNotEmpty() }?.average(); val oura = day.tempDevOura?.takeIf { day.ouraReadiness != null }
                    // eigene Eingabe zählt wie ein weiteres Gerät
                    day.copy(tempDevice = dev, tempDev = listOfNotNull(dev, oura, day.tempManual).average(),
                        tempSrc = perDevice.keys.joinToString(" + ") { sourceName(it) } + (if (day.tempManual != null) " + Eingabe" else ""))
                }
            }
        }
        val nights = mutableMapOf<String, Pair<Instant, Instant>>()
        safe(errors, "Schlaf") {
            // Schlaf immer von allen Geräten lesen – eine früher fest gewählte Schlafquelle schränkt das nicht mehr ein
            val recs = read(SleepSessionRecord::class, startI.minus(Duration.ofHours(12)), endI, emptySet()); seen("Schlaf", recs)
            // Alle Geräte zeichnen Schlaf auf. Überlappen sich Aufzeichnungen verschiedener Geräte, ist es derselbe Schlaf:
            // dann zählt der Mittelwert, nicht die Summe. Schlaftag wie bei Oura: was nach 18 Uhr endet, zählt zum nächsten Tag.
            val sleepingStages = setOf(SleepSessionRecord.STAGE_TYPE_DEEP, SleepSessionRecord.STAGE_TYPE_REM, SleepSessionRecord.STAGE_TYPE_LIGHT, SleepSessionRecord.STAGE_TYPE_SLEEPING)
            fun dayOf(i: Instant) = i.atZone(zone).let { e -> if (e.hour >= 18) e.toLocalDate().plusDays(1) else e.toLocalDate() }.toString()
            fun asleep(ses: SleepSessionRecord): Double = if (ses.stages.isEmpty()) Duration.between(ses.startTime, ses.endTime).seconds / 60.0
                else ses.stages.filter { it.stage in sleepingStages }.sumOf { Duration.between(it.startTime, it.endTime).seconds / 60.0 }

            fun nightOf(src: String, main: SleepSessionRecord, parts: List<SleepSessionRecord>): SleepMerge.Ep {
                var sleep = 0.0; var deep = 0.0; var rem = 0.0; var awake = 0.0; var inBed = 0.0; var ups = 0; var latency: Double? = null
                val staged = parts.any { it.stages.isNotEmpty() }
                parts.forEach { ses ->
                    val total = Duration.between(ses.startTime, ses.endTime).seconds / 60.0
                    inBed += total
                    if (ses.stages.isEmpty()) sleep += total
                    // Lücken zwischen den Phasen zählen als wach, damit Schlaf + Wach = Zeit im Bett
                    else awake += (total - ses.stages.sumOf { Duration.between(it.startTime, it.endTime).seconds / 60.0 }).coerceAtLeast(0.0)
                    ses.stages.forEachIndexed { i, st ->
                        val m = Duration.between(st.startTime, st.endTime).seconds / 60.0
                        when (st.stage) {
                            SleepSessionRecord.STAGE_TYPE_DEEP -> { deep += m; sleep += m }
                            SleepSessionRecord.STAGE_TYPE_REM -> { rem += m; sleep += m }
                            SleepSessionRecord.STAGE_TYPE_LIGHT, SleepSessionRecord.STAGE_TYPE_SLEEPING -> sleep += m
                            SleepSessionRecord.STAGE_TYPE_AWAKE, SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED, SleepSessionRecord.STAGE_TYPE_OUT_OF_BED -> {
                                awake += m
                                if (i == 0) latency = m else if (i < ses.stages.size - 1) ups++
                            }
                        }
                    }
                }
                // Hypnogramm der Hauptschlafphase: eine Stelle je 5 Minuten
                val hyp = if (main.stages.isEmpty()) null else run {
                    val n = (Duration.between(main.startTime, main.endTime).toMinutes() / 5).toInt().coerceIn(0, 200)
                    val arr = CharArray(n) { 'W' }
                    main.stages.forEach { st ->
                        val c = when (st.stage) { SleepSessionRecord.STAGE_TYPE_DEEP -> 'D'; SleepSessionRecord.STAGE_TYPE_REM -> 'R'
                            SleepSessionRecord.STAGE_TYPE_LIGHT, SleepSessionRecord.STAGE_TYPE_SLEEPING -> 'L'; else -> 'W' }
                        val a0 = (Duration.between(main.startTime, st.startTime).toMinutes() / 5.0).toInt(); val b0 = (Duration.between(main.startTime, st.endTime).toMinutes() / 5.0).toInt()
                        for (i in a0.coerceAtLeast(0) until b0.coerceAtMost(n)) arr[i] = c
                    }
                    String(arr)
                }
                // Einschlafzeit: bis zum ersten durchgehenden Schlaf von mindestens 10 Minuten
                run {
                    var runStart: Instant? = null; var runMin = 0.0
                    for (x in main.stages.sortedBy { it.startTime }) {
                        if (x.stage in sleepingStages) { if (runStart == null) { runStart = x.startTime; runMin = 0.0 }; runMin += Duration.between(x.startTime, x.endTime).seconds / 60.0
                            if (runMin >= 10) { latency = Duration.between(main.startTime, runStart!!).seconds / 60.0; break } }
                        else runStart = null
                    }
                }
                val start = parts.minOf { it.startTime }; val end = parts.maxOf { it.endTime }
                return SleepMerge.Ep(src, start, end, sleep, if (staged) deep else null, if (staged) rem else null, awake, inBed, ups, latency, hyp)
            }

            // Je Gerät und Schlaftag: Nacht (längste Aufzeichnung samt Teilstücken) und Tagschlaf
            val nightEps = mutableMapOf<String, MutableList<SleepMerge.Ep>>()
            val napEps = mutableMapOf<String, MutableList<SleepMerge.Nap>>()
            recs.groupBy { it.metadata.dataOrigin.packageName }.forEach { (src, list) ->
                list.groupBy { dayOf(it.endTime) }.forEach { (k, l) ->
                    val main = l.maxByOrNull { Duration.between(it.startTime, it.endTime) }!!
                    val mainIsNap = main.startTime.atZone(zone).hour in 9..20 && Duration.between(main.startTime, main.endTime).toMinutes() < 180
                    val naps = l.filter { (it !== main || mainIsNap) && it.startTime.atZone(zone).hour in 9..21 && Duration.between(it.startTime, it.endTime).toMinutes() >= 15 }
                    naps.forEach { napEps.getOrPut(k) { mutableListOf() } += SleepMerge.Nap(it.startTime, it.endTime, asleep(it)) }
                    // Abends eingenickt und mindestens 90 Min. später richtig ins Bett: das Nickerchen ist nicht der Beginn der Nacht
                    val doze = if (mainIsNap) emptyList() else l.filter { it !== main && it !in naps && Duration.between(it.startTime, it.endTime).toMinutes() < 90 && Duration.between(it.endTime, main.startTime).toMinutes() >= 90 }
                    doze.filter { asleep(it) >= 10 }.forEach { napEps.getOrPut(k) { mutableListOf() } += SleepMerge.Nap(it.startTime, it.endTime, asleep(it)) }
                    val nightParts = l.filter { it !in naps && it !in doze }
                    if (nightParts.isNotEmpty()) nightEps.getOrPut(k) { mutableListOf() } += nightOf(src, nightParts.maxByOrNull { Duration.between(it.startTime, it.endTime) }!!, nightParts)
                }
            }
            (nightEps.keys + napEps.keys).forEach { k ->
                val (night, napList) = SleepMerge.merge(nightEps[k].orEmpty(), napEps[k].orEmpty(), zone)
                val napMin = napList.sumOf { it.min }
                val napText = napList.joinToString(", ") { n -> val a = n.start.atZone(zone); val b = n.end.atZone(zone); "%d:%02d–%d:%02d".format(a.hour, a.minute, b.hour, b.minute) }
                if (night == null) { upd(k) { it.copy(napMin = napMin.takeIf { it > 0 }, napText = napText.takeIf { napMin > 0 }) }; return@forEach }
                val start = night.start; val end = night.end
                val hyp = night.hyp; val sleep = night.sleep; val awake = night.awake; val inBed = night.inBed
                val latency = night.latency; val ups = night.ups; val deep = night.deep; val rem = night.rem
                // Für die Tageswerte (Puls, Stress) zählt die ganze Zeit, in der irgendein Gerät Schlaf gesehen hat
                nights[k] = night.spanStart to night.spanEnd
                val mid = start.plus(Duration.between(start, end).dividedBy(2))
                val midH = Duration.between(LocalDate.parse(k).atStartOfDay(zone).toInstant(), mid).toMinutes() / 60.0
                val eL = end.atZone(zone); val sL = start.atZone(zone)
                val wakeH = eL.hour + eL.minute / 60.0
                val bedH = (sL.hour + sL.minute / 60.0).let { if (it < 12) it + 24 else it }
                val srcText = night.sources.joinToString(" + ") { sourceName(it) }
                upd(k) { it.copy(hyp = hyp, napMin = napMin.takeIf { it > 0 }, napText = napText.takeIf { napMin > 0 }, wakeH = wakeH, bedH = bedH, sleepMin = sleep, deepMin = deep?.takeIf { it > 0 }, remMin = rem?.takeIf { it > 0 },
                    awakeMin = (awake - (latency ?: 0.0)).coerceAtLeast(0.0), inBedMin = inBed, wakeUps = ups, sleepMid = midH, latencyMin = latency, sleepSrc = srcText) }
            }
        }
        // Ruhepuls wie Oura: niedrigster 5-Minuten-Schnitt im Hauptschlaf (nur wenn kein Ruhepuls geliefert wird)
        // Ruhepuls-Einträge gehören zur Nacht, nicht zum Kalendertag des Eintrags
        // Nachtwerte (HRV, Sauerstoff, Atmung) nur aus dem Schlaf: Der Ring misst auch tagsüber, und Werte im Wachzustand
        // (z. B. HRV um 30 ms statt nachts über 50) würden den Nachtschnitt verfälschen.
        fun inNight(k: String, t: Instant): Boolean {
            nights[k]?.let { (a, b) -> return !t.isBefore(a.minusSeconds(1800)) && t.isBefore(b.plusSeconds(1800)) }
            val h = t.atZone(zone).hour; return h >= 21 || h < 10
        }
        safe(errors, "HRV") {
            val recs = read(HeartRateVariabilityRmssdRecord::class, nightI, endI, origin(s, "HRV")); seen("HRV", recs)
            pref("HRV", recs).groupBy { nightDate(it.time) }.forEach { (k, all) -> val v = all.filter { inNight(k, it.time) }; if (v.isNotEmpty()) upd(k) { it.copy(hrv = v.map { r -> r.heartRateVariabilityMillis }.average()) } }
        }
        // Sauerstoffsättigung: nachts vom Ring
        safe(errors, "SpO2") {
            val recs = read(OxygenSaturationRecord::class, nightI, endI, origin(s, "SpO2")); seen("SpO2", recs)
            pref("SpO2", recs).groupBy { nightDate(it.time) }.forEach { (k, all) -> val v = all.filter { inNight(k, it.time) }; if (v.isNotEmpty()) upd(k) { it.copy(spo2 = v.map { r -> r.percentage.value }.average()) } }
        }
        safe(errors, "Atmung") {
            val recs = read(RespiratoryRateRecord::class, nightI, endI, origin(s, "Atmung")); seen("Atmung", recs)
            pref("Atmung", recs).groupBy { nightDate(it.time) }.forEach { (k, all) -> val v = all.filter { inNight(k, it.time) }; if (v.isNotEmpty()) upd(k) { it.copy(resp = v.map { r -> r.rate }.average()) } }
        }
        safe(errors, "Ruhepuls") {
            val recs = read(RestingHeartRateRecord::class, startI.minus(Duration.ofHours(12)), endI, origin(s, "Ruhepuls")); seen("Ruhepuls", recs)
            // Ruhepuls gehört zur Nacht, die nur der Ring misst. Der Ruhepuls der Uhr (tagsüber gemessen, deutlich höher) zählt nicht –
            // fehlt er vom Ring, wird er unten aus dem Nachtpuls des Rings berechnet.
            val auto = s.sources["Ruhepuls"].let { it == null || it == "auto" }
            (if (auto) recs.filter { it.metadata.dataOrigin.packageName.contains("ouraring", true) } else recs).groupBy { nightDate(it.time) }.forEach { (k, v) -> upd(k) { it.copy(restingHr = v.map { r -> r.beatsPerMinute.toDouble() }.average()) } }
        }
        safe(errors, "Ruhepuls nachts") {
            var day = from
            while (!day.isAfter(to)) {
                val k = day.toString(); day = day.plusDays(1)
                if (days[k]?.restingHr != null) continue
                val w = nights[k] ?: (LocalDate.parse(k).minusDays(1).atTime(21, 0).atZone(zone).toInstant() to LocalDate.parse(k).atTime(10, 0).atZone(zone).toInstant())
                val hr = pref("Ruhepuls", read(HeartRateRecord::class, w.first.minus(Duration.ofMinutes(30)), w.second.plus(Duration.ofMinutes(30)), origin(s, "Ruhepuls")))
                val smp = hr.flatMap { it.samples }.sortedBy { it.time }
                if (smp.size < 5) continue
                var best = Double.MAX_VALUE; var j = 0; var sum = 0.0
                for (i in smp.indices) {
                    sum += smp[i].beatsPerMinute
                    // Fenster bis 10 Minuten: Oura liefert nur alle 5 Minuten einen Wert
                    while (Duration.between(smp[j].time, smp[i].time).toMinutes() > 10) { sum -= smp[j].beatsPerMinute; j++ }
                    val n = i - j + 1
                    if (n >= 2 && Duration.between(smp[j].time, smp[i].time).toMinutes() >= 2) best = minOf(best, sum / n)
                }
                if (best > 200) best = smp.minOf { it.beatsPerMinute }.toDouble()
                if (best < 200) upd(k) { it.copy(restingHr = best) }
            }
        }
        // Puls der Nacht: nachts trägst du nur den Ring, darum zählen hier allein seine Werte
        safe(errors, "Nachtpuls") {
            nights.forEach { (k, w) ->
                if (LocalDate.parse(k).isBefore(to.minusDays(13))) return@forEach
                if ((days[k] ?: store.value.days[k])?.nightHr?.isNotEmpty() == true && LocalDate.parse(k).isBefore(to.minusDays(1))) return@forEach
                val recs = read(HeartRateRecord::class, w.first, w.second, emptySet())
                val ring = recs.filter { it.metadata.dataOrigin.packageName.contains("ouraring", true) }.ifEmpty { recs }
                val n = (Duration.between(w.first, w.second).toMinutes() / 5).toInt().coerceIn(1, 200)
                val sum = DoubleArray(n); val cnt = IntArray(n)
                ring.flatMap { it.samples }.forEach { q -> val i = (Duration.between(w.first, q.time).toMinutes() / 5).toInt(); if (i in 0 until n) { sum[i] += q.beatsPerMinute.toDouble(); cnt[i]++ } }
                val bins = (0 until n).map { if (cnt[it] > 0) (sum[it] / cnt[it]).roundToInt() else 0 }
                if (bins.count { it > 0 } >= 6) upd(k) { it.copy(nightHr = bins) }
            }
        }
        // Tagesrhythmus: Schritte je Stunde der letzten 4 Wochen
        safe(errors, "Stundenschritte") {
            val hs = hourly(maxOf(from, to.minusDays(27)), to, zone, s)
            hs.forEach { (k, arr) -> upd(k) { it.copy(hourSteps = arr, ringHours = ringHoursTmp[k]?.sorted().orEmpty()) } }
        }
        // Körperzusammensetzung der Waage (Fitdays schreibt je nach Einstellung diese Werte)
        fun comp(k: String, date: String, v: Double) = upd(date) { it.copy(comp = it.comp + (k to v)) }
        safe(errors, "Fettfreie Masse") { scale(read(LeanBodyMassRecord::class, startI, endI, emptySet())).forEach { comp("Fettfreie Masse", it.time.atZone(zone).toLocalDate().toString(), it.mass.inKilograms) } }
        safe(errors, "Knochenmasse") { scale(read(BoneMassRecord::class, startI, endI, emptySet())).forEach { comp("Knochenmasse", it.time.atZone(zone).toLocalDate().toString(), it.mass.inKilograms) } }
        safe(errors, "Wasser") { scale(read(BodyWaterMassRecord::class, startI, endI, emptySet())).forEach { comp("Wassergehalt", it.time.atZone(zone).toLocalDate().toString(), it.mass.inKilograms) } }
        safe(errors, "Grundumsatz") { scale(read(BasalMetabolicRateRecord::class, startI, endI, emptySet())).forEach { comp("Grundumsatz", it.time.atZone(zone).toLocalDate().toString(), it.basalMetabolicRate.inKilocaloriesPerDay) } }
        safe(errors, "VO2max") {
            val recs = read(Vo2MaxRecord::class, startI, endI, emptySet()); seen("VO2max", recs)
            pref("VO2max", recs).groupBy { it.time.atZone(zone).toLocalDate().toString() }.forEach { (k, v) -> upd(k) { it.copy(vo2 = v.last().vo2MillilitersPerMinuteKilogram) } }
        }
        safe(errors, "Blutdruck") {
            val recs = read(BloodPressureRecord::class, startI, endI, emptySet()); seen("Blutdruck", recs)
            recs.groupBy { it.time.atZone(zone).toLocalDate().toString() }.forEach { (k, v) ->
                upd(k) { it.copy(bpSys = v.map { r -> r.systolic.inMillimetersOfMercury }.average(), bpDia = v.map { r -> r.diastolic.inMillimetersOfMercury }.average()) }
            }
        }
        // Tagespuls auswerten: Belastung, Pulszonen, Stress und Erholung tagsüber
        safe(errors, "Tagespuls") {
            val age = if (s.birthYear > 0) to.year - s.birthYear else 35
            val hrMax = 208 - 0.7 * age
            val sessions = read(ExerciseSessionRecord::class, startI, endI, emptySet()).map { it.startTime to it.endTime }
            // Neue Rechenregeln oder erster Lauf: die ganze Spanne neu rechnen (bis 120 Tage für den Langzeitverlauf)
            val tpPrefs = ctx.getSharedPreferences("hc", Context.MODE_PRIVATE)
            val force = tpPrefs.getInt("tp", 0) < TP_VERSION
            var day = if (force) from else maxOf(from, to.minusDays(27))
            var carry: Pair<String, Double>? = null   // Tagschlaf, der nach 18 Uhr endete: zählt wie bei Oura zum Folgetag
            while (!day.isAfter(to)) {
                val k = day.toString(); day = day.plusDays(1)
                val fromEvening = carry; carry = null
                val old = days[k] ?: store.value.days[k]
                if (!force && old?.trimp != null && LocalDate.parse(k).isBefore(to.minusDays(2))) continue
                val ds = LocalDate.parse(k).atStartOfDay(zone).toInstant(); val de = ds.plus(Duration.ofDays(1))
                val allHr = read(HeartRateRecord::class, ds, de, origin(s, "Puls"))
                val isRing = { r: HeartRateRecord -> r.metadata.dataOrigin.packageName.contains("ouraring", true) }
                val ringS = allHr.filter(isRing).flatMap { it.samples }; val watchS = allHr.filterNot(isRing).flatMap { it.samples }
                val nightW = nights[k]; val prevNight = nights[dateMinus(k, -1)]
                fun inSleep(t: Instant) = listOfNotNull(nightW, prevNight).any { !t.isBefore(it.first) && t.isBefore(it.second) }
                // Nachts gilt nur der Ring. Tagsüber werden Uhr und Ring zusammengeführt: misst in einer Minute beides,
                // zählt der Mittelwert, sonst der Wert, der da ist – so fallen Lücken eines Geräts nicht aus der Stressanalyse
                val night0 = ringS.filter { inSleep(it.time) }.ifEmpty { watchS.filter { inSleep(it.time) } }
                // Tagsüber misst die Uhr den Puls genauer (in Bewegung stört am Finger jede Handbewegung): hat die Uhr in einer Minute
                // einen Wert, zählt nur sie. Der Ring füllt allein die Minuten, in denen die Uhr nichts gemessen hat.
                val wMin = watchS.filter { !inSleep(it.time) }.groupBy { it.time.epochSecond / 60 }
                val rMin = ringS.filter { !inSleep(it.time) }.groupBy { it.time.epochSecond / 60 }
                val day0 = (wMin.keys + rMin.keys).map { m -> HeartRateRecord.Sample(Instant.ofEpochSecond(m * 60), (wMin[m] ?: rMin[m]!!).map { it.beatsPerMinute }.average().roundToLong()) }
                val smp = (night0 + day0).filter { !it.time.isBefore(ds) && it.time.isBefore(de) }.sortedBy { it.time }
                if (smp.size < 30) continue
                // Ruhepuls als Bezug; Messfehler (z. B. 0) ignorieren
                val rhr = listOf(days[k]?.restingHr, days[dateMinus(k, 1)]?.restingHr, store.value.days[dateMinus(k, 1)]?.restingHr, store.value.days[k]?.oRhr, store.value.days[dateMinus(k, 1)]?.oRhr, (2L..14L).firstNotNullOfOrNull { n -> store.value.days[dateMinus(k, n)]?.let { it.restingHr ?: it.oRhr } }).firstOrNull { it != null && it in 30.0..110.0 } ?: 60.0
                val moving = HashSet<Long>(); val anyStep = HashSet<Long>(); val light = HashSet<Long>()
                pref("Schritte", read(StepsRecord::class, ds, de, emptySet())).forEach { r ->
                    val mins = maxOf(1L, Duration.between(r.startTime, r.endTime).toMinutes())
                    if (r.count > 0 && mins <= 30) { var t = r.startTime; while (t.isBefore(r.endTime)) { anyStep.add(t.epochSecond / 60); t = t.plusSeconds(60) } }
                    if (r.count / mins >= 40) { var t = r.startTime; while (t.isBefore(r.endTime)) { moving.add(t.epochSecond / 60); t = t.plusSeconds(60) } }
                    // Leichte Bewegung (Gehen in der Wohnung, Stehen, Treppe): diese Minute und die zwei danach sind kein Ruhezustand.
                    // Oura misst Stress nur, wenn man wach ist und weitgehend still sitzt.
                    if (r.count / mins >= 10 && mins <= 30) { var t = r.startTime; while (t.isBefore(r.endTime)) { val m = t.epochSecond / 60; light.add(m); light.add(m + 1); light.add(m + 2); t = t.plusSeconds(60) } }
                }
                val night = nights[k]
                var trimp = 0.0; val z = DoubleArray(5); var stress = 0.0; var rec = 0.0; var azm = 0.0
                var daySum = 0.0; var dayN = 0; var nightSum = 0.0; var nightN = 0
                var hMin = Double.MAX_VALUE; var hMax = 0.0; val hSum = DoubleArray(24); val hCnt = IntArray(24)
                val qSum = DoubleArray(96); val qCnt = IntArray(96); val qAfter = IntArray(96); var after = 0.0
                val fSum = DoubleArray(288); val fCnt = IntArray(288)
                // Stress gemessen an dir selbst (wie Oura): nicht nur am Ruhepuls, sondern an deinem üblichen Puls im Sitzen
                // der letzten 14 Tage. Liegt der heute den ganzen Tag höher (müde, warm, kurze Nacht), ist nicht jede Minute „Stress“.
                val usual = (1L..14L).mapNotNull { (days[dateMinus(k, it)] ?: store.value.days[dateMinus(k, it)])?.hrDay }.filter { it in 40.0..120.0 }
                    .takeIf { it.size >= 5 }?.sorted()?.let { it[it.size / 2] }
                val thr = maxOf(rhr + maxOf(15.0, 0.22 * (hrMax - rhr)), (usual ?: 0.0) + 12)
                // Minuten mit Bewegung oder Training: der Puls danach zählt als „Stress nach Aktivität“
                fun recentlyActive(t: Instant): Boolean { val m = t.epochSecond / 60; return (1L..20L).any { (m - it) in moving } || sessions.any { !t.isBefore(it.second) && Duration.between(it.second, t).toMinutes() < 30 } }
                val hLoad = DoubleArray(24); val hStress = DoubleArray(24); val hRec = DoubleArray(24)
                // Ruhe wie bei Oura: gemessen am eigenen tiefsten 30-Minuten-Schnitt des Tages (wach, still sitzend),
                // nicht nur am nächtlichen Ruhepuls – tagsüber liegt der Puls im Sitzen naturgemäß höher.
                val still30 = smp.filter { s0 -> val tt = s0.time; val m = tt.epochSecond / 60
                    tt.atZone(zone).hour in 7..21 && !inSleep(tt) && m !in moving && m !in light && sessions.none { !tt.isBefore(it.first) && tt.isBefore(it.second) } }
                var dayLow: Double? = null
                run { var j = 0; var sum = 0.0
                    for (i2 in still30.indices) { sum += still30[i2].beatsPerMinute
                        while (Duration.between(still30[j].time, still30[i2].time).toMinutes() >= 30) { sum -= still30[j].beatsPerMinute; j++ }
                        val n = i2 - j + 1
                        if (n >= 10) { val avg = sum / n; if (dayLow == null || avg < dayLow!!) dayLow = avg } } }
                val restLimit = maxOf(rhr + 8, (dayLow ?: 0.0) + 4)
                for (i in smp.indices) {
                    val t = smp[i].time; val hr = smp[i].beatsPerMinute.toDouble(); val hh = t.atZone(zone).hour
                    val dt = if (i + 1 < smp.size) minOf(5.0, Duration.between(t, smp[i + 1].time).seconds / 60.0) else 1.0
                    val pct = ((hr - rhr) / (hrMax - rhr)).coerceIn(0.0, 1.2)
                    if (pct > 0.3) { val x = dt * pct * 0.64 * kotlin.math.exp(1.92 * pct); trimp += x; hLoad[t.atZone(zone).hour] += x }
                    when { pct >= 0.9 -> z[4] += dt; pct >= 0.8 -> z[3] += dt; pct >= 0.7 -> z[2] += dt; pct >= 0.6 -> z[1] += dt; pct >= 0.5 -> z[0] += dt }
                    if (!inSleep(t)) { if (pct >= 0.6) azm += 2 * dt else if (pct >= 0.4) azm += dt }
                    val h = t.atZone(zone).hour
                    // Schlaf am Morgen (Nacht davor) und am Abend (beginnende Nacht) zählt nicht als Tag
                    val asleep = inSleep(t)
                    val inEx = sessions.any { !t.isBefore(it.first) && t.isBefore(it.second) }
                    if (asleep) { nightSum += hr; nightN++ } else { hSum[hh] += hr; hCnt[hh]++; if (hr < hMin) hMin = hr; if (hr > hMax) hMax = hr }
                    if (h in 7..21 && !asleep && !inEx && (t.epochSecond / 60) !in moving) { daySum += hr; dayN++ }
                    val still = (t.epochSecond / 60).let { it !in moving && it !in light }
                    if (!asleep && !inEx && still) {
                        val q = (t.atZone(zone).hour * 4 + t.atZone(zone).minute / 15).coerceIn(0, 95); qSum[q] += hr; qCnt[q]++
                        val f5 = (t.atZone(zone).hour * 12 + t.atZone(zone).minute / 5).coerceIn(0, 287); fSum[f5] += hr; fCnt[f5]++
                        if (hr >= rhr + (thr - rhr) * 0.45 && recentlyActive(t)) qAfter[q]++
                    }
                    // Stress und Ruhe zählen in jeder wachen Stunde – auch vor 7 und nach 22 Uhr (die Kurve zeigt diese Zeiten ja auch)
                    if (!asleep && !inEx && still) {
                        if (hr >= thr && pct < 0.6) { if (recentlyActive(t)) after += dt else { stress += dt; hStress[h] += dt } }
                        else if (hr <= restLimit) { rec += dt; hRec[h] += dt }
                    }
                }
                // Tagschlaf erkennen (Oura gibt ihn nicht an Health Connect weiter): ruhiger Puls nahe am Ruhepuls, kaum Schritte.
                // Kurzes Aufwachen (bis 10 Min.) oder Umdrehen unterbricht den Schlaf nicht; jeder Abschnitt ab 25 Min. zählt.
                val calmStep = HashSet<Long>()
                pref("Schritte", read(StepsRecord::class, ds, de, emptySet())).forEach { r ->
                    val mins = maxOf(1L, Duration.between(r.startTime, r.endTime).toMinutes())
                    if (r.count / mins >= 15) { var t = r.startTime; while (t.isBefore(r.endTime)) { calmStep.add(t.epochSecond / 60); t = t.plusSeconds(60) } }
                }
                // Grenze: 12 über dem Ruhepuls oder 8 über dem Durchschnittspuls der letzten Nacht – was höher ist
                val nightAvg = nightSum.takeIf { nightN >= 30 }?.let { it / nightN }
                val napLimit = maxOf(rhr + 12, (nightAvg ?: rhr + 5) + 8)
                val segs = mutableListOf<Pair<Instant, Instant>>()
                var a: Instant? = null; var last: Instant? = null
                fun close() { val x = a; val y = last; if (x != null && y != null && Duration.between(x, y).toMinutes() >= 25) segs += x to y; a = null; last = null }
                for (q in smp) {
                    val t = q.time; val h = t.atZone(zone).hour
                    val inNight = night != null && !t.isBefore(night.first.minus(Duration.ofMinutes(20))) && t.isBefore(night.second.plus(Duration.ofMinutes(45)))
                    val calm = h in 10..20 && !inNight && q.beatsPerMinute <= napLimit && (t.epochSecond / 60) !in calmStep && sessions.none { !t.isBefore(it.first) && t.isBefore(it.second) }
                    val l = last
                    if (calm) { if (l != null && Duration.between(l, t).toMinutes() > 20) close(); if (a == null) a = t; last = t }
                    else if (l != null && Duration.between(l, t).toMinutes() > 10) close()
                }
                close()
                // Abschnitte mit kurzer Lücke zusammenfassen
                val merged = mutableListOf<Pair<Instant, Instant>>()
                segs.forEach { sg -> val pv = merged.lastOrNull(); if (pv != null && Duration.between(pv.second, sg.first).toMinutes() <= 20) merged[merged.lastIndex] = pv.first to sg.second else merged += sg }
                var own: Pair<String, Double>? = null
                val dayNaps = merged.filter { it.second.atZone(zone).hour < 18 }
                merged.filter { it.second.atZone(zone).hour >= 18 }.maxByOrNull { Duration.between(it.first, it.second) }?.let { sg ->
                    val x = sg.first.atZone(zone); val y = sg.second.atZone(zone)
                    carry = "%d:%02d–%d:%02d".format(x.hour, x.minute, y.hour, y.minute) to Duration.between(sg.first, sg.second).seconds / 60.0 }
                if (dayNaps.isNotEmpty()) own = dayNaps.joinToString(", ") { sg -> val x = sg.first.atZone(zone); val y = sg.second.atZone(zone); "%d:%02d–%d:%02d".format(x.hour, x.minute, y.hour, y.minute) } to
                    dayNaps.sumOf { Duration.between(it.first, it.second).seconds / 60.0 }
                val guesses = listOfNotNull(fromEvening, own)
                upd(k) { it.copy(napGuess = guesses.joinToString(", ") { g -> g.first }.takeIf { guesses.isNotEmpty() }, napGuessMin = guesses.sumOf { g -> g.second }.takeIf { guesses.isNotEmpty() }) }
                val curve = (0 until 96).map { q -> if (qCnt[q] == 0) -1 else { val v = qSum[q] / qCnt[q]
                    when { v <= restLimit -> 0; v <= maxOf(restLimit + 1, rhr + (thr - rhr) * 0.45) -> 1; v < thr -> 2; else -> 3 } } }
                // Viertelstunden, deren erhöhter Puls überwiegend direkt nach Bewegung oder Training kam
                val afterQ = (0 until 96).filter { q -> curve[q] >= 2 && qAfter[q] * 2 >= qCnt[q] }
                // Stufenlos: innerhalb jeder Stufe zählt, wie nah der Puls an der nächsten Grenze liegt (Grenzen wie oben)
                val b1 = restLimit; val b2 = maxOf(restLimit + 1, rhr + (thr - rhr) * 0.45); val b3 = maxOf(thr, b2 + 1)
                fun fine(v: Double): Int = when {
                    v <= b1 -> 100 * ((v - (b1 - 12)) / 12).coerceIn(0.0, 0.999)
                    v <= b2 -> 100 + 100 * ((v - b1) / (b2 - b1))
                    v < b3 -> 200 + 100 * ((v - b2) / (b3 - b2))
                    else -> 300 + 100 * ((v - b3) / 20).coerceIn(0.0, 1.0)
                }.roundToInt().coerceIn(0, 400)
                val fineCurve = (0 until 288).map { i -> if (fCnt[i] == 0) -1 else fine(fSum[i] / fCnt[i]) }
                upd(k) { it.copy(stressCurve = curve, stressFine = fineCurve, stressAfterMin = after, stressAfterQ = afterQ) }
                // Aktueller Puls: Mittel der letzten 5 Minuten mit Messung (Uhr und Ring)
                smp.lastOrNull()?.let { last -> val recent = smp.takeLastWhile { Duration.between(it.time, last.time).toMinutes() < 5 }
                    upd(k) { it.copy(hrLast = recent.map { r -> r.beatsPerMinute.toDouble() }.average(), hrLastAt = last.time.toEpochMilli()) } }
                upd(k) { it.copy(hrMin = hMin.takeIf { it < 300 }, hrMax = hMax.takeIf { it > 0 }, hourHr = (0..23).map { i -> if (hCnt[i] > 0) hSum[i] / hCnt[i] else 0.0 }) }
                upd(k) { it.copy(hourLoad = hLoad.toList(), hourStress = hStress.toList(), hourRec = hRec.toList(), trimp = trimp, zoneMin = z.toList(), azm = azm, stressMin = stress, recoveryMin = rec,
                    hrDay = if (dayN >= 30) daySum / dayN else null, hrNight = if (nightN >= 30) nightSum / nightN else null,
                    stressThr = thr, hrUsual = usual) }
            }
        }
        // Quellen sichtbar machen (eine Woche reicht)
        val weekStart = to.minusDays(6).atStartOfDay(zone).toInstant()
        safe(errors, "Quellen") {
            seen("Schritte", read(StepsRecord::class, weekStart, endI, emptySet()))
            seen("Distanz", read(DistanceRecord::class, weekStart, endI, emptySet()))
            seen("Kalorien", read(ActiveCaloriesBurnedRecord::class, weekStart, endI, emptySet()))
            seen("Etagen", read(FloorsClimbedRecord::class, weekStart, endI, emptySet()))
            seen("Ruhepuls", read(RestingHeartRateRecord::class, weekStart.minus(Duration.ofDays(7)), endI, emptySet()))
            seen("Gewicht", read(WeightRecord::class, startI, endI, emptySet()))
        }

        // Trainings
        val hcWorkouts = mutableListOf<Workout>(); var gotWorkouts = false
        val basal = store.value.days.values.sortedByDescending { it.date }.firstNotNullOfOrNull { it.comp["Grundumsatz"]?.takeIf { b -> b in 900.0..3500.0 } } ?: 1750.0
        safe(errors, "Trainings") {
            val recs = read(ExerciseSessionRecord::class, startI, endI, origin(s, "Training")); seen("Training", recs); gotWorkouts = true
            recs.forEach { r ->
                val range = TimeRangeFilter.between(r.startTime, r.endTime)
                val a = safe(errors, "Trainingsdetails") {
                    client.aggregate(AggregateRequest(setOf(DistanceRecord.DISTANCE_TOTAL, ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL, TotalCaloriesBurnedRecord.ENERGY_TOTAL, HeartRateRecord.BPM_AVG, HeartRateRecord.BPM_MAX), range))
                }
                // Die Uhr meldet je nach Training nur die gesamten Kalorien: dann den Grundumsatz dieser Minuten abziehen
                val wMin = Duration.between(r.startTime, r.endTime).toMinutes().toDouble()
                val active = a?.get(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL)?.inKilocalories
                val rest = a?.get(TotalCaloriesBurnedRecord.ENERGY_TOTAL)?.inKilocalories?.let { WorkoutMerge.activeOf(it, wMin, basal) }
                hcWorkouts += Workout(
                    id = "hc-" + r.metadata.id,
                    // eigene Zuordnung hat Vorrang; Radfahrten der Uhr zählen so, wie du es eingestellt hast (z. B. E-Bike)
                    sport = store.value.sportOverride["hc-" + r.metadata.id] ?: sportOf(r.exerciseType).let { if (it == "Radfahren") s.bikeAs else it },
                    start = r.startTime.toEpochMilli(),
                    durationMin = Duration.between(r.startTime, r.endTime).toMinutes().toDouble(),
                    distanceKm = a?.get(DistanceRecord.DISTANCE_TOTAL)?.inKilometers?.takeIf { it > 0.01 },
                    kcal = listOfNotNull(active, rest).maxOrNull(),
                    avgHr = a?.get(HeartRateRecord.BPM_AVG)?.toDouble(),
                    maxHr = a?.get(HeartRateRecord.BPM_MAX)?.toDouble(),
                    source = sourceName(r.metadata.dataOrigin.packageName),
                    note = r.title,
                )
            }
        }

        // Pulskurve und Zonen je Training: die Uhr zählt, der Ring nur, wenn sie nichts gemessen hat. Neue Trainings werden 2 Tage lang
        // nachgeladen (die Uhr überträgt oft verspätet), ältere nur einmal.
        val curves = HashMap<String, Workout>()
        safe(errors, "Trainingspuls") {
            val now = System.currentTimeMillis(); val had = store.value.workouts.associateBy { it.id }
            val list = (store.value.workouts.filter { !it.id.startsWith("hc-") } + hcWorkouts).filter { it.start >= startI.toEpochMilli() && it.durationMin >= 3 }
            val open = list.filter { w -> val o = had[w.id]; o == null || o.hrStep == 0 || o.durationMin != w.durationMin || now - w.start < 2 * 86_400_000L }
            open.sortedByDescending { it.start }.take(30).forEach { w ->
                val end = w.start + (w.durationMin * 60_000).toLong()
                val recs = read(HeartRateRecord::class, Instant.ofEpochMilli(w.start), Instant.ofEpochMilli(end), origin(s, "Puls"))
                fun smp(ring: Boolean) = recs.filter { it.metadata.dataOrigin.packageName.contains("ouraring", true) == ring }.flatMap { it.samples }.map { it.time.toEpochMilli() to it.beatsPerMinute.toInt() }
                val k = Instant.ofEpochMilli(w.start).atZone(zone).toLocalDate().toString()
                val rest = (0L..14L).firstNotNullOfOrNull { n -> dateMinus(k, n).let { x -> days[x]?.restingHr ?: store.value.days[x]?.let { it.restingHr ?: it.oRhr } }?.takeIf { it in 30.0..110.0 } } ?: 60.0
                val r = Pulse.of(smp(false), w.start, end, rest, Insights.hrMax(s)) ?: Pulse.of(smp(true), w.start, end, rest, Insights.hrMax(s))
                if (r != null) curves[w.id] = Pulse.apply(w, r) else if (had[w.id]?.hrStep ?: 0 <= 0) curves[w.id] = w.copy(hrStep = -1)
            }
        }

        store.update { old ->
            val byId = old.workouts.associateBy { it.id }
            // Abruf fehlgeschlagen (Health Connect bremst oder Freigabe fehlt): bisherige Trainings behalten statt löschen
            val lost = !gotWorkouts || errors.any { it.startsWith("Trainings:") }; val got = hcWorkouts.map { it.id }.toSet()
            val keep = old.workouts.filter { !it.id.startsWith("hc-") || it.start < startI.toEpochMilli() || (lost && it.id !in got) }
            val rpe = old.workouts.associate { it.id to it.rpe }
            val merged = WorkoutMerge.dedupe((keep + hcWorkouts.map { w -> val o = byId[w.id]; w.copy(rpe = rpe[w.id], kcal = w.kcal ?: o?.kcal, distanceKm = w.distanceKm ?: o?.distanceKm, avgHr = w.avgHr ?: o?.avgHr, maxHr = w.maxHr ?: o?.maxHr) }).map { Pulse.keep(it, curves[it.id] ?: byId[it.id]) })
            // Ist ein einzelner Abruf fehlgeschlagen (Health Connect bremst manchmal), bleiben die bisherigen Werte stehen statt zu verschwinden
            fun failed(w: String) = errors.any { it.startsWith("$w:") }
            fun keepOld(k: String, v: Day): Day { val o = old.days[k] ?: return v; var x = v
                if (failed("Schlaf")) x = x.copy(sleepMin = o.sleepMin, deepMin = o.deepMin, remMin = o.remMin, awakeMin = o.awakeMin, inBedMin = o.inBedMin, wakeUps = o.wakeUps, sleepMid = o.sleepMid, latencyMin = o.latencyMin, hyp = o.hyp, wakeH = o.wakeH, bedH = o.bedH, napMin = o.napMin, napText = o.napText)
                if (failed("HRV")) x = x.copy(hrv = o.hrv)
                if (failed("Atmung")) x = x.copy(resp = o.resp)
                if (failed("Ruhepuls") || failed("Ruhepuls nachts")) x = x.copy(restingHr = x.restingHr ?: o.restingHr)
                if (failed("Gewicht")) x = x.copy(weight = o.weight, comp = x.comp.ifEmpty { o.comp })
                if (failed("Körperfett")) x = x.copy(bodyFat = o.bodyFat)
                if (failed("Schritte") || failed("Auffüllen")) x = x.copy(steps = listOfNotNull(x.steps, o.steps).maxOrNull())
                if (failed("Kalorien") || failed("Auffüllen")) x = x.copy(activeKcal = listOfNotNull(x.activeKcal, o.activeKcal).maxOrNull())
                if (failed("Distanz")) x = x.copy(distanceM = o.distanceM)
                if (failed("Etagen")) x = x.copy(floors = o.floors)
                if (failed("Kalorien gesamt")) x = x.copy(totalKcal = o.totalKcal)
                if (listOf("Fettfreie Masse", "Knochenmasse", "Wasser", "Grundumsatz").any { failed(it) }) x = x.copy(comp = o.comp + x.comp)
                return x }
            val withMin = days.mapValues { (k, v) -> keepOld(k, v).let { x -> val dt = LocalDate.parse(k); x.copy(activeMin = WorkoutMerge.activeMin(merged, dt), activeKcal = WorkoutMerge.dayKcal(x.activeKcal, merged, dt)) } }
            old.copy(days = old.days + withMin, workouts = merged, origins = origins, lastSync = System.currentTimeMillis())
        }
        return errors.filterNot { it.endsWith(":$DENIED") }
    }
}

fun sourceName(pkg: String): String = when {
    pkg == OURA_API -> "Oura-Export"
    pkg == MANUAL -> "Eigene Eingabe"
    pkg == "auto" -> "Automatisch"
    pkg.contains("fitbit", true) -> "Pixel Watch (Fitbit)"
    pkg.contains("ouraring", true) -> "Oura"
    pkg.contains("fitdays", true) || pkg.contains("icomon", true) -> "Fitdays"
    pkg == "com.google.android.apps.fitness" -> "Google Fit"
    pkg.contains("samsung", true) -> "Samsung Health"
    pkg.contains("healthdata", true) -> "Health Connect"
    pkg == "com.grabermusik.fitness" -> "Diese App"
    else -> pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
}

package com.grabermusik.fitness

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate

/** Direkter Zugang zum Oura-Konto (OAuth2). Liefert Puls, HRV, Atmung, Temperatur und Ouras eigene Werte. */
object Oura {
    const val REDIRECT = "com.grabermusik.fitness://oura"
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    fun authUrl(clientId: String): String =
        "https://cloud.ouraring.com/oauth/authorize?response_type=code&client_id=${enc(clientId)}" +
            "&redirect_uri=${enc(REDIRECT)}&scope=${enc("personal daily heartrate spo2 workout session stress heart_health tag")}&state=fitness"

    fun connected(s: Settings) = s.ouraAccess.isNotBlank()

    private fun post(url: String, form: Map<String, String>): JSONObject {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = "POST"; c.doOutput = true; c.connectTimeout = 15000; c.readTimeout = 20000
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        c.outputStream.use { it.write(form.entries.joinToString("&") { "${enc(it.key)}=${enc(it.value)}" }.toByteArray()) }
        val code = c.responseCode
        val body = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.readText().orEmpty()
        if (code !in 200..299) throw Exception("Oura antwortet $code: ${body.take(160)}")
        return JSONObject(body)
    }

    private fun get(url: String, token: String): JSONObject {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000; c.readTimeout = 20000
        c.setRequestProperty("Authorization", "Bearer $token")
        val code = c.responseCode
        val body = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.readText().orEmpty()
        if (code == 401) throw Exception("Oura-Anmeldung abgelaufen")
        if (code == 403) throw Exception("Oura verweigert den Zugriff (aktive Mitgliedschaft nötig)")
        if (code !in 200..299) throw Exception("Oura antwortet $code")
        return JSONObject(body)
    }

    private fun saveTokens(store: Store, j: JSONObject) {
        store.update { d ->
            d.copy(settings = d.settings.copy(
                ouraAccess = j.optString("access_token"),
                ouraRefresh = j.optString("refresh_token", d.settings.ouraRefresh),
                ouraExpires = System.currentTimeMillis() + j.optLong("expires_in", 86400) * 1000,
            ))
        }
    }

    suspend fun exchange(store: Store, code: String) = withContext(Dispatchers.IO) {
        val s = store.value.settings
        saveTokens(store, post("https://api.ouraring.com/oauth/token", mapOf(
            "grant_type" to "authorization_code", "code" to code.trim(), "redirect_uri" to REDIRECT,
            "client_id" to s.ouraClientId, "client_secret" to s.ouraSecret)))
    }

    private fun refreshIfNeeded(store: Store) {
        val s = store.value.settings
        if (s.ouraRefresh.isBlank() || System.currentTimeMillis() < s.ouraExpires - 3_600_000) return
        saveTokens(store, post("https://api.ouraring.com/oauth/token", mapOf(
            "grant_type" to "refresh_token", "refresh_token" to s.ouraRefresh,
            "client_id" to s.ouraClientId, "client_secret" to s.ouraSecret)))
    }

    suspend fun sync(store: Store, daysBack: Int = 30): String? = withContext(Dispatchers.IO) {
        if (!connected(store.value.settings)) return@withContext null
        try {
            refreshIfNeeded(store)
            val t = store.value.settings.ouraAccess
            val end = LocalDate.now().plusDays(1)
            val start = end.minusDays(daysBack.toLong())
            val q = "start_date=$start&end_date=$end"
            val base = "https://api.ouraring.com/v2/usercollection"
            val upd = mutableMapOf<String, (Day) -> Day>()
            fun add(day: String, f: (Day) -> Day) { val prev = upd[day]; upd[day] = if (prev == null) f else { d -> f(prev(d)) } }

            get("$base/daily_readiness?$q", t).optJSONArray("data")?.let { a ->
                for (i in 0 until a.length()) { val o = a.getJSONObject(i)
                    val score = o.optInt("score", -1).takeIf { it >= 0 }
                    val rc = o.optJSONObject("contributors")?.let { c -> c.keys().asSequence().mapNotNull { kk -> c.optInt(kk, -1).takeIf { it >= 0 }?.let { "r_$kk" to it } }.toMap() }.orEmpty()
                    val temp = if (o.isNull("temperature_deviation")) null else o.optDouble("temperature_deviation")
                    // Ouras Temperatur zählt wie ein Gerät: gemittelt mit Uhr/Ring aus Health Connect und eigener Eingabe
                    add(o.getString("day")) { it.copy(ouraReadiness = score, tempDevOura = temp, oContrib = it.oContrib.filterKeys { k -> !k.startsWith("r_") } + rc,
                        tempDev = listOfNotNull(it.tempDevice, temp, it.tempManual).takeIf { l -> l.isNotEmpty() }?.average() ?: it.tempDev,
                        tempSrc = if (temp != null) listOfNotNull(it.tempSrc?.takeIf { s -> !s.contains("Oura") }, "Oura").joinToString(" + ") else it.tempSrc) } }
            }
            get("$base/daily_sleep?$q", t).optJSONArray("data")?.let { a ->
                for (i in 0 until a.length()) { val o = a.getJSONObject(i)
                    val sc = o.optJSONObject("contributors")?.let { c -> c.keys().asSequence().mapNotNull { kk -> c.optInt(kk, -1).takeIf { it >= 0 }?.let { "s_$kk" to it } }.toMap() }.orEmpty()
                    add(o.getString("day")) { it.copy(ouraSleep = o.optInt("score", -1).takeIf { s -> s >= 0 }, oContrib = it.oContrib.filterKeys { k -> !k.startsWith("s_") } + sc) } }
            }
            val napsFound = mutableMapOf<String, MutableList<Triple<String, Double, Long>>>()
            get("$base/sleep?$q", t).optJSONArray("data")?.let { a ->
                val best = mutableMapOf<String, JSONObject>(); val seenDays = mutableSetOf<String>()
                for (i in 0 until a.length()) { val o = a.getJSONObject(i); val d = o.getString("day")
                    // Tagsüber erkannte Schlafpause (auch unbestätigt): automatisch übernehmen
                    try {
                        val zone = java.time.ZoneId.systemDefault()
                        val bs = java.time.OffsetDateTime.parse(o.getString("bedtime_start")).atZoneSameInstant(zone)
                        val be = java.time.OffsetDateTime.parse(o.getString("bedtime_end")).atZoneSameInstant(zone)
                        val min = o.optInt("total_sleep_duration", 0) / 60.0
                        if (o.optString("type") != "deleted" && o.optString("type") != "long_sleep" && bs.hour in 9..20 && min in 15.0..240.0 && bs.toLocalDate() == be.toLocalDate())
                            napsFound.getOrPut((if (be.hour >= 18) be.toLocalDate().plusDays(1) else be.toLocalDate()).toString()) { mutableListOf() } += Triple("%d:%02d–%d:%02d".format(bs.hour, bs.minute, be.hour, be.minute), min, bs.toEpochSecond())
                    } catch (_: Exception) { }
                    // Als Nacht zählt nur der Hauptschlaf: nie ein gelöschter Eintrag, eine Ruhepause oder ein kurzer Tagschlaf
                    seenDays += d
                    val ty = o.optString("type"); val long = o.optInt("total_sleep_duration") >= 180 * 60
                    if (ty == "deleted" || ty == "rest" || (ty != "long_sleep" && !long)) continue
                    val cur = best[d]
                    if (cur == null || o.optInt("total_sleep_duration") > cur.optInt("total_sleep_duration")) best[d] = o }
                // nur Tagschlaf an dem Tag: ein früher fälschlich als Nacht gespeicherter Wert wird entfernt
                (seenDays - best.keys).forEach { d -> add(d) { it.copy(oHrv = null, oRhr = null, oResp = null, oSleepMin = null, oDeepMin = null, oRemMin = null, oAwakeMin = null, oLatencyMin = null, oInBedMin = null) } }
                best.forEach { (d, o) ->
                    fun n(k: String) = if (o.isNull(k)) null else o.optDouble(k).takeIf { !it.isNaN() }
                    add(d) { it.copy(
                        oHrv = n("average_hrv"), oRhr = n("lowest_heart_rate"), oResp = n("average_breath"),
                        oSleepMin = n("total_sleep_duration")?.div(60), oDeepMin = n("deep_sleep_duration")?.div(60),
                        oRemMin = n("rem_sleep_duration")?.div(60), oAwakeMin = n("awake_time")?.div(60),
                        oLatencyMin = n("latency")?.div(60), oInBedMin = n("time_in_bed")?.div(60),
                    ) }
                }
            }
            napsFound.forEach { (k, l) -> val u = l.distinctBy { it.third }.sortedBy { it.third }
                add(k) { it.copy(oNapText = u.joinToString(", ") { x -> x.first }, oNapMin = u.sumOf { x -> x.second }) } }
            // Weitere Tageswerte – jeder Abruf einzeln, damit ein fehlender Bereich die anderen nicht blockiert
            fun opt(path: String, each: (JSONObject) -> Unit) {
                try { get("$base/$path?$q", t).optJSONArray("data")?.let { a -> for (i in 0 until a.length()) each(a.getJSONObject(i)) } } catch (_: Exception) { }
            }
            fun JSONObject.num(k: String) = if (isNull(k)) null else optDouble(k).takeIf { !it.isNaN() }
            // Stress und Erholung tagsüber (Sekunden)
            opt("daily_stress") { o -> val sh = o.num("stress_high"); val rh = o.num("recovery_high")
                add(o.getString("day")) { it.copy(oStressMin = sh?.div(60), oRecMin = rh?.div(60)) } }   // nur zum Vergleich
            // Resilienz-Stufe
            opt("daily_resilience") { o -> val lv = when (o.optString("level")) { "limited" -> 0; "adequate" -> 1; "solid" -> 2; "strong" -> 3; "exceptional" -> 4; else -> null }
                add(o.getString("day")) { it.copy(oResilience = lv) } }
            // Sauerstoff und Atemaussetzer
            opt("daily_spo2") { o -> val sp = o.optJSONObject("spo2_percentage")?.num("average"); val b = o.num("breathing_disturbance_index")
                add(o.getString("day")) { it.copy(oSpo2 = sp, bdi = b) } }
            // Kardiovaskuläres Alter und VO2max
            opt("daily_cardiovascular_age") { o -> val v = o.num("vascular_age"); add(o.getString("day")) { it.copy(oVascAge = v) } }
            opt("vO2_max") { o -> val v = o.num("vo2_max"); add(o.getString("day")) { it.copy(oVo2 = v) } }
            // Von Oura automatisch erkannte Aktivitäten → zum Bestätigen auf der Startseite
            val found = mutableListOf<Detected>()
            opt("workout") { o ->
                if (o.optString("source") == "manual") return@opt
                val st = try { java.time.OffsetDateTime.parse(o.getString("start_datetime")).toInstant().toEpochMilli() } catch (_: Exception) { return@opt }
                val en = try { java.time.OffsetDateTime.parse(o.getString("end_datetime")).toInstant().toEpochMilli() } catch (_: Exception) { return@opt }
                val sport = when (o.optString("activity").lowercase()) { "walking" -> "Gehen"; "running" -> "Laufen"; "cycling" -> "Radfahren"; "hiking" -> "Wandern"
                    "strength_training", "weight_lifting" -> "Krafttraining"; "swimming" -> "Schwimmen"; "dancing" -> "Tanzen"; "yoga" -> "Yoga"; else -> o.optString("activity").replace('_', ' ').replaceFirstChar { it.uppercase() } }
                found += Detected("oura-" + o.optString("id"), sport, st, (en - st) / 60000.0, o.num("calories"))
            }
            // In Oura gesetzte Tags ins Tagebuch übernehmen (Alkohol, Koffein, spätes Essen …)
            val ouraTags = mutableMapOf<String, MutableSet<String>>(); val tagIds = mutableListOf<String>()
            opt("enhanced_tag") { o ->
                val code = (o.optString("tag_type_code") + " " + o.optString("custom_name")).lowercase()
                val hour = try { java.time.OffsetDateTime.parse(o.getString("start_time")).atZoneSameInstant(java.time.ZoneId.systemDefault()).hour } catch (_: Exception) { null }
                fun word(vararg w: String) = w.any { Regex("(^|[^a-zäöü])$it([^a-zäöü]|$)").containsMatchIn(code) }
                val h = when { "alcohol" in code || "alkohol" in code -> "Alkohol"; "caffeine" in code || "coffee" in code || "kaffee" in code -> if (hour == null || hour >= 14) "Koffein nach 14 Uhr" else null   // der Kaffee am Morgen zählt nicht
                    "late_meal" in code || "late meal" in code || ("meal" in code && (hour ?: 0) >= 20) -> "Spät gegessen"; "sauna" in code -> "Sauna"; "meditation" in code -> "Meditation"
                    "travel" in code -> "Reise"; word("sick", "ill", "illness", "sickness", "krank", "generic_sick") -> "Krank"; "screen" in code -> "Bildschirm im Bett"; "stress" in code -> "Stress bei der Arbeit"; else -> null }
                // jeder Tag wird nur einmal übernommen – sonst käme ein hier entfernter Eintrag bei jedem Abgleich zurück
                val tid = "tag-" + o.optString("id"); val day = o.optString("start_day").let { if (hour != null && hour < 4 && it.length == 10) dateMinus(it, 1) else it }
                if (h != null && tid !in store.value.detectedDone) { ouraTags.getOrPut(day) { mutableSetOf() } += h; tagIds += tid }
            }
            // Wach in der Nacht? Der Ring kennzeichnet jeden Pulswert mit „wach“ oder „Schlaf“. Damit erkennt die App eine
            // durchgemachte Nacht auch dann, wenn du die Uhr nicht trägst.
            for (n in 0L..1L) try {
                val day = LocalDate.now().minusDays(n); val zone = java.time.ZoneId.systemDefault()
                if (n == 0L && java.time.LocalTime.now().hour < 6) continue
                val a = day.atTime(1, 0).atZone(zone).toOffsetDateTime(); val b = day.atTime(6, 0).atZone(zone).toOffsetDateTime()
                val arr = get("$base/heartrate?start_datetime=${enc(a.toString())}&end_datetime=${enc(b.toString())}", t).optJSONArray("data") ?: continue
                val perHour = IntArray(24)
                for (i in 0 until arr.length()) { val o = arr.getJSONObject(i)
                    if (o.optString("source") in setOf("awake", "workout", "session", "live"))
                        try { perHour[java.time.OffsetDateTime.parse(o.getString("timestamp")).atZoneSameInstant(zone).hour]++ } catch (_: Exception) { } }
                val hrs = (1..5).count { perHour[it] >= 3 }
                add(day.toString()) { it.copy(oAwakeNightH = hrs) }
            } catch (_: Exception) { }
            // Ouras Aktivitätswert
            opt("daily_activity") { o -> val sc = o.optInt("score", -1).takeIf { it >= 0 }; val ak = o.num("active_calories")
                // höchster Wert zählt: liegt Oura über Uhr/Ring aus Health Connect, gilt Ouras Wert
                add(o.getString("day")) { it.copy(oActivity = sc, oActiveKcal = ak, activeKcal = listOfNotNull(it.activeKcal, ak).maxOrNull()) } }
            // Ideale Schlafenszeit (Sekunden relativ zu Mitternacht, vor Mitternacht negativ)
            opt("sleep_time") { o -> o.optJSONObject("optimal_bedtime")?.let { b ->
                fun h(k: String) = if (b.isNull(k)) null else (b.optDouble(k) / 3600).let { x -> if (x < 0) x + 24 else x }
                val f = h("start_offset"); val e = h("end_offset")
                add(o.getString("day")) { it.copy(oBedFrom = f, oBedTo = e) } } }
            store.update { d ->
                val days = d.days.toMutableMap()
                upd.forEach { (k, f) -> days[k] = f(days[k] ?: Day(k)) }
                // erkannte Aktivitäten: nur neue, nicht schon erledigte und nicht schon als Training vorhandene
                // Vom Ring erkannte Aktivitäten zählen sofort – ohne Bestätigung. Verworfene (✕) kommen nicht wieder;
                // dieselbe Aktivität von der Uhr hat Vorrang (keine Doppelzählung).
                val auto = (d.detected + found).distinctBy { it.id }.filter { x -> x.id !in d.detectedDone && d.workouts.none { w -> w.id == x.id } }
                    .map { x -> Workout(x.id, x.sport, x.start, x.durationMin, kcal = x.kcal, source = "Oura (erkannt)") }
                val workouts = if (auto.isEmpty()) d.workouts else WorkoutMerge.dedupe(d.workouts + auto)
                val det = emptyList<Detected>()
                val journal = d.journal.toMutableMap()
                ouraTags.forEach { (k, hs) -> journal[k] = (journal[k].orEmpty() + hs).distinct() }
                d.copy(days = days, detected = det, workouts = workouts, detectedDone = (d.detectedDone + auto.map { it.id } + tagIds).distinct().takeLast(600), journal = journal, settings = d.settings.copy(ouraSyncedAt = System.currentTimeMillis(), ouraError = ""))
            }
            null
        } catch (e: Exception) {
            store.update { d -> d.copy(settings = d.settings.copy(ouraError = e.message ?: "unbekannter Fehler")) }
            "Oura: ${e.message}"
        }
    }
}

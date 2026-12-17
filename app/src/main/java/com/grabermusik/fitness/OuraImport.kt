package com.grabermusik.fitness

import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.util.zip.ZipInputStream

/**
 * Liest den Oura-Datenexport (Membership Hub › Export data) ohne Entwicklerkonto.
 * Nimmt die ZIP-Datei oder einzelne CSV-/JSON-Dateien daraus. Spaltennamen wie in Ouras Export:
 * day, score, temperature_deviation, total_sleep_duration, average_hrv, lowest_heart_rate, average_breath …
 */
object OuraImport {
    data class Result(val days: Int, val files: Int)

    fun import(ctx: Context, uri: Uri, store: Store): Result {
        val files = mutableMapOf<String, String>()
        val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return Result(0, 0)
        val isZip = bytes.size > 4 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
        if (isZip) {
            ZipInputStream(bytes.inputStream()).use { z ->
                var e = z.nextEntry
                while (e != null) {
                    val n = e.name.lowercase()
                    if (!e.isDirectory && (n.endsWith(".csv") || n.endsWith(".json"))) files[n.substringAfterLast('/')] = z.readBytes().toString(Charsets.UTF_8)
                    e = z.nextEntry
                }
            }
        } else {
            val name = uri.lastPathSegment?.substringAfterLast('/')?.lowercase() ?: "datei.csv"
            files[name] = bytes.toString(Charsets.UTF_8)
        }

        val upd = mutableMapOf<String, (Day) -> Day>()
        fun add(day: String, f: (Day) -> Day) { val prev = upd[day]; upd[day] = if (prev == null) f else { d -> f(prev(d)) } }
        val longest = mutableMapOf<String, Map<String, String>>()

        files.forEach { (name, text) ->
            val rows = if (name.endsWith(".json")) json(text) else csv(text)
            val key = name.replace("_", "").replace("-", "")
            rows.forEach { r ->
                val day = (r["day"] ?: r["date"] ?: r["summary_date"])?.take(10) ?: return@forEach
                if (!Regex("\\d{4}-\\d{2}-\\d{2}").matches(day)) return@forEach
                fun n(k: String) = r[k]?.replace(',', '.')?.toDoubleOrNull()
                when {
                    r.containsKey("total_sleep_duration") -> {
                        // nur der Hauptschlaf zählt, Nickerchen nicht
                        if (r["type"]?.let { it == "long_sleep" || it.isBlank() } != false) {
                            val cur = longest[day]
                            if (cur == null || (n("total_sleep_duration") ?: 0.0) > (cur["total_sleep_duration"]?.toDoubleOrNull() ?: 0.0)) longest[day] = r
                        }
                    }
                    key.contains("readiness") && r.containsKey("score") -> add(day) { it.copy(ouraReadiness = n("score")?.toInt(), tempDev = n("temperature_deviation") ?: it.tempDev, tempDevOura = n("temperature_deviation") ?: it.tempDevOura) }
                    key.contains("sleep") && r.containsKey("score") -> add(day) { it.copy(ouraSleep = n("score")?.toInt()) }
                    r.containsKey("temperature_deviation") -> add(day) { it.copy(tempDev = n("temperature_deviation"), tempDevOura = n("temperature_deviation")) }
                }
            }
        }
        longest.forEach { (day, r) ->
            fun n(k: String) = r[k]?.replace(',', '.')?.toDoubleOrNull()
            add(day) { it.copy(
                oHrv = n("average_hrv"), oRhr = n("lowest_heart_rate"), oResp = n("average_breath"),
                oSleepMin = n("total_sleep_duration")?.div(60), oDeepMin = n("deep_sleep_duration")?.div(60),
                oRemMin = n("rem_sleep_duration")?.div(60), oAwakeMin = n("awake_time")?.div(60),
                oLatencyMin = n("latency")?.div(60), oInBedMin = n("time_in_bed")?.div(60),
            ) }
        }
        store.update { d ->
            val days = d.days.toMutableMap()
            upd.forEach { (k, f) -> days[k] = f(days[k] ?: Day(k)) }
            Calibrate.fit(Scores.recomputeAll(d.copy(days = days, settings = d.settings.copy(ouraImported = System.currentTimeMillis()))))
        }
        return Result(upd.size, files.size)
    }

    private fun json(text: String): List<Map<String, String>> {
        val t = text.trim()
        val arr = when {
            t.startsWith("[") -> JSONArray(t)
            t.startsWith("{") -> JSONObject(t).let { o -> o.optJSONArray("data") ?: o.keys().asSequence().mapNotNull { o.optJSONArray(it) }.firstOrNull() ?: JSONArray().put(o) }
            else -> return emptyList()
        }
        return (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { o -> o.keys().asSequence().associateWith { k -> if (o.isNull(k)) "" else o.get(k).toString() } } }
    }

    /** CSV mit Komma oder Semikolon, Felder dürfen in Anführungszeichen stehen (auch JSON darin). */
    private fun csv(text: String): List<Map<String, String>> {
        val lines = parse(text)
        if (lines.size < 2) return emptyList()
        val head = lines[0].map { it.trim().trimStart('\uFEFF').lowercase() }
        return lines.drop(1).filter { it.size > 1 }.map { row -> head.indices.associate { head[it] to (row.getOrNull(it) ?: "").trim() } }
    }

    private fun parse(text: String): List<List<String>> {
        val first = text.lineSequence().firstOrNull().orEmpty()
        val sep = if (first.count { it == ';' } > first.count { it == ',' }) ';' else ','
        val out = mutableListOf<List<String>>(); var row = mutableListOf<String>(); val sb = StringBuilder(); var q = false; var i = 0
        while (i < text.length) {
            val c = text[i]
            when {
                q && c == '"' && i + 1 < text.length && text[i + 1] == '"' -> { sb.append('"'); i++ }
                c == '"' -> q = !q
                !q && c == sep -> { row.add(sb.toString()); sb.clear() }
                !q && (c == '\n' || c == '\r') -> { if (c == '\r' && i + 1 < text.length && text[i + 1] == '\n') i++; row.add(sb.toString()); sb.clear(); out.add(row); row = mutableListOf() }
                else -> sb.append(c)
            }
            i++
        }
        if (sb.isNotEmpty() || row.isNotEmpty()) { row.add(sb.toString()); out.add(row) }
        return out
    }
}

package com.grabermusik.fitness.faces

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.wear.watchfacepush.WatchFacePushManagerFactory
import com.android.developers.androidify.watchface.creator.PackPackage
import com.google.android.wearable.watchface.validator.client.DwfValidatorFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable data class FaceSlot(val id: Int, val label: String, val prov: String)
@Serializable data class FaceDef(val id: String, val title: String, val fonts: Boolean, val bg: Int, val slots: List<FaceSlot>)
@Serializable data class FaceCatalog(val faces: List<FaceDef>, val accents: List<String>, val accentColors: List<String>, val backgrounds: List<String>, val bgColors: List<String>, val fonts: List<String>)
/** Deine Einstellungen je Zifferblatt; bg = -1 heißt: Vorgabe des Designs. */
@Serializable data class FaceConfig(val accent: Int = 0, val bg: Int = -1, val font: Int = 0, val slots: Map<String, String> = emptyMap())

/** Alle Zifferblätter in dieser App: anpassen, als Paket bauen und über Watch Face Push auf die Uhr legen. */
object Faces {
    private val J = Json { ignoreUnknownKeys = true }
    const val PERMISSION_SET_ACTIVE = "com.google.wear.permission.SET_PUSHED_WATCH_FACE_AS_ACTIVE"
    /** Werte, die in jedes Feld gelegt werden können */
    val PROVIDERS = listOf(
        "FormComplication" to "Tagesform", "EnergyComplication" to "Energie", "StrainComplication" to "Belastung", "StepsComplication" to "Schritte",
        "NowComplication" to "Jetzt wichtig", "SleepComplication" to "Schlafwert", "SleepTimeComplication" to "Schlafzeit", "StressComplication" to "Stress",
        "RestHrComplication" to "Ruhepuls", "HrvComplication" to "HRV", "KcalComplication" to "Kalorien", "ActiveComplication" to "Aktive Minuten", "ActivityComplication" to "Aktivität", "PulseComplication" to "Puls",
        "DistComplication" to "Kilometer", "WeightComplication" to "Gewicht")
    fun providerName(cls: String) = PROVIDERS.firstOrNull { it.first == cls }?.second ?: cls

    private var cat: FaceCatalog? = null
    fun catalog(c: Context): FaceCatalog = cat ?: J.decodeFromString(FaceCatalog.serializer(), c.assets.open("faces/faces.json").bufferedReader().readText()).also { cat = it }
    private fun prefs(c: Context) = c.getSharedPreferences("zifferblatt", Context.MODE_PRIVATE)
    fun config(c: Context, id: String): FaceConfig = try { prefs(c).getString(id, null)?.let { J.decodeFromString(FaceConfig.serializer(), it) } ?: FaceConfig() } catch (_: Exception) { FaceConfig() }
    fun save(c: Context, id: String, cfg: FaceConfig) = prefs(c).edit().putString(id, J.encodeToString(FaceConfig.serializer(), cfg)).apply()
    fun active(c: Context): String? = prefs(c).getString("_aktiv", null)
    fun supported() = Build.VERSION.SDK_INT >= 36
    fun canSetActive(c: Context) = c.checkSelfPermission(PERMISSION_SET_ACTIVE) == PackageManager.PERMISSION_GRANTED

    /** Das Watch-Face-Format-Dokument mit deinen Einstellungen als Vorgabe. */
    fun xml(c: Context, f: FaceDef, cfg: FaceConfig, systemFonts: Boolean): String {
        var x = c.assets.open("faces/${f.id}.xml").bufferedReader().readText()
        x = x.replace("id=\"akzent\" displayName=\"akzent\" defaultValue=\"0\"", "id=\"akzent\" displayName=\"akzent\" defaultValue=\"${cfg.accent}\"")
        if (cfg.bg >= 0) x = x.replace("id=\"hintergrund\" displayName=\"hintergrund\" defaultValue=\"${f.bg}\"", "id=\"hintergrund\" displayName=\"hintergrund\" defaultValue=\"${cfg.bg}\"")
        x = x.replace("id=\"schrift\" displayName=\"schrift\" defaultValue=\"0\"", "id=\"schrift\" displayName=\"schrift\" defaultValue=\"${cfg.font}\"")
        cfg.slots.forEach { (id, prov) ->
            if (PROVIDERS.any { it.first == prov })
                x = Regex("(<ComplicationSlot slotId=\"$id\"[^>]*>\\s*<DefaultProviderPolicy[^>]*primaryProvider=\"[^\"]*\\.)\\w+(\")").replace(x) { it.groupValues[1] + prov + it.groupValues[2] }
        }
        if (systemFonts) x = Regex("family=\"((?:outfit|rajdhani|bebas|orbitron|playfair)\\w*)\"").replace(x) { m ->
            val n = m.groupValues[1]
            "family=\"SYNC_TO_DEVICE\" weight=\"" + (if (n.endsWith("light")) "LIGHT" else if (n.endsWith("medium") || n.endsWith("regular")) "NORMAL" else "BOLD") + "\""
        }
        return x
    }

    private fun manifest(pkg: String, version: Int) = """<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="$pkg"
    android:versionCode="$version"
    android:versionName="1.0">
  <uses-feature android:name="android.hardware.type.watch" />
  <uses-sdk android:minSdkVersion="33" />
  <application
      android:label="Fitness Coach"
      android:hasCode="false">
    <meta-data
        android:name="com.google.android.wearable.standalone"
        android:value="true" />
    <property
        android:name="com.google.wear.watchface.format.version"
        android:value="2" />
  </application>
</manifest>
"""
    private const val INFO = "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<WatchFaceInfo>\n  <Preview value=\"@drawable/preview\" />\n  <Editable value=\"true\" />\n</WatchFaceInfo>\n"

    sealed interface Result {
        data class Done(val active: Boolean, val note: String?) : Result
        data class Failed(val step: String, val detail: String) : Result
    }

    /** Baut das Paket auf der Uhr und übergibt es dem System. Klappt es mit den eigenen Schriften nicht, folgt ein zweiter Versuch mit der Schrift der Uhr. */
    suspend fun install(c: Context, f: FaceDef, cfg: FaceConfig, onStep: (String) -> Unit): Result {
        if (!supported()) return Result.Failed("Start", "Dafür braucht die Uhr Wear OS 6.")
        val first = attempt(c, f, cfg, false, onStep)
        if (first is Result.Done) return first
        val second = attempt(c, f, cfg, true, onStep)
        return if (second is Result.Done) second.copy(note = "Mit der Schrift der Uhr, die eigenen Schriften ließen sich nicht einbauen.") else first
    }

    private fun buildApk(c: Context, f: FaceDef, doc: String): File {
        val pack = PackPackage(manifest(c.packageName + ".watchfacepush.coach", (System.currentTimeMillis() / 1000L).toInt()))
        pack.resources.add(PackPackage.Resource.fromStringContents("raw", "watchface.xml", doc))
        pack.resources.add(PackPackage.Resource.fromStringContents("xml", "watch_face_info.xml", INFO))
        pack.resources.add(PackPackage.Resource.fromStringContents("values", "strings.xml", c.assets.open("faces/strings.xml").bufferedReader().readText()))
        pack.resources.add(PackPackage.Resource.fromByteArrayContents("drawable", "preview.png", c.assets.open("faces/${f.id}.png").readBytes()))
        Regex("resource=\"(hand_\\w+)\"").findAll(doc).map { it.groupValues[1] }.distinct().forEach {
            pack.resources.add(PackPackage.Resource.fromByteArrayContents("drawable", "$it.png", c.assets.open("faces/img/$it.png").readBytes()))
        }
        Regex("family=\"((?:outfit|rajdhani|bebas|orbitron|playfair)\\w*)\"").findAll(doc).map { it.groupValues[1] }.distinct().forEach {
            pack.resources.add(PackPackage.Resource.fromByteArrayContents("font", "$it.ttf", c.assets.open("faces/font/$it.ttf").readBytes()))
        }
        val apk = File(c.cacheDir, "zifferblatt.apk")
        apk.writeBytes(signApk(pack.compileApk()))
        return apk
    }

    /** Scheitert die Prüfung, wird das Zifferblatt ohne je ein Teil geprüft – so zeigt sich, welches Teil die Uhr ablehnt. */
    private fun diagnose(c: Context, f: FaceDef, doc: String): String = try {
        val names = Regex("<string name=\"(\\w+)\">(.*?)</string>").findAll(c.assets.open("faces/strings.xml").bufferedReader().readText()).associate { it.groupValues[1] to it.groupValues[2] }
        val parts = Regex("(?s)\n    <ComplicationSlot slotId=\"\\d+\" displayName=\"(\\w+)\".*?</ComplicationSlot>").findAll(doc).map { (names[it.groupValues[1]] ?: it.groupValues[1]) to it.value }.toList() +
            Regex("(?s)\n    <PartDraw [^\n]*</PartDraw>|\n    <PartDraw .*?\n    </PartDraw>").findAll(doc).mapIndexed { i, m -> "Grafik ${i + 1}" to m.value }.toList()
        val ok = parts.filter { (_, part) ->
            runCatching { DwfValidatorFactory.create().validate(buildApk(c, f, doc.replace(part, "")), c.packageName).failures().isEmpty() }.getOrDefault(false)
        }.map { it.first }
        if (ok.isEmpty()) " · Fehlersuche: kein einzelnes Teil schuld" else " · Fehlersuche: ohne ${ok.joinToString(", ")} klappt die Prüfung"
    } catch (t: Throwable) { " · Fehlersuche nicht möglich: ${t.message}" }

    private suspend fun attempt(c: Context, f: FaceDef, cfg: FaceConfig, systemFonts: Boolean, onStep: (String) -> Unit): Result = withContext(Dispatchers.Default) {
        var step = "Paket bauen"
        try {
            onStep(step)
            val doc = xml(c, f, cfg, systemFonts)
            val apk = buildApk(c, f, doc)

            step = "Prüfen"; onStep(step)
            val validation = DwfValidatorFactory.create().validate(apk, c.packageName)
            if (validation.failures().isNotEmpty()) {
                val msg = validation.failures().joinToString("; ") { it.name() + ": " + it.failureMessage() }
                onStep("Fehlersuche")
                return@withContext Result.Failed(step, msg + diagnose(c, f, doc))
            }
            val token = validation.validationToken()

            step = "Installieren"; onStep(step)
            val manager = WatchFacePushManagerFactory.createWatchFacePushManager(c)
            val listed = manager.listWatchFaces()
            val details = ParcelFileDescriptor.open(apk, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                val existing = listed.installedWatchFaceDetails.firstOrNull()
                if (existing == null && listed.remainingSlotCount > 0) manager.addWatchFace(fd, token)
                else if (existing != null) manager.updateWatchFace(existing.slotId, fd, token)
                else throw IllegalStateException("Kein freier Zifferblatt-Platz auf der Uhr")
            }
            var active = runCatching { manager.isWatchFaceActive(details.packageName) }.getOrDefault(false)
            if (!active && canSetActive(c)) { step = "Aktivieren"; onStep(step); active = runCatching { manager.setWatchFaceAsActive(details.slotId) }.isSuccess }
            prefs(c).edit().putString("_aktiv", f.id).apply()
            Result.Done(active, null)
        } catch (t: Throwable) {
            Result.Failed(step, t.javaClass.simpleName + ": " + (t.message ?: "ohne Meldung"))
        }
    }
}

package com.grabermusik.fitness

import android.app.PendingIntent
import android.content.Intent
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.protolayout.material.CircularProgressIndicator
import androidx.wear.protolayout.material.ProgressIndicatorColors
import androidx.wear.protolayout.material.Text
import androidx.wear.protolayout.material.Typography
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.data.*
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlin.math.roundToInt

private const val GREY = 0xFF9BA5A0.toInt()
private const val TRACK = 0xFF1E2421.toInt()

abstract class BaseTile : TileService() {
    abstract fun content(s: WatchState): Pair<Float, List<Pair<String, Int>>>  // Fortschritt, Textzeilen mit Typografie

    override fun onTileRequest(req: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> {
        val s = Link.load(this)
        val acc = s.accent.toInt()
        val (prog, lines) = content(s)
        val col = LayoutElementBuilders.Column.Builder().setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
        lines.forEachIndexed { i, (t, typo) ->
            col.addContent(Text.Builder(this, t).setTypography(typo).setColor(argb(if (i == 1) 0xFFFFFFFF.toInt() else if (i == 0) acc else GREY)).build())
        }
        val open = ModifiersBuilders.Clickable.Builder().setId("open").setOnClick(
            ActionBuilders.LaunchAction.Builder().setAndroidActivity(ActionBuilders.AndroidActivity.Builder().setPackageName(packageName).setClassName(WearActivity::class.java.name).build()).build()).build()
        val root = LayoutElementBuilders.Box.Builder().setWidth(expand()).setHeight(expand())
            .setModifiers(ModifiersBuilders.Modifiers.Builder().setClickable(open).build())
            .addContent(CircularProgressIndicator.Builder().setProgress(prog.coerceIn(0f, 1f)).setStrokeWidth(dp(8f))
                .setCircularProgressIndicatorColors(ProgressIndicatorColors(acc, TRACK)).build())
            .addContent(col.build()).build()
        val tile = TileBuilders.Tile.Builder().setResourcesVersion("1").setFreshnessIntervalMillis(30 * 60 * 1000L)
            .setTileTimeline(TimelineBuilders.Timeline.fromLayoutElement(root)).build()
        return Futures.immediateFuture(tile)
    }

    override fun onTileResourcesRequest(req: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> =
        Futures.immediateFuture(ResourceBuilders.Resources.Builder().setVersion("1").build())
}

class FormTile : BaseTile() {
    override fun content(s: WatchState) = ((s.form ?: 0) / 100f) to listOf(
        "Tagesform" to Typography.TYPOGRAPHY_CAPTION1,
        (s.form?.toString() ?: "–") to Typography.TYPOGRAPHY_DISPLAY1,
        "Schlaf ${s.sleepScore ?: "–"} · Energie ${s.energy ?: "–"}" to Typography.TYPOGRAPHY_CAPTION2,
        (s.bedtime?.let { "Ins Bett ab $it" } ?: "Belastung ${s.strain?.let { String.format(java.util.Locale.GERMANY, "%.1f", it) } ?: "–"}") to Typography.TYPOGRAPHY_CAPTION2,
    )
}

class GoalsTile : BaseTile() {
    override fun content(s: WatchState) = (s.steps / s.stepsGoal).toFloat() to listOf(
        "Tagesziele" to Typography.TYPOGRAPHY_CAPTION1,
        java.text.NumberFormat.getIntegerInstance(java.util.Locale.GERMANY).format(s.steps) to Typography.TYPOGRAPHY_DISPLAY2,
        "von ${java.text.NumberFormat.getIntegerInstance(java.util.Locale.GERMANY).format(s.stepsGoal.roundToInt())} Schritten" to Typography.TYPOGRAPHY_CAPTION2,
        "${s.kcal.roundToInt()} kcal · ${s.activeMin.roundToInt()} min" to Typography.TYPOGRAPHY_CAPTION2,
    )
}

/** Zifferblatt-Anzeigen: Wert, Bereich und Kurztext. */
abstract class BaseComplication : SuspendingComplicationDataSourceService() {
    abstract val title: String
    abstract val max: Float
    abstract fun value(s: WatchState): Float?
    open fun text(v: Float) = v.roundToInt().toString()
    /** Obergrenze, falls sie vom Tagesziel abhängt */
    open fun range(s: WatchState): Float = max
    private var top = 0f

    /** Seite der Uhr-App, die beim Antippen aufgeht */
    open val page: String = "form"
    private fun tap() = openPage(this, page)
    private fun build(type: ComplicationType, v: Float?): ComplicationData? {
        val txt = PlainComplicationText.Builder(v?.let { text(it) } ?: "–").build()
        val ttl = PlainComplicationText.Builder(title).build()
        val desc = PlainComplicationText.Builder("$title ${v?.let { text(it) } ?: "–"}").build()
        return when (type) {
            ComplicationType.RANGED_VALUE -> RangedValueComplicationData.Builder((v ?: 0f).coerceIn(0f, top.takeIf { it > 0f } ?: max), 0f, top.takeIf { it > 0f } ?: max, desc).setText(txt).setTitle(ttl).setTapAction(tap()).build()
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(txt, desc).setTitle(ttl).setTapAction(tap()).build()
            ComplicationType.LONG_TEXT -> {
                // Zifferblätter zeigen im langen Feld teils nur die Überschrift – darum steht der Wert schon dort
                val goal = top.takeIf { it > 0f && it != max }
                val head = "$title ${v?.let { text(it) } ?: "–"}" + (goal?.let { " von ${text(it)}" } ?: "")
                val sub = when {
                    v == null -> "Noch kein Wert"
                    goal != null && v < goal -> "Noch ${text(goal - v)} bis zum Ziel"
                    goal != null -> "Tagesziel erreicht"
                    else -> "Stand " + java.time.LocalTime.now().let { "%d:%02d".format(it.hour, it.minute) }
                }
                LongTextComplicationData.Builder(PlainComplicationText.Builder(sub).build(), desc).setTitle(PlainComplicationText.Builder(head).build()).setTapAction(tap()).build()
            }
            else -> null
        }
    }
    override fun getPreviewData(type: ComplicationType): ComplicationData? = build(type, max * 0.8f)
    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? { val s = Link.load(this); top = range(s); return build(request.complicationType, value(s)) }
}

class FormComplication : BaseComplication() { override val page = "info:form"; override val title = "Form"; override val max = 100f; override fun value(s: WatchState) = s.form?.toFloat() }
class EnergyComplication : BaseComplication() { override val page = "info:energie"; override val title = "Energie"; override val max = 100f; override fun value(s: WatchState) = s.energy?.toFloat() }
class StrainComplication : BaseComplication() { override val page = "info:belastung";
    override val title = "Belastung"; override val max = 21f
    override fun value(s: WatchState) = s.strain?.toFloat()
    override fun text(v: Float) = String.format(java.util.Locale.GERMANY, "%.1f", v)
}
class StepsComplication : BaseComplication() { override val page = "info:schritte";
    override val title = "Schritte"; override val max = 10000f
    override fun range(s: WatchState) = s.stepsGoal.toFloat()
    override fun value(s: WatchState) = s.steps.toFloat()
    override fun text(v: Float) = if (v >= 1000) String.format(java.util.Locale.GERMANY, "%.1fk", v / 1000) else v.roundToInt().toString()
}

/** Coach-Zeile fürs Zifferblatt: zeigt, was der Coach gerade sagt. */
class CoachComplication : SuspendingComplicationDataSourceService() {
    private fun tap() = openPage(this, "summary")
    private fun build(type: ComplicationType, title: String, text: String): ComplicationData? {
        val desc = PlainComplicationText.Builder("Coach: $title. $text").build()
        return when (type) {
            ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(PlainComplicationText.Builder(text).build(), desc).setTitle(PlainComplicationText.Builder(title).build()).setTapAction(tap()).build()
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(PlainComplicationText.Builder(title.take(7)).build(), desc).setTitle(PlainComplicationText.Builder("Coach").build()).setTapAction(tap()).build()
            else -> null
        }
    }
    override fun getPreviewData(type: ComplicationType): ComplicationData? = build(type, "Guter Tag fürs Training", "Tagesform 84. Belastungsziel 10–14.")
    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        val s = Link.load(this)
        return build(request.complicationType, s.coachTitle ?: "Coach", s.coachText ?: "Öffne die App am Handy, damit ich deine Werte bekomme.")
    }
}

/** „Jetzt wichtig“: wählt je nach Tageszeit und Lage selbst den Wert, der gerade zählt. */
class NowComplication : SuspendingComplicationDataSourceService() {
    private var target = "ziele"
    private fun tap() = openPage(this, target)
    private fun k(v: Double) = if (v >= 1000) String.format(java.util.Locale.GERMANY, "%.1fk", v / 1000) else v.roundToInt().toString()
    /** Titel, Text, Anteil 0..1 */
    fun pick(s: WatchState): Triple<String, String, Float> {
        val h = java.time.LocalTime.now().hour
        val stress = s.stressMin ?: 0.0
        val left = s.stepsGoal - s.steps
        return when {
            h < 10 && s.sleepScore != null -> Triple("Schlaf", s.sleepScore.toString(), s.sleepScore / 100f)
            h >= 21 && s.bedtime != null -> Triple("Ins Bett", s.bedtime, 1f)
            stress > 90 && stress > (s.recMin ?: 0.0) -> Triple("Stress", "${stress.roundToInt()}m", (stress / 180).toFloat())
            s.strain != null && s.strain > s.strainHigh + 1 -> Triple("Zu viel", String.format(java.util.Locale.GERMANY, "%.1f", s.strain), 1f)
            h >= 15 && s.strain != null && s.strain < s.strainLow && (s.form ?: 0) >= 70 -> Triple("Training", String.format(java.util.Locale.GERMANY, "%.1f", s.strain), (s.strain / s.strainLow).toFloat())
            left > 0 -> Triple("fehlen", k(left), (s.steps / s.stepsGoal).toFloat())
            s.sleepMin < s.sleepGoal - 45 && s.bedtime != null -> Triple("Ins Bett", s.bedtime, 1f)
            else -> Triple("Ziel ✓", k(s.steps.toDouble()), 1f)
        }
    }
    private fun build(type: ComplicationType, p: Triple<String, String, Float>): ComplicationData? {
        val txt = PlainComplicationText.Builder(p.second).build(); val ttl = PlainComplicationText.Builder(p.first).build()
        val desc = PlainComplicationText.Builder("${p.first} ${p.second}").build()
        // Schlafenszeit-Modus: zwei Stunden vorher läuft ein Countdown
        val bed = Link.load(this).bedAt; val now = System.currentTimeMillis()
        if (bed != null && now > bed - 120 * 60_000L && now < bed) {
            val cd = TimeDifferenceComplicationText.Builder(TimeDifferenceStyle.SHORT_DUAL_UNIT, CountDownTimeReference(java.time.Instant.ofEpochMilli(bed))).setMinimumTimeUnit(java.util.concurrent.TimeUnit.MINUTES).build()
            val t2 = PlainComplicationText.Builder("Schlafen").build(); val d2 = PlainComplicationText.Builder("Schlafenszeit").build()
            val fr = (1f - (bed - now) / (120 * 60_000f)).coerceIn(0f, 1f)
            return when (type) {
                ComplicationType.RANGED_VALUE -> RangedValueComplicationData.Builder(fr, 0f, 1f, d2).setText(cd).setTitle(t2).setTapAction(tap()).build()
                ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(cd, d2).setTitle(t2).setTapAction(tap()).build()
                else -> null
            }
        }
        return when (type) {
            ComplicationType.RANGED_VALUE -> RangedValueComplicationData.Builder(p.third.coerceIn(0f, 1f), 0f, 1f, desc).setText(txt).setTitle(ttl).setTapAction(tap()).build()
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(txt, desc).setTitle(ttl).setTapAction(tap()).build()
            else -> null
        }
    }
    override fun getPreviewData(type: ComplicationType): ComplicationData? = build(type, Triple("fehlen", "3,2k", 0.68f))
    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        val pk = pick(Link.load(this))
        target = when (pk.first) { "Schlaf" -> "info:schlaf"; "Ins Bett", "Schlafen" -> "info:plan"; "Stress" -> "info:stress"; "Zu viel", "Training" -> "info:belastung"; else -> "info:schritte" }
        return build(request.complicationType, pk)
    }
}

/** Coach-Taste fürs Zifferblatt: Antippen öffnet die Tageszusammenfassung. */
class AskComplication : SuspendingComplicationDataSourceService() {
    private fun build(type: ComplicationType): ComplicationData? {
        val tap = PendingIntent.getActivity(this, 7, Intent(this, WearActivity::class.java).putExtra("summary", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val desc = PlainComplicationText.Builder("Coach fragen: Zusammenfassung des Tages").build()
        return when (type) {
            ComplicationType.MONOCHROMATIC_IMAGE -> MonochromaticImageComplicationData.Builder(MonochromaticImage.Builder(android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_coach)).build(), desc).setTapAction(tap).build()
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(PlainComplicationText.Builder("Coach").build(), desc).setMonochromaticImage(MonochromaticImage.Builder(android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_coach)).build()).setTapAction(tap).build()
            else -> null
        }
    }
    override fun getPreviewData(type: ComplicationType): ComplicationData? = build(type)
    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? = build(request.complicationType)
}

private fun wrap(t: String, n: Int = 24, max: Int = 3): List<String> {
    val out = mutableListOf<String>(); var cur = ""
    t.split(" ").forEach { w -> if (cur.isEmpty()) cur = w else if (cur.length + 1 + w.length <= n) cur += " $w" else { out += cur; cur = w } }
    if (cur.isNotEmpty()) out += cur
    return if (out.size > max) out.take(max - 1) + (out[max - 1].take(n - 1) + "…") else out
}

class CoachTile : BaseTile() {
    override fun content(s: WatchState) = ((s.form ?: 0) / 100f) to (listOf("Coach" to Typography.TYPOGRAPHY_CAPTION1) +
        wrap(s.coachTitle ?: "Noch keine Werte", 18, 2).map { it to Typography.TYPOGRAPHY_TITLE3 } +
        wrap(s.coachText ?: "", 26, 3).map { it to Typography.TYPOGRAPHY_CAPTION2 })
}

class EnergyTile : BaseTile() {
    override fun content(s: WatchState) = ((s.energy ?: 0) / 100f) to (listOf(
        "Energie-Konto" to Typography.TYPOGRAPHY_CAPTION1,
        (s.energy?.let { "$it %" } ?: "–") to Typography.TYPOGRAPHY_DISPLAY1) +
        wrap(s.energyNote ?: "", 26, 2).map { it to Typography.TYPOGRAPHY_CAPTION2 } +
        listOfNotNull(s.bedtime?.let { "Ins Bett ab $it" to Typography.TYPOGRAPHY_CAPTION2 }))
}

class PlanTile : BaseTile() {
    override fun content(s: WatchState): Pair<Float, List<Pair<String, Int>>> {
        val now = java.time.LocalTime.now().let { it.hour * 60 + it.minute }
        fun min(l: String) = l.substringBefore(' ').split(":").let { (it[0].toIntOrNull() ?: 0) * 60 + (it.getOrNull(1)?.toIntOrNull() ?: 0) }
        val next = s.plan.filter { min(it) >= now - 20 }
        val first = next.firstOrNull()
        return (if (s.plan.isEmpty()) 0f else 1f - next.size / s.plan.size.toFloat()) to (listOf(
            "Dein Tag" to Typography.TYPOGRAPHY_CAPTION1,
            (first?.substringBefore(' ') ?: "✓") to Typography.TYPOGRAPHY_DISPLAY2) +
            wrap(first?.substringAfter(' ') ?: "Für heute alles erledigt", 22, 2).map { it to Typography.TYPOGRAPHY_CAPTION1 } +
            next.drop(1).take(2).map { it.take(26) to Typography.TYPOGRAPHY_CAPTION2 })
    }
}

// Weitere Werte, die auf dem Zifferblatt in jedes Feld gelegt werden können
class SleepComplication : BaseComplication() { override val page = "info:schlaf"; override val title = "Schlaf"; override val max = 100f; override fun value(s: WatchState) = s.sleepScore?.toFloat() }
class SleepTimeComplication : BaseComplication() { override val page = "info:schlaf";
    override val title = "Schlafzeit"; override val max = 480f
    override fun range(s: WatchState) = s.sleepGoal.toFloat()
    override fun value(s: WatchState) = s.sleepMin.toFloat().takeIf { it > 0 }
    override fun text(v: Float) = "${(v / 60).toInt()}:${"%02d".format((v % 60).toInt())}"
}
class StressComplication : BaseComplication() { override val page = "info:stress"; override val title = "Stress"; override val max = 180f; override fun value(s: WatchState) = s.stressMin?.toFloat(); override fun text(v: Float) = "${v.roundToInt()}m" }
class RestHrComplication : BaseComplication() { override val page = "info:ruhepuls"; override val title = "Ruhepuls"; override val max = 100f; override fun value(s: WatchState) = s.restingHr?.toFloat() }
class HrvComplication : BaseComplication() { override val page = "info:hrv"; override val title = "HRV"; override val max = 150f; override fun value(s: WatchState) = s.hrv?.toFloat() }
class KcalComplication : BaseComplication() { override val page = "info:kalorien"; override val title = "Kalorien"; override val max = 650f; override fun range(s: WatchState) = s.kcalGoal.toFloat(); override fun value(s: WatchState) = s.kcal.toFloat() }
class ActiveComplication : BaseComplication() { override val page = "info:aktiv"; override val title = "Aktiv"; override val max = 30f; override fun range(s: WatchState) = s.activeGoal.toFloat(); override fun value(s: WatchState) = s.activeMin.toFloat(); override fun text(v: Float) = "${v.roundToInt()}m" }
class DistComplication : BaseComplication() { override val page = "info:strecke"; override val title = "Kilometer"; override val max = 7f; override fun range(s: WatchState) = s.distGoal.toFloat(); override fun value(s: WatchState) = s.distKm.toFloat(); override fun text(v: Float) = String.format(java.util.Locale.GERMANY, "%.1f", v) }
class ActivityComplication : BaseComplication() { override val page = "info:aktivitaet"; override val title = "Aktivität"; override val max = 100f; override fun value(s: WatchState) = s.activityScore?.toFloat() }
class PulseComplication : BaseComplication() { override val page = "info:puls"; override val title = "Puls"; override val max = 200f; override fun value(s: WatchState) = s.hrNow?.toFloat() }
class WeightComplication : BaseComplication() { override val page = "info:gewicht"; override val title = "Gewicht"; override val max = 150f; override fun value(s: WatchState) = s.weight?.toFloat(); override fun text(v: Float) = String.format(java.util.Locale.GERMANY, "%.1f", v) }

/** Öffnet die Uhr-App direkt auf einer Seite ("seite") oder einem Bildschirm ("bildschirm:atem"). */
fun openPage(c: android.content.Context, target: String): PendingIntent {
    val i = Intent(c, WearActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        .putExtra("screen", target.removePrefix("bildschirm:")).setData(android.net.Uri.parse("fitness://open/$target"))
    return PendingIntent.getActivity(c, 900 + (target.hashCode() and 0x3ff), i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
}


/** Startet die Uhr-App auf einem Bildschirm (z. B. "info:form", "atem") – für antippbare Bereiche in Tiles. */
private fun tileLaunch(c: android.content.Context, id: String, screen: String, page: Boolean = false): ModifiersBuilders.Clickable =
    ModifiersBuilders.Clickable.Builder().setId(id).setOnClick(ActionBuilders.LaunchAction.Builder().setAndroidActivity(
        ActionBuilders.AndroidActivity.Builder().setPackageName(c.packageName).setClassName(WearActivity::class.java.name)
            .addKeyToExtraMapping(if (page) "page" else "screen", ActionBuilders.AndroidStringExtra.Builder().setValue(screen).build()).build()).build()).build()

private fun tileCell(c: android.content.Context, id: String, screen: String, value: String, label: String, acc: Int): LayoutElementBuilders.LayoutElement =
    LayoutElementBuilders.Column.Builder().setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER).setWidth(dp(56f))
        .setModifiers(ModifiersBuilders.Modifiers.Builder().setClickable(tileLaunch(c, id, screen)).build())
        .addContent(Text.Builder(c, value).setTypography(Typography.TYPOGRAPHY_TITLE2).setColor(argb(0xFFFFFFFF.toInt())).build())
        .addContent(Text.Builder(c, label).setTypography(Typography.TYPOGRAPHY_CAPTION3).setColor(argb(acc)).build()).build()

private fun simpleTile(root: LayoutElementBuilders.LayoutElement): ListenableFuture<TileBuilders.Tile> =
    Futures.immediateFuture(TileBuilders.Tile.Builder().setResourcesVersion("1").setFreshnessIntervalMillis(15 * 60 * 1000L)
        .setTileTimeline(TimelineBuilders.Timeline.fromLayoutElement(root)).build())

/** Tile „Heute“: Tagesform, Energie und Schritte auf einen Blick – jeder Wert öffnet seine Seite. */
class TodayTile : TileService() {
    override fun onTileRequest(req: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> {
        val s = Link.load(this); val acc = s.accent.toInt()
        val steps = java.text.NumberFormat.getIntegerInstance(java.util.Locale.GERMANY).format(s.steps)
        val row = LayoutElementBuilders.Row.Builder()
            .addContent(tileCell(this, "form", "info:form", s.form?.toString() ?: "–", "Form", acc))
            .addContent(tileCell(this, "energie", "info:energie", s.energy?.let { "$it %" } ?: "–", "Energie", acc))
            .addContent(tileCell(this, "schritte", "info:schritte", steps, "Schritte", acc)).build()
        val age = if (s.updated > 0) "Stand " + java.text.SimpleDateFormat("HH:mm", java.util.Locale.GERMANY).format(java.util.Date(s.updated)) else ""
        val col = LayoutElementBuilders.Column.Builder().setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .addContent(Text.Builder(this, "Heute").setTypography(Typography.TYPOGRAPHY_CAPTION1).setColor(argb(acc)).build())
            .addContent(LayoutElementBuilders.Spacer.Builder().setHeight(dp(8f)).build())
            .addContent(row)
            .addContent(LayoutElementBuilders.Spacer.Builder().setHeight(dp(8f)).build())
            .addContent(Text.Builder(this, age).setTypography(Typography.TYPOGRAPHY_CAPTION3).setColor(argb(GREY)).build()).build()
        return simpleTile(LayoutElementBuilders.Box.Builder().setWidth(expand()).setHeight(expand()).addContent(col).build())
    }
    override fun onTileResourcesRequest(req: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> =
        Futures.immediateFuture(ResourceBuilders.Resources.Builder().setVersion("1").build())
}

/** Tile „Morgen“: die Nacht und der Start in den Tag auf einen Blick. */
class MorningTile : TileService() {
    override fun onTileRequest(req: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> {
        val s = Link.load(this); val acc = s.accent.toInt()
        val sl = s.sleepMin.toInt().let { if (it > 0) "${it / 60}:${"%02d".format(it % 60)} Std. geschlafen" else "Noch kein Schlaf übertragen" }
        val row = LayoutElementBuilders.Row.Builder()
            .addContent(tileCell(this, "mschlaf", "info:schlaf", s.sleepScore?.toString() ?: "–", "Schlaf", acc))
            .addContent(tileCell(this, "mform", "info:form", s.form?.toString() ?: "–", "Form", acc))
            .addContent(tileCell(this, "mpuls", "info:form", s.restingHr?.let { Math.round(it).toString() } ?: "–", "Ruhepuls", acc)).build()
        fun line(t: String, c: Int) = Text.Builder(this, t).setTypography(Typography.TYPOGRAPHY_CAPTION2).setColor(argb(c)).build()
        fun gap(h: Float) = LayoutElementBuilders.Spacer.Builder().setHeight(dp(h)).build()
        val col = LayoutElementBuilders.Column.Builder().setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .addContent(Text.Builder(this, "Guten Morgen").setTypography(Typography.TYPOGRAPHY_CAPTION1).setColor(argb(acc)).build())
            .addContent(gap(6f)).addContent(row).addContent(gap(6f))
            .addContent(line(sl, 0xFFFFFFFF.toInt())).addContent(gap(2f))
            .addContent(line("Belastung heute ${Math.round(s.strainLow)}–${Math.round(s.strainHigh)}", GREY)).build()
        return simpleTile(LayoutElementBuilders.Box.Builder().setWidth(expand()).setHeight(expand()).addContent(col).build())
    }
    override fun onTileResourcesRequest(req: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> =
        Futures.immediateFuture(ResourceBuilders.Resources.Builder().setVersion("1").build())
}

/** Tile „Schnell“: Atmen, Tagebuch/Tags, Gewicht und Coach fragen – je ein Tipp. */
class QuickTile : TileService() {
    override fun onTileRequest(req: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> {
        val s = Link.load(this); val acc = s.accent.toInt()
        fun btn(id: String, screen: String, label: String, page: Boolean = false) =
            LayoutElementBuilders.Box.Builder().setWidth(dp(64f)).setHeight(dp(40f))
                .setModifiers(ModifiersBuilders.Modifiers.Builder().setClickable(tileLaunch(this, id, screen, page))
                    .setBackground(ModifiersBuilders.Background.Builder().setColor(argb(0xFF262B28.toInt()))
                        .setCorner(ModifiersBuilders.Corner.Builder().setRadius(dp(20f)).build()).build()).build())
                .addContent(Text.Builder(this, label).setTypography(Typography.TYPOGRAPHY_CAPTION2).setColor(argb(0xFFFFFFFF.toInt())).build()).build()
        fun gap() = LayoutElementBuilders.Spacer.Builder().setWidth(dp(6f)).setHeight(dp(6f)).build()
        val col = LayoutElementBuilders.Column.Builder().setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .addContent(Text.Builder(this, "Schnell").setTypography(Typography.TYPOGRAPHY_CAPTION1).setColor(argb(acc)).build())
            .addContent(gap())
            .addContent(LayoutElementBuilders.Row.Builder().addContent(btn("atem", "atem", "Atmen")).addContent(gap()).addContent(btn("tag", "tagebuch", "Tags")).build())
            .addContent(gap())
            .addContent(LayoutElementBuilders.Row.Builder().addContent(btn("gewicht", "gewicht", "Gewicht", page = true)).addContent(gap()).addContent(btn("frag", "stimme", "Fragen")).build()).build()
        return simpleTile(LayoutElementBuilders.Box.Builder().setWidth(expand()).setHeight(expand()).addContent(col).build())
    }
    override fun onTileResourcesRequest(req: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> =
        Futures.immediateFuture(ResourceBuilders.Resources.Builder().setVersion("1").build())
}

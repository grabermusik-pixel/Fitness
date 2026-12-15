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

    private fun tap() = PendingIntent.getActivity(this, 0, Intent(this, WearActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
    private fun build(type: ComplicationType, v: Float?): ComplicationData? {
        val txt = PlainComplicationText.Builder(v?.let { text(it) } ?: "–").build()
        val ttl = PlainComplicationText.Builder(title).build()
        val desc = PlainComplicationText.Builder("$title ${v?.let { text(it) } ?: "–"}").build()
        return when (type) {
            ComplicationType.RANGED_VALUE -> RangedValueComplicationData.Builder((v ?: 0f).coerceIn(0f, max), 0f, max, desc).setText(txt).setTitle(ttl).setTapAction(tap()).build()
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(txt, desc).setTitle(ttl).setTapAction(tap()).build()
            ComplicationType.LONG_TEXT -> LongTextComplicationData.Builder(PlainComplicationText.Builder("$title ${v?.let { text(it) } ?: "–"}").build(), desc).setTapAction(tap()).build()
            else -> null
        }
    }
    override fun getPreviewData(type: ComplicationType): ComplicationData? = build(type, max * 0.8f)
    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? = build(request.complicationType, value(Link.load(this)))
}

class FormComplication : BaseComplication() { override val title = "Form"; override val max = 100f; override fun value(s: WatchState) = s.form?.toFloat() }
class EnergyComplication : BaseComplication() { override val title = "Energie"; override val max = 100f; override fun value(s: WatchState) = s.energy?.toFloat() }
class StrainComplication : BaseComplication() {
    override val title = "Belastung"; override val max = 21f
    override fun value(s: WatchState) = s.strain?.toFloat()
    override fun text(v: Float) = String.format(java.util.Locale.GERMANY, "%.1f", v)
}
class StepsComplication : BaseComplication() {
    override val title = "Schritte"; override val max = 10000f
    override fun value(s: WatchState) = s.steps.toFloat()
    override fun text(v: Float) = if (v >= 1000) String.format(java.util.Locale.GERMANY, "%.1fk", v / 1000) else v.roundToInt().toString()
}

package com.grabermusik.fitness

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceTheme
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.*
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import kotlin.math.roundToInt

/** Startbildschirm-Widget: Tagesform, Schlaf, Energie und Schritte. */
class FitnessWidget : GlanceAppWidget() {
    override val sizeMode = androidx.glance.appwidget.SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = Store.get(context).value
        // Farben folgen dem Farbschema des Handys (Material You / One-UI-Farbpalette)
        provideContent { GlanceTheme { Content(d) } }
    }

    @Composable
    private fun Content(d: AppData) {
        val t = d.day(today())
        // Durchsichtig mit dem Orange der Startseite, damit das Widget nicht wie ein Fremdkörper wirkt
        val acc = androidx.glance.unit.ColorProvider(androidx.compose.ui.graphics.Color(0xFFE8A65A))
        val muted = androidx.glance.unit.ColorProvider(androidx.compose.ui.graphics.Color(0xCCFFFFFF))
        val white = androidx.glance.unit.ColorProvider(androidx.compose.ui.graphics.Color.White)
        // Flach und breit: alle Werte nebeneinander über die ganze Fläche verteilt.
        // Wird das Widget höher gezogen, erscheint die große Ansicht.
        val sz = androidx.glance.LocalSize.current
        val tall = sz.height >= 90.dp && sz.width >= 170.dp
        val bg = GlanceModifier.fillMaxSize().cornerRadius(18.dp).background(androidx.glance.ImageProvider(R.drawable.widget_bg)).clickable(actionStartActivity<MainActivity>())
        // Jeder Wert öffnet direkt seine Seite
        val gctx = androidx.glance.LocalContext.current
        fun open(r: String) = actionStartActivity(android.content.Intent(gctx, MainActivity::class.java).putExtra("route", r)
            .setData(android.net.Uri.parse("fitness://widget/$r")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP))
        // Die fünf großen Werte der Startseite – gleich groß, jeder öffnet seine Seite
        val act = Daily.activityScore(d)?.first
        val hr = Daily.currentHr(d)?.first
        val stressTxt = (t.stressMin ?: 0.0).roundToInt().let { m -> if (m >= 60) "${m / 60}h${"%02d".format(m % 60)}" else "${m}m" }
        val five = listOf(
            Triple(t.form?.toString() ?: "–", "Form", "form"),
            Triple(t.sleepScore?.toString() ?: "–", "Schlaf", "schlaf"),
            Triple(act?.toString() ?: "–", "Aktivität", "aktivitaet"),
            Triple(hr?.toString() ?: "–", "Puls", "herz"),
            Triple(stressTxt, "Stress", "stress"))
        val big = if (tall) 26.sp else 20.sp; val small = if (tall) 11.sp else 9.sp
        Row(bg.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            five.forEachIndexed { i, (v, l, r) ->
                Column(GlanceModifier.defaultWeight().clickable(open(r)), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(v, style = TextStyle(fontSize = big, fontWeight = FontWeight.Bold, color = if (i == 0) acc else white), maxLines = 1)
                    Text(l, style = TextStyle(fontSize = small, color = muted), maxLines = 1)
                }
            }
        }
    }

    companion object {
        suspend fun refresh(ctx: Context) = FitnessWidget().updateAll(ctx)
    }
}

class FitnessWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FitnessWidget()
}

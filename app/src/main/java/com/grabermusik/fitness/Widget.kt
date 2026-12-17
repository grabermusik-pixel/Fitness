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
        val strain = Insights.strain(t.trimp)
        if (!tall) {
            val stats = listOfNotNull(
                (t.sleepScore?.toString() ?: "–") to "Schlaf",
                (t.energy?.let { "$it %" } ?: "–") to "Energie",
                (t.steps?.de() ?: "0") to "Schritte",
                strain?.takeIf { sz.width >= 230.dp }?.let { it.de(1) to "Belastung" })
            Row(bg.padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(t.form?.toString() ?: "–", style = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold, color = acc), maxLines = 1)
                    Text("Form", style = TextStyle(fontSize = 9.sp, color = muted), maxLines = 1)
                }
                stats.forEach { (v, l) ->
                    Column(GlanceModifier.defaultWeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(v, style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Medium, color = white), maxLines = 1)
                        Text(l, style = TextStyle(fontSize = 9.sp, color = muted), maxLines = 1)
                    }
                }
            }
        } else Column(bg.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(t.form?.toString() ?: "–", style = TextStyle(fontSize = 40.sp, fontWeight = FontWeight.Bold, color = acc))
                    Text("Tagesform", style = TextStyle(fontSize = 12.sp, color = muted))
                }
                Spacer(GlanceModifier.width(18.dp))
                Column {
                    Text("Schlaf ${t.sleepScore ?: "–"}", style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = white))
                    Text("Energie ${t.energy?.let { "$it %" } ?: "–"}", style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = white))
                    Text("${t.steps?.de() ?: "0"} Schritte", style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = white))
                    strain?.let { Text("Belastung ${it.de(1)}", style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = white)) }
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

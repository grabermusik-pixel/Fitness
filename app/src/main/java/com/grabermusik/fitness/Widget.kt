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
        // Klein genug für die Ecke oben links; wird das Widget größer gezogen, kommen mehr Werte dazu
        val sz = androidx.glance.LocalSize.current
        val compact = sz.width < 170.dp || sz.height < 90.dp
        Column(GlanceModifier.fillMaxSize().cornerRadius(18.dp).background(androidx.glance.ImageProvider(R.drawable.widget_bg))
            .padding(horizontal = if (compact) 10.dp else 14.dp, vertical = if (compact) 6.dp else 14.dp).clickable(actionStartActivity<MainActivity>()),
            verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(t.form?.toString() ?: "–", style = TextStyle(fontSize = if (compact) 26.sp else 40.sp, fontWeight = FontWeight.Bold, color = acc))
                    Text("Form", style = TextStyle(fontSize = if (compact) 9.sp else 12.sp, color = muted))
                }
                Spacer(GlanceModifier.width(if (compact) 8.dp else 18.dp))
                val fs = if (compact) 11.sp else 14.sp
                Column {
                    Text("Schlaf ${t.sleepScore ?: "–"}", style = TextStyle(fontSize = fs, fontWeight = FontWeight.Medium, color = white), maxLines = 1)
                    Text("Energie ${t.energy?.let { "$it %" } ?: "–"}", style = TextStyle(fontSize = fs, fontWeight = FontWeight.Medium, color = white), maxLines = 1)
                    Text("${t.steps?.de() ?: "0"} Schritte", style = TextStyle(fontSize = fs, fontWeight = FontWeight.Medium, color = white), maxLines = 1)
                    if (!compact) Insights.strain(t.trimp)?.let { Text("Belastung ${it.de(1)}", style = TextStyle(fontSize = fs, fontWeight = FontWeight.Medium, color = white)) }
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

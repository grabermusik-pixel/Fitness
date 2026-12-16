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
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = Store.get(context).value
        // Farben folgen dem Farbschema des Handys (Material You / One-UI-Farbpalette)
        provideContent { GlanceTheme { Content(d) } }
    }

    @Composable
    private fun Content(d: AppData) {
        val t = d.day(today())
        val acc = GlanceTheme.colors.primary
        val muted = GlanceTheme.colors.onSurfaceVariant
        val white = GlanceTheme.colors.onSurface
        Column(GlanceModifier.fillMaxSize().cornerRadius(24.dp).background(GlanceTheme.colors.widgetBackground).padding(14.dp).clickable(actionStartActivity<MainActivity>()),
            verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text(t.form?.toString() ?: "–", style = TextStyle(fontSize = 40.sp, fontWeight = FontWeight.Bold, color = acc))
                    Text("Tagesform", style = TextStyle(fontSize = 12.sp, color = muted))
                }
                Spacer(GlanceModifier.width(18.dp))
                Column {
                    Text("Schlaf ${t.sleepScore ?: "–"}", style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = white))
                    Text("Energie ${t.energy?.let { "$it %" } ?: "–"}", style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = white))
                    Text("${t.steps?.de() ?: "0"} Schritte", style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = white))
                    Insights.strain(t.trimp)?.let { Text("Belastung ${it.de(1)}", style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = white)) }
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

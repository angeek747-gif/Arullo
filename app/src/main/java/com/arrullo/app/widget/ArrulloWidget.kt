package com.arrullo.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.Button
import androidx.glance.ButtonDefaults
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.arrullo.app.container
import com.arrullo.app.data.Diaper
import com.arrullo.app.data.EventEntity
import com.arrullo.app.data.EventType
import com.arrullo.app.data.Fmt
import com.arrullo.app.data.Timers
import com.arrullo.app.data.isNight
import com.arrullo.app.ui.MainActivity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import org.json.JSONObject

object WidgetUpdater {
    suspend fun update(context: Context) {
        runCatching { ArrulloWidget().updateAll(context) }
    }
}

class ArrulloWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ArrulloWidget()
}

private data class WidgetData(
    val babyName: String,
    val breast: EventEntity?,
    val sleep: EventEntity?,
    val lastFeed: Long?,
    val lastDiaper: Long?,
    val dark: Boolean,
)

@OptIn(ExperimentalCoroutinesApi::class)
private fun widgetData(context: Context): Flow<WidgetData?> {
    val repo = context.container.repo
    return combine(repo.settings, repo.babies()) { s, babies ->
        s to (babies.firstOrNull { it.id == s.selectedBabyId } ?: babies.firstOrNull())
    }.flatMapLatest { (s, baby) ->
        val dark = isNight(java.time.LocalTime.now().hour, s.nightStart, s.nightEnd)
        if (baby == null) {
            flowOf(null)
        } else {
            combine(
                repo.activeTimers(baby.id),
                repo.latest(baby.id, EventType.FEEDS),
                repo.latest(baby.id, listOf(EventType.DIAPER.name)),
            ) { active, feed, diaper ->
                WidgetData(
                    babyName = baby.name,
                    breast = active.firstOrNull { it.type == EventType.BREAST.name },
                    sleep = active.firstOrNull { it.type == EventType.SLEEP.name },
                    lastFeed = feed?.startAt,
                    lastDiaper = diaper?.startAt,
                    dark = dark,
                )
            }
        }
    }
}

class ArrulloWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val flow = remember { widgetData(context) }
            val data by flow.collectAsState(initial = null)
            WidgetContent(data)
        }
    }
}

@Composable
private fun WidgetContent(data: WidgetData?) {
    val dark = data?.dark ?: false
    val bg = if (dark) Color(0xFF2A2432) else Color(0xFFFFF7EE)
    val text = if (dark) Color(0xFFD9CBB8) else Color(0xFF4A3B36)
    val muted = if (dark) Color(0xFFA8998A) else Color(0xFF8A7A72)
    val btn = if (dark) Color(0xFF3A3242) else Color(0xFFFFE2D6)
    val btnActive = if (dark) Color(0xFFE0A458) else Color(0xFFF4A38C)
    val btnText = if (dark) Color(0xFFD9CBB8) else Color(0xFF4A3B36)

    Column(
        modifier = GlanceModifier.fillMaxSize().background(bg).cornerRadius(20.dp).padding(10.dp),
    ) {
        if (data == null) {
            Text(
                "Abre Arrullo para empezar",
                style = TextStyle(color = ColorProvider(text), fontSize = 14.sp, fontWeight = FontWeight.Bold),
                modifier = GlanceModifier.clickable(actionStartActivity<MainActivity>()),
            )
        } else {
        val now = System.currentTimeMillis()
        val status = when {
            data.breast != null -> {
                val d = Timers.json(data.breast)
                val side = if (d.optString("side") == "L") "izq." else "der."
                val total = Timers.durationMs(data.breast, now)
                if (Timers.isRunning(d)) "🤱 Pecho $side en curso · desde ${Fmt.time(data.breast.startAt)}"
                else "🤱 Pecho en pausa · ${Fmt.duration(total)}"
            }
            data.sleep != null -> "🌙 Durmiendo desde ${Fmt.time(data.sleep.startAt)}"
            data.lastFeed != null -> "Última toma ${Fmt.ago(data.lastFeed, now)}"
            else -> "Sin registros todavía"
        }
        Text(
            "Arrullo · ${data.babyName}",
            style = TextStyle(color = ColorProvider(text), fontSize = 14.sp, fontWeight = FontWeight.Bold),
            modifier = GlanceModifier.clickable(actionStartActivity<MainActivity>()),
        )
        Text(status, style = TextStyle(color = ColorProvider(muted), fontSize = 12.sp), maxLines = 1)
        data.lastDiaper?.let {
            Text("Último pañal ${Fmt.ago(it, now)}", style = TextStyle(color = ColorProvider(muted), fontSize = 11.sp), maxLines = 1)
        }
        Spacer(GlanceModifier.height(6.dp))

        val breastSide = data.breast?.let { Timers.json(it) }?.takeIf { Timers.isRunning(it) }?.optString("side")
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            WidgetButton("◀ Izq", if (breastSide == "L") btnActive else btn, btnText, "breastL", GlanceModifier.defaultWeight())
            Spacer(GlanceModifier.width(6.dp))
            WidgetButton("Der ▶", if (breastSide == "R") btnActive else btn, btnText, "breastR", GlanceModifier.defaultWeight())
            Spacer(GlanceModifier.width(6.dp))
            WidgetButton(if (data.sleep != null) "Despertó" else "Sueño", if (data.sleep != null) btnActive else btn, btnText, "sleep", GlanceModifier.defaultWeight())
        }
        Spacer(GlanceModifier.height(6.dp))
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            WidgetButton("Pipí", btn, btnText, "wet", GlanceModifier.defaultWeight())
            Spacer(GlanceModifier.width(6.dp))
            WidgetButton("Popó", btn, btnText, "dirty", GlanceModifier.defaultWeight())
            Spacer(GlanceModifier.width(6.dp))
            WidgetButton(if (data.breast != null) "Terminar" else "Abrir", btn, btnText,
                if (data.breast != null) "stopBreast" else "open", GlanceModifier.defaultWeight())
        }
        }
    }
}

@Composable
private fun WidgetButton(label: String, bg: Color, fg: Color, action: String, modifier: GlanceModifier) {
    Button(
        text = label,
        onClick = if (action == "open") actionStartActivity<MainActivity>()
        else actionRunCallback<WidgetAction>(actionParametersOf(WidgetAction.KEY to action)),
        modifier = modifier.height(44.dp),
        colors = ButtonDefaults.buttonColors(backgroundColor = ColorProvider(bg), contentColor = ColorProvider(fg)),
        maxLines = 1,
    )
}

class WidgetAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val repo = context.container.repo
        val baby = repo.currentBaby() ?: return
        when (parameters[KEY]) {
            "breastL" -> repo.breastTap(baby.id, "L")
            "breastR" -> repo.breastTap(baby.id, "R")
            "sleep" -> repo.toggleSleep(baby.id)
            "wet" -> repo.logEvent(baby.id, EventType.DIAPER, data = JSONObject().put("kind", Diaper.WET))
            "dirty" -> repo.logEvent(baby.id, EventType.DIAPER, data = JSONObject().put("kind", Diaper.DIRTY))
            "stopBreast" -> repo.activeInFamily()
                .firstOrNull { it.babyId == baby.id && it.type == EventType.BREAST.name }
                ?.let { repo.stopTimer(it) }
        }
        WidgetUpdater.update(context)
    }

    companion object {
        val KEY = ActionParameters.Key<String>("action")
    }
}

package com.nexin.todak.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.*
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.nexin.todak.MainActivity
import java.time.LocalTime

class TodakWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefs = context.getSharedPreferences("todak_prefs", Context.MODE_PRIVATE)
        val petName = prefs.getString("pet_name", "토닥이") ?: "토닥이"
        val stageLabel = prefs.getString("stage_label", "Lv.1 여백의 씨앗") ?: "Lv.1 여백의 씨앗"
        val lastQuote = prefs.getString("widget_quote", "오늘 하루 어땠어? 말 안 해도 옆에 있을게.") ?: ""

        val hour = LocalTime.now().hour
        val isNight = hour >= 23 || hour < 5
        val bgColor = if (isNight) Color(0xFF0F172A) else Color(0xFF1E293B)

        provideContent {
            WidgetContent(petName, stageLabel, lastQuote, isNight, bgColor)
        }
    }

    @Composable
    private fun WidgetContent(
        petName: String,
        stageLabel: String,
        quote: String,
        isNight: Boolean,
        bgColor: Color
    ) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(bgColor)
                .padding(14.dp)
                .clickable(actionStartActivity<MainActivity>()),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (isNight) "🌙 $petName · $stageLabel" else "✨ $petName · $stageLabel",
                    style = TextStyle(
                        color = ColorProvider(Color(0xFFA5B4FC)),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                )
            }
            Spacer(modifier = GlanceModifier.height(8.dp))
            Text(
                text = if (isNight) "아직 안 자? 걱정 서랍에 다 넣어두고 쉬자." else quote,
                style = TextStyle(
                    color = ColorProvider(Color.White),
                    fontSize = 14.sp
                )
            )
            Spacer(modifier = GlanceModifier.height(10.dp))
            Text(
                text = "[기분 남기기]   [대화하기]",
                style = TextStyle(
                    color = ColorProvider(Color(0xFF93C5FD)),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            )
        }
    }
}

class TodakWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodakWidget()
}

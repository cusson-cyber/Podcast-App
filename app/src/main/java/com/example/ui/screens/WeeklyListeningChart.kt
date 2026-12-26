package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CleanPrimary
import java.util.Calendar

@Composable
fun WeeklyListeningChart(
    weeklyMinutes: List<Int>,
    totalLabel: String,
    isDark: Boolean,
    surfaceColor: Color,
    borderColor: Color,
    elevation: androidx.compose.ui.unit.Dp
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = surfaceColor,
        border = BorderStroke(0.5.dp, borderColor),
        shadowElevation = elevation
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    text = "SEMANA ACTUAL",
                    fontSize = 8.sp,
                    color = if (isDark) Color(0xFF555555) else Color(0xFFCCCCCC),
                    letterSpacing = 0.8.sp
                )
                Text(
                    text = totalLabel,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = CleanPrimary
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            val maxVal = weeklyMinutes.maxOrNull()?.toFloat() ?: 1f
            val today = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
            val todayIndex = (today + 5) % 7 // convert to Mon=0..Sun=6

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                weeklyMinutes.forEachIndexed { i, mins ->
                    val frac = if (maxVal > 0) (mins.toFloat() / maxVal).coerceIn(0.05f, 1f) else 0.05f
                    val isToday = i == todayIndex
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(frac)
                            .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                            .background(
                                if (isToday) CleanPrimary
                                else if (isDark) Color(0xFF181828)
                                else Color(0xFFEDE9E4)
                            )
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
            ) {
                val labels = listOf("S", "T", "Q", "Q", "S", "S", "D")
                labels.forEachIndexed { i, l ->
                    Text(
                        text = l,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        fontSize = 7.sp,
                        color = if (i == todayIndex) CleanPrimary
                        else if (isDark) Color(0xFF333333)
                        else Color(0xFFCCCCCC),
                        fontWeight = if (i == todayIndex) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }
    }
}

package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.database.EpisodeChapter
import com.example.data.rss.ChapterHelper

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CarChaptersModalSheet(
    chapters: List<EpisodeChapter>,
    activeChapterIdx: Int,
    accent: Color,
    onSelectChapter: (EpisodeChapter) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = CarSurface,
        contentColor = CarTextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.75f)
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Text(
                text = "Capítulos (${chapters.size})",
                fontSize = 20.sp,
                fontWeight = FontWeight.Black,
                color = CarTextPrimary
            )
            Spacer(modifier = Modifier.height(12.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                itemsIndexed(chapters) { idx, ch ->
                    val isAct = idx == activeChapterIdx
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 68.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onSelectChapter(ch) },
                        color = if (isAct) accent.copy(alpha = 0.24f) else CarBgBottom,
                        border = BorderStroke(1.dp, if (isAct) accent else CarBorder),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${idx + 1}. ${ch.title}",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = CarTextPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = ChapterHelper.formatChapterTime(ch.startTimeMs),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Black,
                                color = accent
                            )
                        }
                    }
                }
            }
        }
    }
}

package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.HistoryEdu
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CleanBackground
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanPurpleContainer
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary
import com.example.ui.theme.IndustrialAI

data class MagicMixPromptCardData(
    val id: String,
    val title: String,
    val subtitle: String,
    val badge: String,
    val prompt: String,
    val assistantQuestion: String,
    val icon: ImageVector,
    val useAccentHighlight: Boolean = false
)

val defaultMagicMixPromptCards: List<MagicMixPromptCardData> = listOf(
    MagicMixPromptCardData(
        id = "cooking_french",
        title = "Cozinha em francês",
        subtitle = "Vocabulário & gastronomia FR",
        badge = "FR • Idiomas",
        prompt = "episodios para aprender a falar sobre cozinha em frances",
        assistantQuestion = "Episódios para aprender a falar sobre cozinha em francês",
        icon = Icons.Default.Restaurant,
        useAccentHighlight = true
    ),
    MagicMixPromptCardData(
        id = "tech_ai",
        title = "Tecnologia e IA",
        subtitle = "Software, IA & tendências",
        badge = "PT/EN • Tech",
        prompt = "Tecnologia, inteligência artificial e engenharia de software",
        assistantQuestion = "Sugere episódios atuais sobre Tecnologia e IA",
        icon = Icons.Default.Memory
    ),
    MagicMixPromptCardData(
        id = "travel_culture",
        title = "Viagens e Cultura",
        subtitle = "Roteiros, cidades e arte",
        badge = "PT/FR • Cultura",
        prompt = "Viagens, cidades e cultura internacional",
        assistantQuestion = "Quais os melhores episódios de Viagens e Cultura?",
        icon = Icons.Default.Public
    ),
    MagicMixPromptCardData(
        id = "space_exploration",
        title = "Exploração Espacial",
        subtitle = "Astronomia, cosmos e ciência",
        badge = "EN/PT • Ciência",
        prompt = "Exploração espacial, astronomia e ciência",
        assistantQuestion = "Recomenda episódios sobre Exploração Espacial",
        icon = Icons.Default.RocketLaunch,
        useAccentHighlight = true
    ),
    MagicMixPromptCardData(
        id = "portugal_history",
        title = "História de Portugal",
        subtitle = "Crónicas, património e factos",
        badge = "PT • História",
        prompt = "História de Portugal, sociedade e cultura lusófona",
        assistantQuestion = "Sugere podcasts imperdíveis de História de Portugal",
        icon = Icons.Default.HistoryEdu
    ),
    MagicMixPromptCardData(
        id = "finance_business",
        title = "Finanças & Negócios",
        subtitle = "Gestão, carreira e mercados",
        badge = "PT/EN • Negócios",
        prompt = "Finanças pessoais, empreendedorismo e negócios",
        assistantQuestion = "Sugere episódios práticos de Finanças e Negócios",
        icon = Icons.AutoMirrored.Filled.TrendingUp
    )
)

@Composable
fun MagicMixPromptSuggestionCards(
    sectionTitle: String,
    cards: List<MagicMixPromptCardData> = defaultMagicMixPromptCards,
    enabled: Boolean = true,
    onCardClick: (MagicMixPromptCardData) -> Unit
) {
    val resolvedCards = cards.ifEmpty { defaultMagicMixPromptCards }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = sectionTitle,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = CleanTextSecondary
        )
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("magic_mix_prompt_cards_row"),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(horizontal = 2.dp)
        ) {
            items(resolvedCards, key = { it.id }) { card ->
                MagicMixPromptCardItem(
                    card = card,
                    enabled = enabled,
                    onClick = { onCardClick(card) },
                    modifier = Modifier.width(178.dp)
                )
            }
        }
    }
}

@Composable
private fun MagicMixPromptCardItem(
    card: MagicMixPromptCardData,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val containerColor = if (card.useAccentHighlight) CleanPurpleContainer else CleanBackground
    val accentTint = if (card.useAccentHighlight) IndustrialAI else CleanPrimary
    val borderColor = if (card.useAccentHighlight) {
        IndustrialAI.copy(alpha = 0.28f)
    } else {
        CleanOutline.copy(alpha = 0.16f)
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
            .heightIn(min = 96.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag("magic_mix_prompt_card_${card.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(accentTint.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = card.icon,
                        contentDescription = null,
                        tint = accentTint,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accentTint.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = card.badge,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = accentTint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = card.title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = CleanTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = card.subtitle,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                color = CleanTextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

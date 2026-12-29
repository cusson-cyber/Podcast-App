package com.example.data.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

/**
 * Data model mapping directly and strictly to the Google Sheets CMS columns:
 * - categoryKey (ex: negocios, tecnologia)
 * - categoryName (ex: Negócios & Empreendedorismo)
 * - podcastName (Nome do podcast)
 * - author (Autor / Criador)
 * - sectionPlacement (Posicionamento na aba Descobrir: destaques, top_charts, novos_notaveis, curadoria, destaques_locais)
 * - rssUrl (Link do feed RSS ativo)
 */
@Immutable
@Serializable
data class CuratedFeedItem(
    val categoryKey: String,
    val categoryName: String,
    val podcastName: String,
    val author: String,
    val sectionPlacement: String,
    val rssUrl: String,
    val imageUrl: String = "",
    val region: String = ""
)

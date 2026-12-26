package com.example.data.database

import androidx.compose.runtime.Immutable

@Immutable
enum class EpisodeTriageState(val storageValue: String) {
    NONE("NONE"),
    INBOX("INBOX"),
    QUEUED("QUEUED"),
    ARCHIVED("ARCHIVED");

    companion object {
        fun fromStorage(raw: String?): EpisodeTriageState {
            return entries.firstOrNull { it.storageValue.equals(raw?.trim(), ignoreCase = true) } ?: NONE
        }
    }
}

@Immutable
enum class NewEpisodeRouting(
    val storageValue: String,
    val label: String,
    val shortLabel: String
) {
    INBOX("INBOX", "Caixa de Entrada", "Inbox"),
    PLAY_NEXT("PLAY_NEXT", "Próximo na fila", "Topo"),
    PLAY_LAST("PLAY_LAST", "Fim da fila", "Fim"),
    ARCHIVE("ARCHIVE", "Arquivar / Ignorar", "Ignorar");

    companion object {
        fun fromStorage(raw: String?): NewEpisodeRouting {
            return entries.firstOrNull { it.storageValue.equals(raw?.trim(), ignoreCase = true) } ?: INBOX
        }
    }
}

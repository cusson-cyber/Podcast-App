package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.ai.AiCredentialStatus
import com.example.core.ai.AsrProvider
import com.example.core.ai.UserAiCredentialStore
import com.example.ui.theme.*

@Composable
internal fun AsrProviderByokSection(
    status: AiCredentialStatus,
    onCredentialsChanged: () -> Unit
) {
    val context = LocalContext.current
    val store = remember(context) { UserAiCredentialStore.getInstance(context) }
    var selectedProvider by remember(status.preferredAsrProvider) { mutableStateOf(status.preferredAsrProvider) }
    var keyInput by remember(selectedProvider) { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }
    var feedback by remember(selectedProvider) { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("asr_provider_byok_section"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        HorizontalDivider(color = CleanOutline.copy(alpha = 0.2f))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Default.GraphicEq, contentDescription = null, tint = CleanPrimary, modifier = Modifier.size(18.dp))
            Text(
                text = "Motor de Transcrição (BYOK)",
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = CleanTextPrimary
            )
        }
        Text(
            text = "Escolha o provedor preferido para transcrever episódios completos. As chaves ficam cifradas apenas neste dispositivo.",
            fontSize = 11.sp,
            lineHeight = 16.sp,
            color = CleanTextSecondary
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AsrProvider.entries.forEach { provider ->
                val isSelected = selectedProvider == provider
                val hasKey = when (provider) {
                    AsrProvider.GEMINI -> status.hasUserApiKey
                    AsrProvider.OPENAI -> status.hasOpenAiKey
                    AsrProvider.GROQ -> status.hasGroqKey
                }
                val label = when (provider) {
                    AsrProvider.GEMINI -> if (hasKey) "Gemini ✓" else "Gemini"
                    AsrProvider.OPENAI -> if (hasKey) "OpenAI ✓" else "OpenAI"
                    AsrProvider.GROQ -> if (hasKey) "Groq ✓" else "Groq"
                }
                Surface(
                    onClick = {
                        selectedProvider = provider
                        store.setPreferredAsrProvider(provider)
                        onCredentialsChanged()
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) CleanPrimary.copy(alpha = 0.16f) else CleanSurface,
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) CleanPrimary else CleanOutline.copy(alpha = 0.25f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("asr_provider_chip_${provider.id}")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = label,
                            fontSize = 11.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                            color = if (isSelected) CleanPrimary else CleanTextPrimary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }

        AnimatedVisibility(visible = selectedProvider != AsrProvider.GEMINI) {
            val existingHint = when (selectedProvider) {
                AsrProvider.OPENAI -> status.maskedOpenAiKey
                AsrProvider.GROQ -> status.maskedGroqKey
                AsrProvider.GEMINI -> ""
            }
            val hasExisting = existingHint.isNotBlank()
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = keyInput,
                    onValueChange = { keyInput = it; feedback = null },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("asr_provider_key_input"),
                    label = {
                        Text(
                            if (selectedProvider == AsrProvider.OPENAI) "Chave API OpenAI (sk-...)"
                            else "Chave API Groq (gsk_...)"
                        )
                    },
                    placeholder = {
                        Text(if (hasExisting) "Atual: $existingHint" else "Cole a sua chave pessoal")
                    },
                    singleLine = true,
                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showKey = !showKey }, modifier = Modifier.size(48.dp)) {
                            Icon(
                                imageVector = if (showKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (showKey) "Ocultar chave" else "Mostrar chave",
                                tint = CleanTextSecondary
                            )
                        }
                    },
                    shape = RoundedCornerShape(12.dp)
                )
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val ok = store.saveProviderApiKey(selectedProvider, keyInput)
                            if (ok) {
                                keyInput = ""
                                feedback = "Chave ${selectedProvider.label} guardada no cofre cifrado."
                                onCredentialsChanged()
                            } else {
                                feedback = "Não foi possível cifrar a chave neste dispositivo."
                            }
                        },
                        enabled = keyInput.trim().length >= 16,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("save_asr_provider_key_btn"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary)
                    ) {
                        Text("Guardar ${selectedProvider.label}", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    if (hasExisting) {
                        IconButton(
                            onClick = {
                                store.clearProviderApiKey(selectedProvider)
                                keyInput = ""
                                feedback = "Chave removida."
                                onCredentialsChanged()
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("clear_asr_provider_key_btn")
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "Remover chave", tint = CleanLiveRed)
                        }
                    }
                }
                feedback?.let { msg ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = CleanSurface,
                        border = BorderStroke(0.5.dp, CleanOutline.copy(alpha = 0.25f))
                    ) {
                        Text(msg, fontSize = 11.sp, color = CleanTextSecondary, modifier = Modifier.padding(8.dp))
                    }
                }
            }
        }
    }
}

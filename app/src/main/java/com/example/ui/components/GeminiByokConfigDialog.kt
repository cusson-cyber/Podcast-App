package com.example.ui.components

import android.content.ClipboardManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.CleanLiveRed
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanPurpleContainer
import com.example.ui.theme.CleanSurface
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary
import com.example.ui.theme.IndustrialAI
import com.example.ui.theme.IndustrialPlay
import com.example.ui.viewmodel.CastViewModel

private const val GOOGLE_AI_STUDIO_API_KEY_URL = "https://aistudio.google.com/apikey"

@Composable
fun GeminiByokConfigDialog(
    viewModel: CastViewModel,
    onDismiss: () -> Unit,
    onConfiguredAndContinue: (() -> Unit)? = null,
    onContinueLocal: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val status by viewModel.aiCredentialStatus.collectAsStateWithLifecycle()
    val isValidating by viewModel.isValidatingAiKey.collectAsStateWithLifecycle()
    val feedback by viewModel.aiConfigFeedback.collectAsStateWithLifecycle()

    var apiKeyInput by remember { mutableStateOf("") }
    var showKeyPlainText by remember { mutableStateOf(false) }
    var showManualEntry by remember(status.hasUserApiKey) { mutableStateOf(status.hasUserApiKey) }

    DisposableEffect(Unit) {
        viewModel.refreshAiCredentialStatus()
        onDispose { viewModel.clearAiConfigFeedback() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CleanSurface,
        shape = RoundedCornerShape(20.dp),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = IndustrialAI,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (status.hasUserApiKey) {
                        "Chave API Gemini Pessoal"
                    } else {
                        "Configurar Chave API (BYOK)"
                    },
                    fontWeight = FontWeight.Bold,
                    color = CleanTextPrimary,
                    fontSize = 18.sp
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (status.isAnyAiAvailable) {
                        IndustrialPlay.copy(alpha = 0.12f)
                    } else {
                        CleanPurpleContainer
                    },
                    border = BorderStroke(
                        1.dp,
                        if (status.isAnyAiAvailable) IndustrialPlay.copy(alpha = 0.35f) else CleanOutline.copy(alpha = 0.25f)
                    )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (status.isAnyAiAvailable) Icons.Default.CheckCircle else Icons.Default.Key,
                            contentDescription = null,
                            tint = if (status.isAnyAiAvailable) IndustrialPlay else IndustrialAI,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (status.hasUserApiKey) {
                                    "Chave Pessoal Ativa (Cofre Cifrado)"
                                } else {
                                    "Chave Pessoal Obrigatória para IA"
                                },
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = CleanTextPrimary
                            )
                            Text(
                                text = if (status.hasUserApiKey) {
                                    status.activeModeLabel
                                } else {
                                    "Guardada apenas cifrada neste dispositivo — nunca enviada para a nuvem."
                                },
                                fontSize = 12.sp,
                                color = CleanTextSecondary
                            )
                        }
                    }
                }

                Text(
                    text = "1. Gera uma chave pessoal no Google AI Studio e copia-a.\n2. Volta aqui e toca em \"Colar chave copiada\". A chave fica cifrada localmente no dispositivo.",
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = CleanTextSecondary
                )

                Button(
                    onClick = {
                        runCatching { uriHandler.openUri(GOOGLE_AI_STUDIO_API_KEY_URL) }
                    },
                    enabled = !isValidating,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("open_aistudio_key_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = IndustrialAI),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Obter chave gratuita no Google AI Studio",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }

                Button(
                    onClick = {
                        val systemClipboard = context.getSystemService(ClipboardManager::class.java)
                        val copied = systemClipboard?.primaryClip
                            ?.takeIf { it.itemCount > 0 }
                            ?.getItemAt(0)
                            ?.coerceToText(context)
                            ?.toString()
                        viewModel.pasteAndSaveClipboardAiKey(copied) {
                            onDismiss()
                            onConfiguredAndContinue?.invoke()
                        }
                    },
                    enabled = !isValidating,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("paste_copied_key_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    if (isValidating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("A validar chave...", fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Colar chave copiada", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }

                if (onContinueLocal != null) {
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onContinueLocal()
                        },
                        enabled = !isValidating,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("continue_local_magic_mix_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, CleanOutline.copy(alpha = 0.35f))
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.PlaylistPlay,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = CleanTextPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Continuar com Magic Mix local",
                            color = CleanTextPrimary,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp
                        )
                    }
                }

                TextButton(
                    onClick = { showManualEntry = !showManualEntry },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("toggle_manual_key_section")
                ) {
                    Icon(
                        imageVector = if (showManualEntry) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = CleanTextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (status.hasUserApiKey) "Gerir ou substituir chave" else "Inserir chave manualmente",
                        fontSize = 12.sp,
                        color = CleanTextSecondary
                    )
                }

                AnimatedVisibility(visible = showManualEntry) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = apiKeyInput,
                            onValueChange = { apiKeyInput = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("byok_api_key_input"),
                            label = { Text("Chave API Gemini (ex: AQ... ou AIza...)") },
                            placeholder = {
                                Text(
                                    if (status.hasUserApiKey) "Atual: ${status.maskedApiKey} (cole nova para substituir)"
                                    else "Cole ou digite a sua chave pessoal"
                                )
                            },
                            singleLine = true,
                            visualTransformation = if (showKeyPlainText) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(
                                    onClick = { showKeyPlainText = !showKeyPlainText },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = if (showKeyPlainText) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = if (showKeyPlainText) "Ocultar chave" else "Mostrar chave",
                                        tint = CleanTextSecondary
                                    )
                                }
                            },
                            shape = RoundedCornerShape(12.dp)
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    viewModel.saveAndValidateUserAiKey(apiKeyInput) {
                                        apiKeyInput = ""
                                        if (onConfiguredAndContinue != null) {
                                            onDismiss()
                                            onConfiguredAndContinue()
                                        }
                                    }
                                },
                                enabled = !isValidating && apiKeyInput.isNotBlank(),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("save_byok_key_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Guardar", fontWeight = FontWeight.Bold)
                            }

                            OutlinedButton(
                                onClick = { viewModel.testUserAiKey(apiKeyInput) },
                                enabled = !isValidating && (apiKeyInput.isNotBlank() || status.isConfigured),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("test_byok_key_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Testar")
                            }

                            if (status.hasUserApiKey) {
                                IconButton(
                                    onClick = {
                                        viewModel.clearUserAiKey()
                                        apiKeyInput = ""
                                    },
                                    enabled = !isValidating,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("clear_byok_key_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DeleteOutline,
                                        contentDescription = "Remover chave guardada",
                                        tint = CleanLiveRed
                                    )
                                }
                            }
                        }
                    }
                }

                AsrProviderByokSection(
                    status = status,
                    onCredentialsChanged = { viewModel.refreshAiCredentialStatus() }
                )

                feedback?.let { (isOk, msg) ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isOk) IndustrialPlay.copy(alpha = 0.14f) else CleanLiveRed.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = msg,
                            modifier = Modifier.padding(10.dp),
                            fontSize = 12.sp,
                            color = if (isOk) IndustrialPlay else CleanLiveRed,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (status.isConfigured && onConfiguredAndContinue != null) {
                Button(
                    onClick = {
                        onDismiss()
                        onConfiguredAndContinue()
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = IndustrialAI)
                ) {
                    Text("Abrir Magic Mix")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Fechar", color = CleanTextSecondary)
            }
        }
    )
}

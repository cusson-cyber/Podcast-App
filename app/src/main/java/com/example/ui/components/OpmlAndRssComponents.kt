package com.example.ui.components

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import com.example.ui.viewmodel.CastViewModel

@Composable
fun rememberOpmlLaunchers(
    viewModel: CastViewModel
): Pair<() -> Unit, () -> Unit> {
    val context = LocalContext.current

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            Toast.makeText(context, "A importar assinaturas OPML...", Toast.LENGTH_SHORT).show()
            viewModel.importOpmlFromUri(context, uri) { result ->
                result.onSuccess { summary ->
                    val message = buildString {
                        append("Importados ${summary.importedCount} podcast(s)")
                        if (summary.alreadySubscribedCount > 0) {
                            append(" · ${summary.alreadySubscribedCount} já subscrito(s)")
                        }
                        if (summary.failedCount > 0) {
                            append(" · ${summary.failedCount} falhou")
                        }
                    }
                    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
                }.onFailure { err ->
                    Toast.makeText(
                        context,
                        err.message ?: "Não foi possível importar o ficheiro OPML.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/x-opml")
    ) { uri ->
        if (uri != null) {
            viewModel.exportOpmlToUri(context, uri) { result ->
                result.onSuccess { count ->
                    Toast.makeText(
                        context,
                        "$count assinatura(s) exportada(s) em OPML com sucesso!",
                        Toast.LENGTH_LONG
                    ).show()
                }.onFailure { err ->
                    Toast.makeText(
                        context,
                        err.message ?: "Não foi possível exportar o ficheiro OPML.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    val launchImport = {
        importLauncher.launch(
            arrayOf(
                "text/x-opml",
                "text/xml",
                "application/xml",
                "application/octet-stream",
                "*/*"
            )
        )
    }

    val launchExport = {
        exportLauncher.launch("lydracast_assinaturas.opml")
    }

    return launchImport to launchExport
}

@Composable
fun ManualRssFeedDialog(
    initialUrl: String = "",
    isLoading: Boolean = false,
    onDismiss: () -> Unit,
    onSubmitUrl: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboardManager = remember(context) {
        context.getSystemService(android.content.ClipboardManager::class.java)
    }
    var urlText by remember(initialUrl) { mutableStateOf(initialUrl) }

    AlertDialog(
        onDismissRequest = { if (!isLoading) onDismiss() },
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.RssFeed, contentDescription = null, tint = CleanPrimary)
                Text("Adicionar Feed RSS", fontWeight = FontWeight.Bold, color = CleanTextPrimary)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Cole o link RSS XML de qualquer podcast ou página (Anchor, Apple Podcasts, Substack, etc.).",
                    fontSize = 12.sp,
                    color = CleanTextSecondary,
                    lineHeight = 17.sp
                )
                OutlinedTextField(
                    value = urlText,
                    onValueChange = { urlText = it },
                    label = { Text("URL do Feed RSS") },
                    placeholder = { Text("https://feeds.exemplo.com/podcast.xml") },
                    singleLine = true,
                    enabled = !isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("manual_rss_url_input"),
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedButton(
                    onClick = {
                        val pasted = clipboardManager?.primaryClip
                            ?.takeIf { it.itemCount > 0 }
                            ?.getItemAt(0)
                            ?.coerceToText(context)
                            ?.toString()
                            ?.trim()
                            .orEmpty()
                        if (pasted.isNotBlank()) {
                            urlText = pasted
                        }
                    },
                    enabled = !isLoading,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, CleanOutline.copy(alpha = 0.3f)),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Default.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Colar da área de transferência", fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmitUrl(urlText.trim()) },
                enabled = !isLoading && urlText.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("manual_rss_submit_button")
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = Color.White,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text("Adicionar", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isLoading,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancelar", color = CleanTextSecondary)
            }
        },
        containerColor = CleanSurface,
        shape = RoundedCornerShape(20.dp)
    )
}

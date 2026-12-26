package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import com.example.ui.viewmodel.CastViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AutoSmartFolderDialog(
    viewModel: CastViewModel,
    onDismiss: () -> Unit
) {
    var themeName by remember { mutableStateOf("") }
    val suggestedCategories = listOf("Tecnologia", "Notícias", "História", "Ciência", "Filosofia", "Negócios", "Saúde", "Desporto")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = CleanSurface,
        dragHandle = { BottomSheetDefaults.DragHandle(color = CleanOutline.copy(alpha = 0.3f)) },
        shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .navigationBarsPadding()
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.AutoAwesome, null, tint = Color(0xFF7C4DFF), modifier = Modifier.size(24.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "Smart Folders",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Black,
                    color = CleanTextPrimary
                )
            }
            
            Text(
                text = "Cria coleções dinâmicas baseadas em temas e palavras-chave.",
                style = MaterialTheme.typography.bodySmall,
                color = CleanTextSecondary
            )
            
            Spacer(modifier = Modifier.height(24.dp))
            
            OutlinedTextField(
                value = themeName,
                onValueChange = { themeName = it },
                label = { Text("Nome da Smart Folder (ex: Design)") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color(0xFF7C4DFF),
                    unfocusedBorderColor = CleanOutline.copy(alpha = 0.3f),
                    focusedLabelColor = Color(0xFF7C4DFF),
                    unfocusedLabelColor = CleanTextSecondary,
                    cursorColor = Color(0xFF7C4DFF)
                ),
                singleLine = true,
                trailingIcon = {
                    if (themeName.isNotEmpty()) {
                        IconButton(onClick = { themeName = "" }) {
                            Icon(Icons.Default.Close, null, tint = CleanTextSecondary)
                        }
                    }
                }
            )
            
            Spacer(modifier = Modifier.height(24.dp))
            
            Text(
                text = "Sugestões de Temas",
                fontWeight = FontWeight.Bold,
                color = CleanTextPrimary,
                fontSize = 14.sp
            )
            
            Spacer(modifier = Modifier.height(12.dp))

            Button(
                onClick = { 
                    viewModel.generateTopSmartFolders()
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary.copy(alpha = 0.1f)),
                border = androidx.compose.foundation.BorderStroke(1.dp, CleanPrimary.copy(alpha = 0.2f))
            ) {
                Icon(Icons.Default.AutoAwesome, null, tint = CleanPrimary, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Gerar pastas baseadas na sua biblioteca", color = CleanPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }

            Spacer(modifier = Modifier.height(16.dp))
            
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(suggestedCategories) { category ->
                    Surface(
                        onClick = { themeName = category },
                        shape = RoundedCornerShape(12.dp),
                        color = if (themeName == category) Color(0xFF7C4DFF).copy(0.1f) else CleanSurface.copy(0.5f),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp, 
                            if (themeName == category) Color(0xFF7C4DFF) else CleanOutline.copy(alpha = 0.1f)
                        )
                    ) {
                        Text(
                            text = category,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            color = if (themeName == category) Color(0xFF7C4DFF) else CleanTextSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
            
            Spacer(modifier = Modifier.height(32.dp))
            
            Button(
                onClick = {
                    if (themeName.isNotBlank()) {
                        viewModel.createAutoSmartFolder(themeName)
                        onDismiss()
                    }
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF7C4DFF)),
                enabled = themeName.isNotBlank()
            ) {
                Icon(Icons.Default.AutoAwesome, null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Criar Pasta Inteligente", fontWeight = FontWeight.ExtraBold)
            }
            
            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

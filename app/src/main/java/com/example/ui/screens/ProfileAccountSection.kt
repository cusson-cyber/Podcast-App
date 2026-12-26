package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanTextSecondary

@Composable
internal fun ProfileAccountDetailsCard(
    email: String,
    isDark: Boolean,
    cardColor: Color,
    borderColor: Color,
    cardElevation: Dp,
    onSyncNowClick: () -> Unit
) {
    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = cardColor,
            shadowElevation = cardElevation
        ) {
            Column {
                // Item 1 — Google Account
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(CleanPrimary.copy(alpha = 0.1f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.AccountCircle,
                            null,
                            modifier = Modifier.size(13.dp),
                            tint = CleanPrimary
                        )
                    }
                    Text(
                        text = "Conta Google",
                        modifier = Modifier.weight(1f),
                        fontSize = 10.sp,
                        color = if (isDark) Color(0xFFBBBBBB) else Color(0xFF333333)
                    )
                    Text(
                        text = email,
                        fontSize = 9.sp,
                        color = if (isDark) Color(0xFF444444) else Color(0xFFBBBBBB)
                    )
                }

                HorizontalDivider(
                    color = borderColor,
                    thickness = 0.5.dp,
                    modifier = Modifier.padding(start = 46.dp)
                )

                // Item 2 — Cloud sync
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onSyncNowClick)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(CleanPrimary.copy(alpha = 0.1f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.CloudUpload,
                            null,
                            modifier = Modifier.size(13.dp),
                            tint = CleanPrimary
                        )
                    }
                    Text(
                        text = "Sincronização cloud",
                        modifier = Modifier.weight(1f),
                        fontSize = 10.sp,
                        color = if (isDark) Color(0xFFBBBBBB) else Color(0xFF333333)
                    )
                    Text(
                        text = "Activa",
                        fontSize = 9.sp,
                        color = if (isDark) Color(0xFF444444) else Color(0xFFBBBBBB)
                    )
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        null,
                        modifier = Modifier.size(10.dp),
                        tint = CleanOutline.copy(alpha = 0.5f)
                    )
                }
            }
        }
    }
}

@Composable
internal fun ProfileVersionCard(
    isDark: Boolean,
    cardColor: Color,
    cardElevation: Dp
) {
    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            color = cardColor,
            shadowElevation = cardElevation
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "LydraCast v${BuildConfig.VERSION_NAME}",
                    fontSize = 9.sp,
                    color = if (isDark) Color(0xFF444444) else Color(0xFFBBBBBB)
                )
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFF3B6D11).copy(alpha = 0.12f),
                    border = BorderStroke(0.5.dp, Color(0xFF3B6D11).copy(alpha = 0.3f))
                ) {
                    Text(
                        text = "Actualizado",
                        fontSize = 8.sp,
                        color = Color(0xFF5A9E2A),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun ProfileLogoutButton(
    onSignOut: () -> Unit
) {
    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onSignOut),
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.error.copy(alpha = 0.05f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(34.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Logout,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                    tint = MaterialTheme.colorScheme.error
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = "Terminar sessão",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
internal fun ProfileGuestSignInCard(
    isDark: Boolean,
    cardColor: Color,
    isSigningIn: Boolean,
    onSignInClick: () -> Unit
) {
    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = cardColor
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(CleanPrimary.copy(alpha = 0.12f))
                        .border(0.5.dp, CleanPrimary.copy(alpha = 0.25f), RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Person,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = CleanPrimary
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "Bem-vindo ao LydraCast",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (isDark) Color.White else Color(0xFF1A0A06),
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = "Inicia sessão para sincronizar o teu histórico e preferências em todos os dispositivos.",
                    fontSize = 10.sp,
                    color = CleanTextSecondary,
                    textAlign = TextAlign.Center,
                    lineHeight = 15.sp
                )

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    enabled = !isSigningIn,
                    colors = ButtonDefaults.buttonColors(containerColor = CleanPrimary),
                    onClick = onSignInClick
                ) {
                    if (isSigningIn) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "A iniciar sessão...",
                            fontSize = 11.sp,
                            color = Color.White,
                            fontWeight = FontWeight.Medium
                        )
                    } else {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AccountCircle,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = Color.White
                            )
                            Text(
                                text = "Entrar com Google",
                                fontSize = 11.sp,
                                color = Color.White,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

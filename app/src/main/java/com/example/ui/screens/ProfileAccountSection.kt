package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.data.repository.CloudSyncStatus
import com.example.ui.theme.CleanOutline
import com.example.ui.theme.CleanPrimary
import com.example.ui.theme.CleanTextPrimary
import com.example.ui.theme.CleanTextSecondary
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val SyncSuccessColor = Color(0xFF2E7D32)
private val SyncOfflineColor = Color(0xFFB45309)

private fun formatLastSyncLabel(syncStatus: CloudSyncStatus, lastSyncedAtMs: Long?): String {
    return when (syncStatus) {
        CloudSyncStatus.SYNCING -> "A sincronizar com a cloud..."
        CloudSyncStatus.OFFLINE -> "Sem ligação · alterações guardadas localmente"
        CloudSyncStatus.ERROR -> "Erro ao sincronizar · toque para tentar"
        CloudSyncStatus.LOCAL -> "Apenas neste dispositivo"
        CloudSyncStatus.SYNCED -> {
            if (lastSyncedAtMs != null && lastSyncedAtMs > 0L) {
                val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(lastSyncedAtMs))
                "Sincronizado às $time"
            } else {
                "Sincronização ativa"
            }
        }
    }
}

@Composable
internal fun ProfileAccountDetailsCard(
    email: String,
    syncStatus: CloudSyncStatus,
    lastSyncedAtMs: Long?,
    cardColor: Color,
    borderColor: Color,
    cardElevation: Dp,
    onSyncNowClick: () -> Unit
) {
    val errorColor = MaterialTheme.colorScheme.error
    val statusColor = when (syncStatus) {
        CloudSyncStatus.SYNCED -> SyncSuccessColor
        CloudSyncStatus.SYNCING -> CleanPrimary
        CloudSyncStatus.OFFLINE -> SyncOfflineColor
        CloudSyncStatus.ERROR -> errorColor
        CloudSyncStatus.LOCAL -> CleanTextSecondary
    }
    val statusBadgeText = when (syncStatus) {
        CloudSyncStatus.SYNCED -> "Sincronizado"
        CloudSyncStatus.SYNCING -> "A sincronizar"
        CloudSyncStatus.OFFLINE -> "Offline"
        CloudSyncStatus.ERROR -> "Erro"
        CloudSyncStatus.LOCAL -> "Local"
    }
    val statusIcon = when (syncStatus) {
        CloudSyncStatus.SYNCED -> Icons.Filled.CloudDone
        CloudSyncStatus.SYNCING -> Icons.Filled.CloudSync
        CloudSyncStatus.OFFLINE -> Icons.Filled.CloudOff
        CloudSyncStatus.ERROR -> Icons.Filled.ErrorOutline
        CloudSyncStatus.LOCAL -> Icons.Filled.Sync
    }
    val subtitle = remember(syncStatus, lastSyncedAtMs) {
        formatLastSyncLabel(syncStatus, lastSyncedAtMs)
    }

    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = cardColor,
            border = BorderStroke(0.5.dp, borderColor),
            shadowElevation = cardElevation
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(CleanPrimary.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AccountCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = CleanPrimary
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Conta Google",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CleanTextPrimary
                        )
                        Text(
                            text = email,
                            fontSize = 12.sp,
                            color = CleanTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                HorizontalDivider(
                    color = borderColor,
                    thickness = 0.5.dp,
                    modifier = Modifier.padding(start = 60.dp)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 58.dp)
                        .testTag("profile_sync_now_row")
                        .clickable(
                            enabled = syncStatus != CloudSyncStatus.SYNCING,
                            onClick = onSyncNowClick
                        )
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(statusColor.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (syncStatus == CloudSyncStatus.SYNCING) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                color = CleanPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = statusIcon,
                                contentDescription = statusBadgeText,
                                modifier = Modifier.size(18.dp),
                                tint = statusColor
                            )
                        }
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Sincronização cloud",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = CleanTextPrimary
                        )
                        Text(
                            text = subtitle,
                            fontSize = 12.sp,
                            color = CleanTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = statusColor.copy(alpha = 0.12f),
                        border = BorderStroke(0.5.dp, statusColor.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(statusColor)
                            )
                            Text(
                                text = statusBadgeText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = statusColor,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ProfileVersionCard(
    cardColor: Color,
    borderColor: Color,
    cardElevation: Dp
) {
    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            color = cardColor,
            border = BorderStroke(0.5.dp, borderColor),
            shadowElevation = cardElevation
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "LydraCast",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = CleanTextPrimary
                )
                Text(
                    text = "Versão ${BuildConfig.VERSION_NAME}",
                    fontSize = 12.sp,
                    color = CleanTextSecondary
                )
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
                .heightIn(min = 48.dp)
                .testTag("profile_sign_out_button")
                .clickable(onClick = onSignOut),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.error.copy(alpha = 0.08f),
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.25f))
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Logout,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.error
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Terminar sessão",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
internal fun ProfileGuestSignInCard(
    cardColor: Color,
    borderColor: Color,
    cardElevation: Dp,
    isSigningIn: Boolean,
    onSignInClick: () -> Unit
) {
    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = cardColor,
            border = BorderStroke(0.5.dp, borderColor),
            shadowElevation = cardElevation
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 22.dp),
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

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Sincronize entre dispositivos",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = CleanTextPrimary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "Inicie sessão com Google para retomar episódios onde parou entre o Android e a Web.",
                    fontSize = 12.5.sp,
                    color = CleanTextSecondary,
                    textAlign = TextAlign.Center,
                    lineHeight = 18.sp
                )

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("profile_google_signin_button"),
                    shape = RoundedCornerShape(12.dp),
                    enabled = !isSigningIn,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CleanPrimary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    onClick = onSignInClick
                ) {
                    if (isSigningIn) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "A iniciar sessão...",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.AccountCircle,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Entrar com Google",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

package com.deep.musicplayer

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.deep.musicplayer.ui.applemusic.GlassCard
import com.deep.musicplayer.ui.applemusic.GlassDialogSurface
import com.deep.musicplayer.ui.applemusic.GlassTier
import com.deep.musicplayer.ui.applemusic.LocalAppGlassAccent
import com.deep.musicplayer.ui.applemusic.appGlass
import kotlinx.coroutines.launch

@Composable
fun AppUpdateDialog(
    updateInfo: AppUpdateInfo,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accent = LocalAppGlassAccent.current
    val readyGreen = Color(0xFF1ED760)

    var isDownloading by remember { mutableStateOf(false) }
    var isDownloaded by remember {
        mutableStateOf(AppUpdateManager.isApkDownloaded(context, updateInfo.latestVersionName))
    }
    var downloadProgress by remember { mutableFloatStateOf(0f) }

    Dialog(
        onDismissRequest = { if (!isDownloading) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !isDownloading,
            dismissOnClickOutside = !isDownloading
        )
    ) {
        GlassDialogSurface(
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .padding(vertical = 24.dp)
        ) {
            // Centered Header
            Text(
                text = "Software Update",
                fontWeight = FontWeight.ExtraBold,
                fontSize = 22.sp,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(4.dp))

            val safeProgress = downloadProgress.coerceIn(0f, 1f)
            Text(
                text = when {
                    isDownloaded -> "Ready to install ${updateInfo.latestVersionName}"
                    isDownloading -> "Downloading Lyra ${updateInfo.latestVersionName} (${(safeProgress * 100).toInt()}%)..."
                    else -> "Version ${updateInfo.latestVersionName} is available"
                },
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = if (isDownloaded) readyGreen else Color.White.copy(alpha = 0.68f),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(14.dp))

            if (isDownloading || isDownloaded) {
                LinearProgressIndicator(
                    progress = { if (isDownloaded) 1f else safeProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape),
                    color = readyGreen,
                    trackColor = Color.White.copy(alpha = 0.14f)
                )
                Spacer(modifier = Modifier.height(16.dp))
            } else {
                HorizontalDivider(color = Color.White.copy(alpha = 0.10f), thickness = 0.5.dp)
                Spacer(modifier = Modifier.height(14.dp))
            }

            // Scrollable Changelog Body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(weight = 1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.Start
            ) {
                // Tinted Glass Release Banner
                val bannerShape = RoundedCornerShape(20.dp)
                val glowColor = if (isDownloaded) readyGreen else accent
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .appGlass(shape = bannerShape, tier = GlassTier.SUBTLE, sampleBackdrop = false)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    glowColor.copy(alpha = 0.24f),
                                    Color.Transparent
                                )
                            ),
                            shape = bannerShape
                        )
                        .padding(16.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.app_logo_mark),
                            contentDescription = "Lyra Logo",
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .border(0.85.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Lyra Music",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(glowColor.copy(alpha = 0.22f))
                                        .border(0.5.dp, glowColor.copy(alpha = 0.45f), CircleShape)
                                        .padding(horizontal = 9.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = updateInfo.latestVersionName,
                                        color = if (isDownloaded) readyGreen else Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp
                                    )
                                }
                                Text(
                                    text = if (updateInfo.releaseNotes.contains("hotfix", ignoreCase = true)) "Hotfix" else "Release",
                                    color = Color.White.copy(alpha = 0.62f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "What's new",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = Color.White
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                GlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Text(
                        text = updateInfo.releaseNotes.ifBlank { "Performance improvements and bug fixes." },
                        fontSize = 13.5.sp,
                        lineHeight = 21.sp,
                        color = Color.White.copy(alpha = 0.88f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Pill Action Buttons
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when {
                    isDownloaded -> {
                        Button(
                            onClick = {
                                val installed = AppUpdateManager.installDownloadedApk(
                                    context = context,
                                    versionName = updateInfo.latestVersionName
                                )
                                if (!installed) {
                                    Toast.makeText(context, "Installer failed. Opening browser...", Toast.LENGTH_SHORT).show()
                                    AppUpdateManager.openDownloadUrl(context, updateInfo.downloadUrl)
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = readyGreen,
                                contentColor = Color.Black
                            )
                        ) {
                            Icon(Icons.Rounded.CheckCircle, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Install Now", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                    }

                    isDownloading -> {
                        Button(
                            onClick = {},
                            enabled = false,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                disabledContainerColor = Color.White.copy(alpha = 0.14f),
                                disabledContentColor = Color.White.copy(alpha = 0.72f)
                            )
                        ) {
                            Text("Downloading (${(safeProgress * 100).toInt()}%)...", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                    }

                    else -> {
                        Button(
                            onClick = {
                                isDownloading = true
                                scope.launch {
                                    AppUpdateManager.downloadUpdateApk(
                                        context = context,
                                        url = updateInfo.downloadUrl,
                                        versionName = updateInfo.latestVersionName,
                                        onProgress = { p -> downloadProgress = p.coerceIn(0f, 1f) },
                                        onComplete = { success ->
                                            isDownloading = false
                                            if (success) {
                                                isDownloaded = true
                                                AppUpdateManager.installDownloadedApk(
                                                    context = context,
                                                    versionName = updateInfo.latestVersionName
                                                )
                                            } else {
                                                Toast.makeText(context, "Download failed. Opening browser...", Toast.LENGTH_SHORT).show()
                                                AppUpdateManager.openDownloadUrl(context, updateInfo.downloadUrl)
                                            }
                                        }
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = Color.Black
                            )
                        ) {
                            Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Update Now", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                    }
                }

                if (!isDownloading) {
                    TextButton(
                        onClick = onDismiss,
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth().height(42.dp)
                    ) {
                        Text(
                            text = "Later",
                            color = Color.White.copy(alpha = 0.68f),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
    }
}

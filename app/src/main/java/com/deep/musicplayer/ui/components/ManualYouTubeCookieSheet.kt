package com.deep.musicplayer.ui.components

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deep.musicplayer.data.innertube.InnerTubeEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Circular Key button to place in your Profile / Account / Settings top bar or card. */
@Composable
fun YouTubeCookieKeyButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    IconButton(
        onClick = onClick,
        modifier = modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.08f))
            .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
    ) {
        Icon(
            imageVector = Icons.Rounded.Key,
            contentDescription = "Manual YouTube Login (SAPISID)",
            tint = Color(0xFFFF2D46),
            modifier = Modifier.size(20.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualYouTubeCookieSheet(
    onDismiss: () -> Unit,
    onAuthenticated: (cookieHeader: String, accountName: String?) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var cookieInput by remember { mutableStateOf(InnerTubeEngine.cookie.orEmpty()) }
    var showGuide by remember { mutableStateOf(false) }
    var isValidating by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val ytRed = Color(0xFFFF0033)
    val canSubmit = cookieInput.trim().isNotEmpty() && !isValidating

    ModalBottomSheet(
        onDismissRequest = { if (!isValidating) onDismiss() },
        sheetState = sheetState,
        containerColor = Color(0xFF1F1F21),
        contentColor = Color.White,
        dragHandle = {
            BottomSheetDefaults.DragHandle(color = Color.White.copy(alpha = 0.45f))
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(ytRed),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayCircle,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Manual YouTube Login",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        lineHeight = 24.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Authenticate via your browser session cookies",
                        fontSize = 13.sp,
                        color = Color.White.copy(alpha = 0.65f),
                        lineHeight = 17.sp
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(ytRed.copy(alpha = 0.16f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "Cookie",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFFF4D5E)
                    )
                }
            }

            // 2. Info Banner Card
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF161618))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = ytRed,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Paste your YouTube Music session cookies (with SAPISID). Useful when Google blocks embedded WebView log-ins.",
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = Color.White.copy(alpha = 0.78f)
                )
            }

            // 3. Input Field + Paste Button
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "YouTube Cookie String / SAPISID",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White.copy(alpha = 0.90f)
                )

                OutlinedTextField(
                    value = cookieInput,
                    onValueChange = {
                        cookieInput = it
                        errorText = null
                    },
                    placeholder = {
                        Text(
                            text = "Paste cookie header (e.g. HSID=...; SAPISID=...; SID=...)",
                            fontSize = 13.sp,
                            color = Color.White.copy(alpha = 0.45f)
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Key,
                            contentDescription = null,
                            tint = ytRed
                        )
                    },
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                val rawPasted = clipboard.getText()?.text.orEmpty()
                                val pasted = rawPasted
                                    .replace(Regex("""(?i)^cookie\s*:\s*"""), "")
                                    .replace("\r", "")
                                    .replace("\n", "")
                                    .trim()
                                if (pasted.isNotEmpty()) {
                                    cookieInput = pasted
                                    errorText = null
                                } else {
                                    Toast.makeText(context, "Clipboard is empty", Toast.LENGTH_SHORT).show()
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentPaste,
                                contentDescription = "Paste from clipboard",
                                tint = Color.White.copy(alpha = 0.78f)
                            )
                        }
                    },
                    minLines = 3,
                    maxLines = 5,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ytRed.copy(alpha = 0.85f),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.22f),
                        focusedContainerColor = Color(0xFF1A1A1C),
                        unfocusedContainerColor = Color(0xFF1A1A1C),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        cursorColor = ytRed
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                if (errorText != null) {
                    Text(
                        text = errorText!!,
                        fontSize = 12.sp,
                        color = Color(0xFFFF5C6C)
                    )
                }
            }

            // 4. Expandable Help Section
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF161618))
                    .clickable { showGuide = !showGuide }
                    .padding(horizontal = 14.dp, vertical = 13.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.HelpOutline,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.80f),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "How to extract YouTube Music cookies",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.88f),
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = if (showGuide) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.70f)
                    )
                }

                AnimatedVisibility(visible = showGuide) {
                    Text(
                        text = "1. Open music.youtube.com in Chrome/Edge and sign in.\n" +
                            "2. Open DevTools (F12) → Network tab → filter by 'browse'.\n" +
                            "3. Click any request → Request Headers → copy the full 'cookie' value (must include SAPISID).",
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                        color = Color.White.copy(alpha = 0.65f),
                        modifier = Modifier.padding(top = 10.dp)
                    )
                }
            }

            // 5. Bottom Buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isValidating,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                    modifier = Modifier
                        .weight(0.9f)
                        .height(48.dp)
                ) {
                    Text(
                        text = "Cancel",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Button(
                    onClick = {
                        val cleaned = cookieInput
                            .replace(Regex("""(?i)^cookie\s*:\s*"""), "")
                            .replace("\r", "")
                            .replace("\n", "")
                            .trim()

                        val hasSapisid = InnerTubeEngine.hasSapisidCookie(cleaned)

                        if (!hasSapisid) {
                            errorText = "Cookie must include a SAPISID, APISID, or secure SAPISID cookie."
                            return@Button
                        }

                        isValidating = true
                        errorText = null
                        val previousCookie = InnerTubeEngine.cookie

                        scope.launch {
                            InnerTubeEngine.cookie = cleaned
                            val accountName = withContext(Dispatchers.IO) {
                                runCatching { InnerTubeEngine.fetchAccountName() }.getOrNull()
                            }
                            isValidating = false
                            if (!accountName.isNullOrBlank()) {
                                onAuthenticated(cleaned, accountName)
                                onDismiss()
                            } else {
                                InnerTubeEngine.cookie = previousCookie
                                errorText = "Could not verify session. Make sure you pasted the full Cookie header."
                            }
                        }
                    },
                    enabled = canSubmit,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ytRed,
                        contentColor = Color.White,
                        disabledContainerColor = Color.White.copy(alpha = 0.14f),
                        disabledContentColor = Color.White.copy(alpha = 0.40f)
                    ),
                    modifier = Modifier
                        .weight(1.3f)
                        .height(48.dp)
                ) {
                    if (isValidating) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                    } else {
                        Text(
                            text = "Validate & Sign In",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

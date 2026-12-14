package com.deep.musicplayer.ui.lyrics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LyricAdjustBottomSheet(
    currentOffsetMs: Long,
    onOffsetChanged: (Long) -> Unit,
    onSearchLyrics: (title: String, artist: String) -> Unit,
    onDismiss: () -> Unit
) {
    var customTitle by remember { mutableStateOf("") }
    var customArtist by remember { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1C1C20),
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color.White.copy(0.4f)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 36.dp)
        ) {
            Text(
                text = "Adjust Lyrics Timing",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(16.dp))

            // Sync Stepper Row (±250ms)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(0.08f))
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { onOffsetChanged(currentOffsetMs - 250L) },
                    modifier = Modifier.clip(CircleShape).background(Color.White.copy(0.12f))
                ) {
                    Icon(Icons.Rounded.FastRewind, contentDescription = "Earlier 250ms", tint = Color.White)
                }

                Text(
                    text = "${if (currentOffsetMs >= 0) "+" else ""}${currentOffsetMs} ms",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )

                IconButton(
                    onClick = { onOffsetChanged(currentOffsetMs + 250L) },
                    modifier = Modifier.clip(CircleShape).background(Color.White.copy(0.12f))
                ) {
                    Icon(Icons.Rounded.FastForward, contentDescription = "Later 250ms", tint = Color.White)
                }
            }

            Spacer(Modifier.height(24.dp))
            Text(
                text = "Manual Lyrics Search",
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = customTitle,
                onValueChange = { customTitle = it },
                label = { Text("Song Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Color.White,
                    unfocusedBorderColor = Color.White.copy(0.3f)
                )
            )

            Spacer(Modifier.height(8.dp))

            OutlinedTextField(
                value = customArtist,
                onValueChange = { customArtist = it },
                label = { Text("Artist") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Color.White,
                    unfocusedBorderColor = Color.White.copy(0.3f)
                )
            )

            Spacer(Modifier.height(16.dp))

            Button(
                onClick = {
                    if (customTitle.isNotBlank()) {
                        onSearchLyrics(customTitle, customArtist)
                        onDismiss()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White)
            ) {
                Icon(Icons.Rounded.Search, contentDescription = null, tint = Color.Black)
                Spacer(Modifier.width(8.dp))
                Text("Fetch Lyrics", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }
    }
}

package com.deep.musicplayer.widget

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.*
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.*
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.layout.*
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.deep.musicplayer.MainActivity
import com.deep.musicplayer.R
import java.io.File

private val ActionCmdKey = ActionParameters.Key<String>("cmd")

class LyraNowPlayingWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefs = context.getSharedPreferences("lyra_widget_state", Context.MODE_PRIVATE)
        val title = prefs.getString("title", "Not Playing").orEmpty()
        val artist = prefs.getString("artist", "Tap to open Lyra").orEmpty()
        val isPlaying = prefs.getBoolean("is_playing", false)
        val artPath = prefs.getString("art_file", null)
        val artBitmap = artPath?.let { File(it) }?.takeIf { it.exists() }?.let {
            runCatching { BitmapFactory.decodeFile(it.absolutePath) }.getOrNull()
        }

        provideContent {
            Row(
                modifier = GlanceModifier
                    .fillMaxSize()
                    .cornerRadius(24.dp)
                    .background(ColorProvider(Color(0xFF000000)))
                    .clickable(actionStartActivity<MainActivity>())
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Album Art Thumbnail
                if (artBitmap != null) {
                    Image(
                        provider = ImageProvider(artBitmap),
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = GlanceModifier
                            .size(52.dp)
                            .cornerRadius(12.dp),
                    )
                } else {
                    Box(
                        modifier = GlanceModifier
                            .size(52.dp)
                            .cornerRadius(12.dp)
                            .background(ColorProvider(Color(0xFF18181D))),
                    ) {}
                }

                Spacer(GlanceModifier.width(12.dp))

                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(
                        text = title,
                        maxLines = 1,
                        style = TextStyle(
                            color = ColorProvider(Color.White),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    Spacer(GlanceModifier.height(2.dp))
                    Text(
                        text = artist,
                        maxLines = 1,
                        style = TextStyle(
                            color = ColorProvider(Color(0xB3FFFFFF)),
                            fontSize = 12.sp,
                        ),
                    )
                }

                Spacer(GlanceModifier.width(6.dp))

                // Prev / Play-Pause / Next Controls
                WidgetTransportIcon(R.drawable.ic_skip_previous, "Previous", "PREV")
                Spacer(GlanceModifier.width(4.dp))
                WidgetTransportIcon(
                    resId = if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play_arrow,
                    desc = if (isPlaying) "Pause" else "Play",
                    cmd = "PLAY_PAUSE",
                    highlighted = true,
                )
                Spacer(GlanceModifier.width(4.dp))
                WidgetTransportIcon(R.drawable.ic_skip_next, "Next", "NEXT")
            }
        }
    }

    @Composable
    private fun WidgetTransportIcon(
        resId: Int,
        desc: String,
        cmd: String,
        highlighted: Boolean = false,
    ) {
        Box(
            modifier = GlanceModifier
                .size(if (highlighted) 38.dp else 34.dp)
                .cornerRadius(19.dp)
                .background(
                    ColorProvider(if (highlighted) Color.White else Color(0x1FFFFFFF))
                )
                .clickable(
                    actionRunCallback<LyraWidgetControlAction>(
                        actionParametersOf(ActionCmdKey to cmd)
                    )
                ),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                provider = ImageProvider(resId),
                contentDescription = desc,
                colorFilter = ColorFilter.tint(
                    ColorProvider(if (highlighted) Color.Black else Color.White)
                ),
                modifier = GlanceModifier.size(20.dp),
            )
        }
    }
}

class LyraWidgetControlAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val cmd = parameters[ActionCmdKey] ?: return
        val intent = Intent("com.deep.musicplayer.WIDGET_ACTION").apply {
            setPackage(context.packageName)
            putExtra("cmd", cmd)
        }
        context.sendBroadcast(intent)
    }
}

class LyraNowPlayingWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = LyraNowPlayingWidget()
}

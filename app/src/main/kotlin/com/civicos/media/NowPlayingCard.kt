package com.civicos.media

import android.os.SystemClock
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.civicos.core.designsystem.CivicButton
import com.civicos.core.designsystem.CivicCard
import com.civicos.core.designsystem.CivicTheme
import com.civicos.core.designsystem.LinearMeter
import com.civicos.core.designsystem.contentOn
import kotlinx.coroutines.delay

/** Tarjeta "Ahora suena" (inicio y pantalla de música). */
@Composable
fun NowPlayingCard(
    nowPlaying: NowPlaying?,
    hasPermission: Boolean,
    onRequestPermission: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onOpenSource: () -> Unit,
    modifier: Modifier = Modifier,
    large: Boolean = false,
) {
    val colors = CivicTheme.colors
    val artSize: Dp = if (large) 300.dp else 120.dp
    CivicCard(modifier, padding = 16.dp, neon = !large) {
        when {
            !hasPermission -> {
                Text("Música", color = colors.text, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text("Dale acceso para ver y controlar lo que suena.", color = colors.secondaryText, fontSize = 17.sp)
                Spacer(Modifier.weight(1f))
                CivicButton("Permitir acceso", onClick = onRequestPermission, icon = Icons.Outlined.MusicNote)
            }
            nowPlaying == null -> {
                Row(Modifier.fillMaxHeight(), verticalAlignment = Alignment.CenterVertically) {
                    ArtPlaceholder(artSize)
                    Spacer(Modifier.width(18.dp))
                    Column {
                        Text("Nada sonando", color = colors.text, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
                        Text("Pon música en cualquier app y la controlas aquí", color = colors.secondaryText, fontSize = 18.sp)
                    }
                }
            }
            else -> {
                var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
                LaunchedEffect(nowPlaying.isPlaying) {
                    while (nowPlaying.isPlaying) {
                        now = SystemClock.elapsedRealtime()
                        delay(1_000)
                    }
                }
                val position = nowPlaying.currentPositionMs(now)
                val duration = nowPlaying.durationMs
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val art = nowPlaying.art
                    if (art != null) {
                        Image(
                            art, contentDescription = null, contentScale = ContentScale.Crop,
                            modifier = Modifier.size(artSize).clip(RoundedCornerShape(8.dp)).clickable(onClick = onOpenSource),
                        )
                    } else {
                        Box(Modifier.clickable(onClick = onOpenSource)) { ArtPlaceholder(artSize) }
                    }
                    Spacer(Modifier.width(18.dp))
                    Column(Modifier.weight(1f)) {
                        Text(nowPlaying.title ?: "Sin título", color = colors.text, fontSize = if (large) 34.sp else 24.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(nowPlaying.artist ?: "", color = colors.secondaryText, fontSize = if (large) 24.sp else 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(10.dp))
                        LinearMeter(
                            if (position != null && duration != null && duration > 0) position.toFloat() / duration else null,
                            colors.primary, height = 6.dp,
                        )
                        if (position != null && duration != null) {
                            Text("${formatMs(position)} / ${formatMs(duration)}", color = colors.secondaryText, fontSize = 15.sp, modifier = Modifier.align(Alignment.End))
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                            ControlButton(Icons.Filled.SkipPrevious, "Anterior", onPrevious, if (large) 64.dp else 52.dp)
                            ControlButton(if (nowPlaying.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Reproducir/pausa", onPlayPause, if (large) 84.dp else 60.dp, primary = true)
                            ControlButton(Icons.Filled.SkipNext, "Siguiente", onNext, if (large) 64.dp else 52.dp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtPlaceholder(size: Dp) {
    val colors = CivicTheme.colors
    Box(Modifier.size(size).clip(RoundedCornerShape(8.dp)).background(colors.cardElevated), contentAlignment = Alignment.Center) {
        Icon(Icons.Outlined.MusicNote, null, tint = colors.secondaryText, modifier = Modifier.size(size / 2))
    }
}

@Composable
private fun ControlButton(icon: ImageVector, description: String, onClick: () -> Unit, size: Dp, primary: Boolean = false) {
    val colors = CivicTheme.colors
    Box(
        Modifier.size(size).clip(CircleShape)
            .background(if (primary) colors.primary else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = if (primary) contentOn(colors.primary) else colors.text, modifier = Modifier.size(size * 0.62f))
    }
}

private fun formatMs(ms: Long): String {
    val total = ms / 1000
    return "%d:%02d".format(total / 60, total % 60)
}

package com.civicos.media

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.civicos.launcher.LauncherViewModel

@Composable
fun MediaScreen(launcher: LauncherViewModel) {
    val nowPlaying by launcher.nowPlaying.collectAsStateWithLifecycle()
    val hasPermission by launcher.hasMediaPermission.collectAsStateWithLifecycle()
    NowPlayingCard(
        nowPlaying = nowPlaying,
        hasPermission = hasPermission,
        onRequestPermission = launcher::openMediaPermission,
        onPlayPause = launcher::playPause,
        onNext = launcher::next,
        onPrevious = launcher::previous,
        onOpenSource = launcher::openMediaSource,
        modifier = Modifier.fillMaxSize(),
        large = true,
    )
}

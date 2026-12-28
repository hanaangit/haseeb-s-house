package com.example.ui

import android.net.Uri
import android.view.LayoutInflater
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.R
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos

private const val VIDEO_FADE_IN_MS = 1150f
private const val VIDEO_FADE_OUT_MS = 1550f

private fun cosineEase(t: Float): Float {
    val c = t.coerceIn(0f, 1f)
    return ((1.0 - cos(c * PI)) * 0.5).toFloat()
}

/**
 * Full-screen TV tape video overlay displaying TAPE"haseeb's background" (1280x720 60 fps).
 * Uses RESIZE_MODE_FIT over pure black so aspect ratio is identical across every phone
 * and tablet with zero stretching or cropping.
 * Applies smooth cosine visual & audio fade-in at start and fade-out before the video ends.
 */
@OptIn(UnstableApi::class)
@Composable
fun TvVideoOverlay(
    onFinished: () -> Unit
) {
    // Keep playback uninterrupted while tape runs; back button is swallowed until video ends.
    BackHandler { }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnFinished by rememberUpdatedState(onFinished)
    var hasFinished by remember { mutableStateOf(false) }
    var isPlayerReady by remember { mutableStateOf(false) }
    // 1f = full black veil on top of video, 0f = full video visible
    var blackVeilAlpha by remember { mutableFloatStateOf(1f) }

    fun finishOnce() {
        if (!hasFinished) {
            hasFinished = true
            blackVeilAlpha = 1f
            currentOnFinished()
        }
    }

    val exoPlayer = remember(context) {
        val rawUri: Uri = Uri.parse("android.resource://${context.packageName}/${R.raw.haseebs_background}")
        ExoPlayer.Builder(context).build().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true
            )
            volume = 0f
            setMediaItem(MediaItem.fromUri(rawUri))
            repeatMode = Player.REPEAT_MODE_OFF
            playWhenReady = true
            prepare()
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                when (playbackState) {
                    Player.STATE_READY -> isPlayerReady = true
                    Player.STATE_ENDED -> {
                        exoPlayer.volume = 0f
                        blackVeilAlpha = 1f
                        finishOnce()
                    }
                    else -> Unit
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                exoPlayer.volume = 0f
                blackVeilAlpha = 1f
                finishOnce()
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Smooth cosine audio + visual fade-in and fade-out synced to exact ExoPlayer playback position.
    LaunchedEffect(exoPlayer, isPlayerReady) {
        if (!isPlayerReady) return@LaunchedEffect
        while (!hasFinished) {
            val posMs = exoPlayer.currentPosition.coerceAtLeast(0L).toFloat()
            val durMs = exoPlayer.duration
            val fadeInGain = cosineEase(posMs / VIDEO_FADE_IN_MS)
            val fadeOutGain = if (durMs != C.TIME_UNSET && durMs > 2000L) {
                val remainingMs = (durMs.toFloat() - posMs).coerceAtLeast(0f)
                cosineEase(remainingMs / VIDEO_FADE_OUT_MS)
            } else {
                1f
            }
            val combinedGain = minOf(fadeInGain, fadeOutGain).coerceIn(0f, 1f)
            exoPlayer.volume = combinedGain
            blackVeilAlpha = 1f - combinedGain
            delay(20L)
        }
    }

    DisposableEffect(lifecycleOwner, exoPlayer) {
        var resumeOnReturn = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    resumeOnReturn = exoPlayer.isPlaying || exoPlayer.playWhenReady
                    exoPlayer.pause()
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (resumeOnReturn && !hasFinished) {
                        exoPlayer.play()
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { ctx ->
                val inflated = LayoutInflater.from(ctx)
                    .inflate(R.layout.view_intro_player, null, false) as PlayerView
                inflated.apply {
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    useController = false
                    player = exoPlayer
                }
            },
            update = { view ->
                if (view.player !== exoPlayer) {
                    view.player = exoPlayer
                }
                view.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
            },
            onRelease = { view ->
                view.player = null
            },
            modifier = Modifier.fillMaxSize()
        )
        // Smooth black fade curtain over the video for pop-free entry & exit
        if (blackVeilAlpha > 0.004f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = blackVeilAlpha.coerceIn(0f, 1f)))
            )
        }
    }
}

package com.example.ui

import android.net.Uri
import android.view.LayoutInflater
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import com.example.ui.theme.AmberGlow
import com.example.ui.theme.BoneParchment
import com.example.ui.theme.ManorCharcoal
import com.example.ui.theme.OxidizedIronBorder
import com.example.ui.theme.RivetBronze
import com.example.ui.theme.WaxSealCrimson
import kotlinx.coroutines.delay
import kotlin.math.ceil

@OptIn(UnstableApi::class)
@Composable
fun IntroVideoScreen(
    onFinishedOrSkipped: () -> Unit
) {
    // Prevent accidental back button dismiss during cinematic intro
    BackHandler(enabled = true) {}

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnComplete by rememberUpdatedState(onFinishedOrSkipped)

    var hasFinished by remember { mutableStateOf(false) }
    var videoClosing by remember { mutableStateOf(false) }
    var videoFirstFrameReady by remember { mutableStateOf(false) }
    fun completeOnce() {
        if (!hasFinished) {
            hasFinished = true
            videoClosing = true
        }
    }
    LaunchedEffect(videoClosing) {
        if (videoClosing) {
            delay(170L)
            currentOnComplete()
        }
    }

    var elapsedVideoMs by remember { mutableLongStateOf(0L) }
    var isHoldingSkip by remember { mutableStateOf(false) }
    var holdProgress by remember { mutableFloatStateOf(0f) }

    val exoPlayer = remember(context) {
        val rawUri: Uri = Uri.parse("android.resource://${context.packageName}/${R.raw.haseeb_intro}")
        ExoPlayer.Builder(context).build().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true
            )
            setMediaItem(MediaItem.fromUri(rawUri))
            repeatMode = Player.REPEAT_MODE_OFF
            playWhenReady = true
            prepare()
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                videoFirstFrameReady = true
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    completeOnce()
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                completeOnce()
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    DisposableEffect(lifecycleOwner, exoPlayer) {
        var resumeOnReturn = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    resumeOnReturn = exoPlayer.isPlaying || exoPlayer.playWhenReady
                    exoPlayer.pause()
                    isHoldingSkip = false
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

    // Track current playback position only until Skip button unlocks at 15 seconds
    LaunchedEffect(exoPlayer) {
        while (!hasFinished) {
            elapsedVideoMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            if (!videoFirstFrameReady && elapsedVideoMs > 100L) {
                videoFirstFrameReady = true
            }
            if (videoFirstFrameReady && elapsedVideoMs >= 15_000L) break
            delay(200L)
        }
    }

    // Smooth 5-second hold-to-skip progress & unwind animation
    LaunchedEffect(isHoldingSkip) {
        var lastNs = withFrameNanos { it }
        while (true) {
            val nowNs = withFrameNanos { it }
            val dt = ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0f, 0.1f)
            lastNs = nowNs

            if (isHoldingSkip) {
                holdProgress = (holdProgress + dt / 5.0f).coerceIn(0f, 1f)
                if (holdProgress >= 1f) {
                    exoPlayer.stop()
                    completeOnce()
                    break
                }
            } else {
                if (holdProgress <= 0f) break
                holdProgress = (holdProgress - dt * 2.5f).coerceAtLeast(0f)
            }
        }
    }

    val showSkipButton = elapsedVideoMs >= 15_000L && !videoClosing
    val holdScale by animateFloatAsState(
        targetValue = if (isHoldingSkip) 1.05f else 1.0f,
        animationSpec = androidx.compose.animation.core.spring(
            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
            stiffness = androidx.compose.animation.core.Spring.StiffnessMedium
        ),
        label = "skip_hold_scale"
    )
    val veilAlpha by animateFloatAsState(
        targetValue = if (!videoFirstFrameReady || videoClosing) 1f else 0f,
        animationSpec = tween(durationMillis = if (videoClosing) 160 else 240),
        label = "intro_curtain_alpha"
    )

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

        if (veilAlpha > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = veilAlpha))
            )
        }

        AnimatedVisibility(
            visible = showSkipButton,
            enter = fadeIn(tween(420)) + scaleIn(initialScale = 0.88f, animationSpec = tween(420)),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = 14.dp, end = 16.dp)
        ) {
            val remainingSec = ceil((1f - holdProgress) * 5f).toInt().coerceIn(1, 5)
            val skipShape = RoundedCornerShape(12.dp)
            Surface(
                shape = skipShape,
                color = ManorCharcoal.copy(alpha = 0.90f),
                modifier = Modifier
                    .scale(holdScale)
                    .height(50.dp)
                    .clip(skipShape)
                    .border(
                        width = if (isHoldingSkip) 1.8.dp else 1.2.dp,
                        color = if (isHoldingSkip) RivetBronze else OxidizedIronBorder,
                        shape = skipShape
                    )
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            isHoldingSkip = true
                            while (true) {
                                val event = awaitPointerEvent()
                                if (event.changes.none { it.pressed }) break
                            }
                            isHoldingSkip = false
                        }
                    }
                    .testTag("intro_skip_button")
            ) {
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    if (holdProgress > 0.005f) {
                        Canvas(modifier = Modifier.matchParentSize()) {
                            drawRect(
                                color = WaxSealCrimson.copy(alpha = 0.85f),
                                size = androidx.compose.ui.geometry.Size(
                                    width = size.width * holdProgress.coerceIn(0f, 1f),
                                    height = size.height
                                )
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                drawArc(
                                    color = BoneParchment.copy(alpha = 0.22f),
                                    startAngle = 0f,
                                    sweepAngle = 360f,
                                    useCenter = false,
                                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                                )
                                if (holdProgress > 0.005f) {
                                    drawArc(
                                        color = AmberGlow,
                                        startAngle = -90f,
                                        sweepAngle = 360f * holdProgress,
                                        useCenter = false,
                                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                                    )
                                }
                            }
                            Icon(
                                imageVector = Icons.Default.SkipNext,
                                contentDescription = "Hold to skip intro",
                                tint = if (isHoldingSkip) AmberGlow else BoneParchment,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        Text(
                            text = if (isHoldingSkip) "HOLD TO SKIP (${remainingSec}s)" else "HOLD TO SKIP (5s)",
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                            fontWeight = FontWeight.Bold,
                            color = BoneParchment,
                            letterSpacing = 0.8.sp
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                    }
                }
            }
        }
    }
}

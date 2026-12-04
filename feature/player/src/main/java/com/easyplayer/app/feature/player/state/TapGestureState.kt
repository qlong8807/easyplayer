package com.easyplayer.app.feature.player.state

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import com.easyplayer.app.core.model.DoubleTapGesture
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@UnstableApi
@Composable
fun rememberTapGestureState(
    player: Player,
    doubleTapGesture: DoubleTapGesture,
    seekIncrementMillis: Long,
    useLongPressGesture: Boolean,
    longPressSpeed: Float,
): TapGestureState {
    val coroutineScope = rememberCoroutineScope()

    // Keep ONE stable instance for the whole composition.
    //
    // The pointerInput gesture detectors in PlayerGestures capture this object when
    // their long-running coroutines are launched. Recreating the state whenever
    // preferences finish loading asynchronously (or when a new MediaController is
    // bound in ON_START) leaves those coroutines pointing at the very first instance,
    // which was built with the default preferences (useLongPressControls = false) and
    // an outdated player. The long-press speed gesture is then silently disabled, and
    // the on-screen speed indicator never appears because the UI reads the new instance.
    //
    // Create the state once and refresh its inputs on every composition instead, so
    // both the UI and the gesture coroutines always observe the current values.
    val state = remember {
        TapGestureState(
            player = player,
            doubleTapGesture = doubleTapGesture,
            seekIncrementMillis = seekIncrementMillis,
            useLongPressGesture = useLongPressGesture,
            longPressSpeed = longPressSpeed,
            coroutineScope = coroutineScope,
        )
    }

    SideEffect {
        state.update(
            player = player,
            doubleTapGesture = doubleTapGesture,
            seekIncrementMillis = seekIncrementMillis,
            useLongPressGesture = useLongPressGesture,
            longPressSpeed = longPressSpeed,
        )
    }

    return state
}

@Stable
class TapGestureState(
    private var player: Player,
    private var seekIncrementMillis: Long,
    private var useLongPressGesture: Boolean,
    longPressSpeed: Float,
    doubleTapGesture: DoubleTapGesture,
    private val coroutineScope: CoroutineScope,
    val interactionSource: MutableInteractionSource = MutableInteractionSource(),
) {
    var longPressSpeed by mutableFloatStateOf(longPressSpeed)
        private set

    var doubleTapGesture by mutableStateOf(doubleTapGesture)
        private set

    var seekMillis by mutableLongStateOf(0L)
    var isLongPressGestureInAction by mutableStateOf(false)

    private var resetJob: Job? = null
    private var currentSpeed: Float = player.playbackParameters.speed

    fun update(
        player: Player,
        doubleTapGesture: DoubleTapGesture,
        seekIncrementMillis: Long,
        useLongPressGesture: Boolean,
        longPressSpeed: Float,
    ) {
        this.player = player
        this.doubleTapGesture = doubleTapGesture
        this.seekIncrementMillis = seekIncrementMillis
        this.useLongPressGesture = useLongPressGesture
        this.longPressSpeed = longPressSpeed
    }

    fun handleDoubleTap(offset: Offset, size: IntSize) {
        if (!player.isCurrentMediaItemSeekable) return

        val action = when (doubleTapGesture) {
            DoubleTapGesture.FAST_FORWARD_AND_REWIND -> {
                val viewCenterX = size.width / 2
                when {
                    offset.x < viewCenterX -> DoubleTapAction.SEEK_BACKWARD
                    else -> DoubleTapAction.SEEK_FORWARD
                }
            }

            DoubleTapGesture.BOTH -> {
                val eventPositionX = offset.x / size.width
                when {
                    eventPositionX < 0.35 -> DoubleTapAction.SEEK_BACKWARD
                    eventPositionX > 0.65 -> DoubleTapAction.SEEK_FORWARD
                    else -> DoubleTapAction.PLAY_PAUSE
                }
            }

            DoubleTapGesture.PLAY_PAUSE -> DoubleTapAction.PLAY_PAUSE

            DoubleTapGesture.NONE -> return
        }

        when (action) {
            DoubleTapAction.SEEK_BACKWARD -> {
                player.seekTo(player.currentPosition - seekIncrementMillis)
                if (seekMillis > 0L) {
                    seekMillis = 0L
                }
                seekMillis -= seekIncrementMillis
                interactionSource.tryEmit(PressInteraction.Press(offset))
            }

            DoubleTapAction.SEEK_FORWARD -> {
                player.seekTo(player.currentPosition + seekIncrementMillis)
                if (seekMillis < 0L) {
                    seekMillis = 0L
                }
                seekMillis += seekIncrementMillis
                interactionSource.tryEmit(PressInteraction.Press(offset))
            }

            DoubleTapAction.PLAY_PAUSE -> {
                when (player.isPlaying) {
                    true -> player.pause()
                    false -> player.play()
                }
            }
        }
        resetDoubleTapSeekState()
    }

    fun handleLongPress(offset: Offset) {
        if (!useLongPressGesture) return
        // Guard against a repeated onLongPress callback for the same press.
        if (isLongPressGestureInAction) return
        // Do not require isPlaying: it is false while buffering, but the speed change
        // should still be applied and takes effect once playback resumes.
        val playbackState = player.playbackState
        if (playbackState == Player.STATE_IDLE || playbackState == Player.STATE_ENDED) return
        if (player.currentMediaItem == null) return

        currentSpeed = player.playbackParameters.speed
        isLongPressGestureInAction = true
        player.setPlaybackSpeed(longPressSpeed)
    }

    fun handleOnLongPressRelease() {
        if (isLongPressGestureInAction) {
            isLongPressGestureInAction = false
            player.setPlaybackSpeed(currentSpeed)
        }
    }

    private fun resetDoubleTapSeekState() {
        resetJob?.cancel()
        resetJob = coroutineScope.launch {
            delay(750.milliseconds)
            seekMillis = 0L
        }
    }
}

enum class DoubleTapAction {
    SEEK_BACKWARD,
    SEEK_FORWARD,
    PLAY_PAUSE,
}

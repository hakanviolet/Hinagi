/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package app.hinagi.sidebar

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/** The gap a lifted row would drop into: the edge of the row with this [key]. */
data class Gap(val key: Any, val below: Boolean)

/**
 * Lets rows be picked up with a long press and dropped between others.
 *
 * Nothing in the list changes until the row is let go, so rows may change sections, and thereby their keys.
 *
 * @param canLift Whether the row with a key can be picked up.
 * @param gapsAt Which edges of the row with a key others can be dropped at: false for its top, true for its bottom.
 * @param onDrop Called with the key of the row and where it was dropped.
 * @param onPress Called when a row is let go without having been moved.
 */
@Stable
class LiftState(
    private val list: LazyListState,
    private val haptics: HapticFeedback,
    private val touchSlop: Float,
) {
    internal var canLift: (Any) -> Boolean = { false }
    internal var gapsAt: (Any) -> List<Boolean> = { emptyList() }
    internal var onDrop: (Any, Gap) -> Unit = { _, _ -> }
    internal var onPress: (Any) -> Unit = {}

    /** The row that is off the ground, if any. */
    var liftedKey by mutableStateOf<Any?>(null)
        private set

    /** How far it is from where the list has it. */
    var shift by mutableFloatStateOf(0f)
        private set

    var gap by mutableStateOf<Gap?>(null)
        private set

    private var travelled = 0f

    internal fun lift(y: Float): Boolean {
        val row = list.layoutInfo.visibleItemsInfo.firstOrNull { y.toInt() in it.offset until it.offset + it.size }
        if (row == null || !canLift(row.key)) return false
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        liftedKey = row.key
        shift = 0f
        travelled = 0f
        gap = null
        return true
    }

    internal fun drag(by: Float) {
        shift += by
        travelled += abs(by)
        if (travelled > touchSlop) findGap()
    }

    internal fun release() {
        val key = liftedKey ?: return
        val target = gap
        reset()
        when {
            target != null -> onDrop(key, target)
            travelled <= touchSlop -> onPress(key)
        }
    }

    internal fun reset() {
        liftedKey = null
        gap = null
        shift = 0f
    }

    /** Scrolls the list while a row is held near its top or bottom. */
    internal suspend fun scrollAtEdges(reach: Float) {
        while (true) {
            withFrameNanos {}
            val row = liftedRow() ?: continue
            val top = row.offset + shift - list.layoutInfo.viewportStartOffset
            val bottom = list.layoutInfo.viewportEndOffset - (row.offset + shift + row.size)
            val speed =
                when {
                    travelled <= touchSlop -> 0f
                    top < reach -> (top - reach) / 4
                    bottom < reach -> (reach - bottom) / 4
                    else -> 0f
                }
            if (speed != 0f) {
                shift += list.scrollBy(speed)
                findGap()
            }
        }
    }

    private fun liftedRow(): LazyListItemInfo? =
        list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == liftedKey }

    private fun findGap() {
        val row = liftedRow() ?: return
        val center = row.offset + shift + row.size / 2f
        val nearest =
            list.layoutInfo.visibleItemsInfo
                .flatMap { other -> gapsAt(other.key).map { below -> other to below } }
                .minByOrNull { (other, below) -> abs(center - (other.offset + if (below) other.size else 0)) }
        val found = nearest?.let { (other, below) -> Gap(other.key, below) }?.takeIf { it.key != liftedKey }
        if (found != gap) {
            if (found != null) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            gap = found
        }
    }
}

@Composable
fun rememberLiftState(
    list: LazyListState,
    canLift: (Any) -> Boolean,
    gapsAt: (Any) -> List<Boolean>,
    onDrop: (Any, Gap) -> Unit,
    onPress: (Any) -> Unit,
): LiftState {
    val haptics = LocalHapticFeedback.current
    val touchSlop = LocalViewConfiguration.current.touchSlop
    val reach = with(LocalDensity.current) { 36.dp.toPx() }
    val state = remember(list, haptics, touchSlop) { LiftState(list, haptics, touchSlop) }
    state.canLift = canLift
    state.gapsAt = gapsAt
    state.onDrop = onDrop
    state.onPress = onPress
    if (state.liftedKey != null) LaunchedEffect(state) { state.scrollAtEdges(reach) }
    return state
}

/**
 * Goes on the list. Listens before the rows do, because once a row is lifted the rest of the gesture belongs to the
 * lift and must neither click nor scroll anything.
 */
fun Modifier.liftable(state: LiftState): Modifier =
    pointerInput(state) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val gaveUp =
                withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                    var change: PointerInputChange?
                    do {
                        change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id }
                    } while (
                        change != null &&
                            change.pressed &&
                            (change.position - down.position).getDistance() <= viewConfiguration.touchSlop
                    )
                    true
                } ?: false
            if (gaveUp || !state.lift(down.position.y)) return@awaitEachGesture

            var last = down.position.y
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id }
                    event.changes.forEach { it.consume() }
                    if (change == null || !change.pressed) break
                    state.drag(change.position.y - last)
                    last = change.position.y
                }
                state.release()
            } finally {
                state.reset()
            }
        }
    }

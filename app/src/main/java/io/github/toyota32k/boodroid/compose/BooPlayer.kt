package io.github.toyota32k.boodroid.compose

import android.util.TypedValue
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import io.github.toyota32k.lib.player.compose.PlayerZoomState
import io.github.toyota32k.lib.player.compose.VideoPlayer
import io.github.toyota32k.lib.player.compose.rememberPlayerZoomState
import io.github.toyota32k.lib.player.model.PlayerControllerModel
import kotlin.math.abs
import io.github.toyota32k.lib.player.R as PlayerR

/**
 * MainActivity のプレーヤー（Compose 版 VideoPlayer）
 *
 * View 版（VideoPlayerView + UtScaleGestureManager）と同じ操作にする。
 * - タップ：再生／一時停止
 * - ダブルタップ：拡大をリセット
 * - 長押し：[onLongPress]（セキュアモードの選択）
 * - 上下のフリック：[onFlickVertical]（down=true：下向き）。拡大中は無視する（パン操作と区別するため）。
 */
@Composable
fun BooPlayer(
    model: PlayerControllerModel,
    onLongPress: () -> Unit,
    onFlickVertical: (down: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val zoomState = rememberPlayerZoomState()
    // pointerInput はキーが変わらない限り作り直されないので、最新のコールバックを参照する
    val currentOnFlick by rememberUpdatedState(onFlickVertical)
    VideoPlayer(
        model = model,
        modifier = modifier
            .fillMaxSize()
            .verticalFlick(zoomState) { currentOnFlick(it) },
        zoomState = zoomState,
        panelBackground = panelBackgroundColor(),
        onTap = { model.playerModel.togglePlay() },
        onDoubleTap = { zoomState.reset() },
        onLongPress = { onLongPress() },
    )
}

/**
 * コントロールパネルの背景色
 * View 版と同じく、テーマの ampPanelBackgroundColor（themes.xml で surface_70 を指定している）を使う。
 */
@Composable
private fun panelBackgroundColor(): Color {
    val context = LocalContext.current
    val fallback = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)
    return remember(context, fallback) {
        val value = TypedValue()
        when {
            !context.theme.resolveAttribute(PlayerR.attr.ampPanelBackgroundColor, value, true) -> fallback
            value.type in TypedValue.TYPE_FIRST_COLOR_INT..TypedValue.TYPE_LAST_COLOR_INT -> Color(value.data)
            value.resourceId != 0 -> Color(ContextCompat.getColor(context, value.resourceId))
            else -> fallback
        }
    }
}

/**
 * 上下のフリックを検出する
 * 子（PlayerHost のタップ・拡大）の処理を妨げないよう、イベントは消費せず Initial パスで観察するだけにする。
 */
private fun Modifier.verticalFlick(zoomState: PlayerZoomState, onFlick: (down: Boolean) -> Unit): Modifier = this.then(
    Modifier.pointerInput(zoomState) {
        val minDistance = 48.dp.toPx()
        val minVelocity = 800.dp.toPx()     // px/s
        awaitPointerEventScope {
            while (true) {
                // 最初の指が触れるのを待つ
                var event = awaitPointerEvent(PointerEventPass.Initial)
                val down = event.changes.firstOrNull { it.pressed && !it.previousPressed } ?: continue
                val tracker = VelocityTracker()
                tracker.addPointerInputChange(down)
                val start: Offset = down.position
                var multiTouch = false
                var end: Offset = start
                while (true) {
                    event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.changes.count { it.pressed } > 1) multiTouch = true
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    tracker.addPointerInputChange(change)
                    end = change.position
                    if (!change.pressed) break
                }
                if (multiTouch || zoomState.isZoomed) continue
                val dx = end.x - start.x
                val dy = end.y - start.y
                val vy = tracker.calculateVelocity().y
                if (abs(dy) >= minDistance && abs(dy) > abs(dx) * 2 && abs(vy) >= minVelocity) {
                    onFlick(dy > 0)
                }
            }
        }
    }
)

package io.github.toyota32k.boodroid.compose

import android.util.TypedValue
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import io.github.toyota32k.lib.player.compose.VideoPlayer
import io.github.toyota32k.lib.player.compose.rememberPlayerZoomState
import io.github.toyota32k.lib.player.model.PlayerControllerModel
import io.github.toyota32k.utils.gesture.Direction
import io.github.toyota32k.lib.player.R as PlayerR

/**
 * MainActivity のプレーヤー（Compose 版 VideoPlayer）
 *
 * View 版（VideoPlayerView + UtScaleGestureManager）と同じ操作にする。
 * - タップ：再生／一時停止
 * - ダブルタップ：拡大をリセット
 * - 長押し：[onLongPress]（セキュアモードの選択）
 * - 上下のフリック：[onFlickVertical]（Direction.Start:上向き、End:下向き）
 */
@Composable
fun BooPlayer(
    model: PlayerControllerModel,
    onLongPress: () -> Unit,
    onFlickVertical: (Direction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val zoomState = rememberPlayerZoomState()
    VideoPlayer(
        model = model,
        modifier = modifier.fillMaxSize(),
        zoomState = zoomState,
        panelBackground = panelBackgroundColor(),
        onTap = { model.playerModel.togglePlay() },
        onDoubleTap = { zoomState.reset() },
        onLongPress = { onLongPress() },
        onFlickVertical = onFlickVertical,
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

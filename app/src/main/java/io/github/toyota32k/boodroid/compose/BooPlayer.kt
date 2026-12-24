package io.github.toyota32k.boodroid.compose

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.toyota32k.lib.player.compose.VideoPlayer
import io.github.toyota32k.lib.player.compose.rememberPlayerZoomState
import io.github.toyota32k.lib.player.model.PlayerControllerModel
import io.github.toyota32k.utils.gesture.Direction

/**
 * MainActivity のプレーヤー
 *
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
        panelBackground = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
        onTap = { model.playerModel.togglePlay() },
        onDoubleTap = { zoomState.reset() },
        onLongPress = { onLongPress() },
        onFlickVertical = onFlickVertical,
    )
}

package io.github.toyota32k.boodroid.compose.wallpaper

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize
import io.github.toyota32k.boodroid.R
import io.github.toyota32k.boodroid.compose.PanelIconButton
import io.github.toyota32k.boodroid.viewmodel.WallpaperViewModel

/**
 * 画像を表示し、ピンチ・ドラッグで切り抜く範囲を決める画面。タップするとツールバーを出し入れする。
 */
@Composable
fun WallpaperScreen(viewModel: WallpaperViewModel, onCancel: () -> Unit) {
    val showToolbar by viewModel.showToolbar.collectAsState()
    val busy by viewModel.busy.collectAsState()

    Box(Modifier.fillMaxSize().background(Color.Black).windowInsetsPadding(WindowInsets.systemBars)) {
        ZoomableImage(viewModel)
        if (showToolbar) {
            Toolbar(viewModel, onCancel)
        } else {
            PanelIconButton(R.drawable.ic_chevron_right, stringResource(R.string.show_toolbar), viewModel::toggleToolbar, MaterialTheme.colorScheme.primary)
        }
        if (busy) {
            // 処理が終わるまで操作させない
            Box(
                Modifier.fillMaxSize().background(Color(0x66000000)).pointerInput(Unit) { detectTapGestures { } },
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator()
            }
        }
    }
}

@Composable
private fun ZoomableImage(viewModel: WallpaperViewModel) {
    val bitmap = viewModel.bitmap.collectAsState().value ?: return
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    val zoomState = viewModel.zoomState
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    LaunchedEffect(viewSize, bitmap) {
        zoomState.updateLayout(viewSize.toSize(), IntSize(bitmap.width, bitmap.height))
    }
    Image(
        image,
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures { viewModel.toggleToolbar() }
            }
            .pointerInput(Unit) {
                detectTransformGestures { centroid, pan, zoom, _ -> zoomState.transform(centroid, pan, zoom) }
            }
            .onSizeChanged { viewSize = it }
            .graphicsLayer {
                scaleX = zoomState.scale
                scaleY = zoomState.scale
                translationX = zoomState.offset.x
                translationY = zoomState.offset.y
            },
    )
}

@Composable
private fun Toolbar(viewModel: WallpaperViewModel, onCancel: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().background(colors.surface.copy(alpha = 0.5f))) {
        PanelIconButton(R.drawable.ic_chevron_left, stringResource(R.string.hide_toolbar), viewModel::toggleToolbar, colors.primary)
        PanelIconButton(R.drawable.ic_rotate_left, stringResource(R.string.rotate_left), viewModel::rotateLeft, colors.primary)
        PanelIconButton(R.drawable.ic_rotate_right, stringResource(R.string.rotate_right), viewModel::rotateRight, colors.primary)
        Spacer(Modifier.weight(1f))
        PanelIconButton(R.drawable.ic_cancel, stringResource(R.string.cancel), onCancel, colors.tertiary)
        PanelIconButton(R.drawable.ic_ok, stringResource(R.string.ok), viewModel::apply, colors.tertiary)
    }
}

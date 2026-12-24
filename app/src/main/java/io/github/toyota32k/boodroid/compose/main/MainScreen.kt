package io.github.toyota32k.boodroid.compose.main

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import io.github.toyota32k.boodroid.compose.BooPlayer
import io.github.toyota32k.boodroid.data.VideoItem
import io.github.toyota32k.boodroid.dialog.PreferencesDialog
import io.github.toyota32k.boodroid.dialog.RatingDialog
import io.github.toyota32k.boodroid.viewmodel.AppViewModel
import io.github.toyota32k.boodroid.viewmodel.MainViewModel
import io.github.toyota32k.lib.player.model.PlayerControllerModel.WindowMode
import io.github.toyota32k.utils.gesture.Direction

private val LIST_PANEL_WIDTH = 300.dp
private val LIST_PANEL_HEIGHT = 240.dp

/**
 * メイン画面：動画リストとプレーヤー
 * - 横向き：左に動画リスト、右にプレーヤー
 * - 縦向き：上に動画リスト、下にプレーヤー
 * - 全画面・PinP：プレーヤーだけ
 *
 * MainActivity は回転しても作り直されない（AndroidManifest の configChanges）。
 * 回転や全画面への切り替えでプレーヤーが作り直されないよう、プレーヤーは常に同じ場所に置いて、余白だけを変える。
 */
@Composable
fun MainScreen(viewModel: MainViewModel, onSelectSecureMode: () -> Unit) {
    val controlPanelModel = viewModel.controlPanelModel
    val windowMode by controlPanelModel.windowMode.collectAsState()
    val showListPanel = windowMode == WindowMode.NORMAL
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE

    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars)) {
        PlayerArea(
            viewModel,
            onSelectSecureMode,
            Modifier.fillMaxSize().padding(
                start = if (showListPanel && landscape) LIST_PANEL_WIDTH else 0.dp,
                top = if (showListPanel && !landscape) LIST_PANEL_HEIGHT else 0.dp,
            ),
        )
        if (showListPanel) {
            ListPanel(
                viewModel,
                if (landscape) Modifier.width(LIST_PANEL_WIDTH).fillMaxHeight() else Modifier.fillMaxWidth().height(LIST_PANEL_HEIGHT),
            )
        }
    }
}

@Composable
private fun ListPanel(viewModel: MainViewModel, modifier: Modifier) {
    val appViewModel = AppViewModel.instance
    val source by appViewModel.videoListSourceFlow.collectAsState()
    val current by appViewModel.currentSource.collectAsState()
    val offlineMode by appViewModel.offlineModeFlow.collectAsState()
    val offlineModeAvailable by viewModel.offlineModeAvailable.collectAsState(false)

    VideoListPanel(
        videos = source.list,
        currentVideoId = current?.id,
        offlineMode = offlineMode,
        offlineModeAvailable = offlineModeAvailable,
        actions = VideoListActions(
            onSetupOfflineMode = viewModel::setupOfflineMode,
            onSelectOfflineVideo = viewModel::setupOfflineFilter,
            onRefresh = { appViewModel.requestRefresh(manualRefresh = true) },
            onHostSettings = appViewModel::openHostSettings,
            onPreferences = PreferencesDialog::show,
            onVideoClick = { item ->
                if (appViewModel.currentSource.value != item) {
                    source.setCurrentSource(item)
                } else if (item is VideoItem) {
                    // 再生中の動画をタップしたら、評価のダイアログを開く
                    RatingDialog.show(item)
                }
            },
        ),
        modifier = modifier,
    )
}

/** プレーヤーと、その上に重ねるタイトル・目隠し */
@Composable
private fun PlayerArea(viewModel: MainViewModel, onSelectSecureMode: () -> Unit, modifier: Modifier) {
    val controlPanelModel = viewModel.controlPanelModel
    val showTitle by AppViewModel.instance.showTitleOnScreen.collectAsState()
    val current by viewModel.playerModel.currentSource.collectAsState()
    val privacyGuard by viewModel.privacyGuard.collectAsState(false)

    Box(modifier) {
        BooPlayer(
            model = controlPanelModel,
            onLongPress = onSelectSecureMode,
            onFlickVertical = { direction ->
                // 下向き：通常 → 全画面、上向き：全画面 → 通常
                val mode = controlPanelModel.windowMode.value
                if (mode == WindowMode.FULLSCREEN && direction == Direction.Start) {
                    controlPanelModel.setWindowMode(WindowMode.NORMAL)
                } else if (mode == WindowMode.NORMAL && direction == Direction.End) {
                    controlPanelModel.setWindowMode(WindowMode.FULLSCREEN)
                }
            },
        )
        if (showTitle) {
            Text(
                current?.name ?: "",
                color = Color.White,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.align(Alignment.TopEnd).alpha(0.6f).background(Color.Black).padding(4.dp),
            )
        }
        if (privacyGuard) {
            // 認証が済むまで、プレーヤーを隠す
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface))
        }
    }
}

package io.github.toyota32k.boodroid.compose.main

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.toyota32k.boodroid.compose.theme.BooTheme
import io.github.toyota32k.lib.player.R as PlayerR

/**
 * Test tags of the main screen. The values are the ids of the corresponding views in the legacy XML layouts.
 */
object MainScreenTestTags {
    const val LIST_PANEL = "video_list_panel"
    const val TOOLBAR = "toolbar"
    const val TITLE_BUTTON = "boo_title_button"
    const val ONLINE_BUTTON = "online_button"
    const val OFFLINE_BUTTON = "offline_button"
    const val SELECT_BUTTON = "select_button"
    const val REFRESH_BUTTON = "refresh_button"
    const val HOST_BUTTON = "host_button"
    const val SETTING_BUTTON = "setting_button"
    const val VIDEO_LIST = "video_list"
    /** Every row of the video list has this tag. */
    const val VIDEO_ITEM = "video_item_text"
    const val PLAYER_AREA = "player_area"
    const val TITLE_TEXT = "title_text"
    const val PRIVACY_GUARD = "privacy_guard"
}

/**
 * Main screen (activity_main.xml): the video list panel and the player.
 * - landscape: panel (300dp wide) at the start, player in the remaining width
 * - portrait: panel (240dp high) at the top, player in the remaining height
 *
 * Stateless. [playerSlot] is the player itself (VideoPlayerView hosted by the Activity through AndroidView);
 * it must fill the area it is given.
 */
@Composable
fun MainScreen(
    state: MainUiState,
    actions: MainActions,
    modifier: Modifier = Modifier,
    playerSlot: @Composable () -> Unit,
) {
    if (state.isLandscape) {
        Row(modifier = modifier.fillMaxSize()) {
            if (state.showListPanel) {
                VideoListPanel(
                    state = state,
                    actions = actions,
                    modifier = Modifier
                        .width(300.dp)
                        .fillMaxHeight()
                )
            }
            PlayerArea(
                state = state,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                playerSlot = playerSlot,
            )
        }
    } else {
        Column(modifier = modifier.fillMaxSize()) {
            if (state.showListPanel) {
                VideoListPanel(
                    state = state,
                    actions = actions,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp)
                )
            }
            PlayerArea(
                state = state,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                playerSlot = playerSlot,
            )
        }
    }
}

/**
 * The player with the title overlay and the privacy guard on top of it.
 */
@Composable
fun PlayerArea(
    state: MainUiState,
    modifier: Modifier = Modifier,
    playerSlot: @Composable () -> Unit,
) {
    Box(modifier = modifier.testTag(MainScreenTestTags.PLAYER_AREA)) {
        playerSlot()
        if (state.showTitle) {
            TitleOverlay(text = state.title, modifier = Modifier.align(Alignment.TopEnd))
        }
        if (state.privacyGuard) {
            PrivacyGuard(modifier = Modifier.fillMaxSize())
        }
    }
}

/**
 * title_text: name of the playing item, white on black, the whole label at 60% alpha.
 * Shown (as a small box) even when [text] is empty.
 */
@Composable
fun TitleOverlay(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        modifier = modifier
            .alpha(0.6f)
            .background(colorResource(PlayerR.color.black))
            .testTag(MainScreenTestTags.TITLE_TEXT)
            .padding(4.dp),
        color = colorResource(PlayerR.color.white),
        // Legacy TextView metrics: no letter spacing, the font's own line height, font padding included.
        style = MaterialTheme.typography.bodyMedium.copy(
            letterSpacing = 0.sp,
            lineHeight = TextUnit.Unspecified,
            platformStyle = PlatformTextStyle(includeFontPadding = true),
        ),
    )
}

/**
 * privacy_guard: hides the player. It must not handle pointer input: like the legacy View it only covers the
 * player visually, and the gestures still reach the player underneath.
 */
@Composable
fun PrivacyGuard(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surface)
            .testTag(MainScreenTestTags.PRIVACY_GUARD)
    )
}

// region Preview data

internal val previewVideoRows: List<VideoRowUiState> = listOf(
    "Sample Video 01 - Opening",
    "Sample Video 02 - First Chapter",
    "Sample Video 03 - Second Chapter",
    "Sample Video 04 - A very long video title that does not fit into a single line of the list panel and has to wrap",
    "Sample Video 05",
    "Sample Video 06",
    "Sample Video 07",
    "Sample Video 08",
    "Sample Video 09",
    "Sample Video 10",
    "Sample Video 11",
    "Sample Video 12",
).mapIndexed { index, name -> VideoRowUiState(key = "$index:video-$index", id = "video-$index", name = name) }

internal val previewMainActions = MainActions(
    onSelectOfflineVideo = {},
    onSetupOfflineMode = {},
    onRefresh = {},
    onHostSettings = {},
    onPreferences = {},
    onVideoClick = {},
)

internal fun previewMainUiState(
    isLandscape: Boolean,
    showListPanel: Boolean = true,
    offlineMode: Boolean = false,
    offlineModeAvailable: Boolean = true,
    showTitle: Boolean = false,
    title: String = "Sample Video 03 - Second Chapter",
    privacyGuard: Boolean = false,
    videos: List<VideoRowUiState> = previewVideoRows,
    currentVideoId: String? = "video-2",
) = MainUiState(
    isLandscape = isLandscape,
    showListPanel = showListPanel,
    offlineMode = offlineMode,
    offlineModeAvailable = offlineModeAvailable,
    showTitle = showTitle,
    title = title,
    privacyGuard = privacyGuard,
    videos = videos,
    currentVideoId = currentVideoId,
)

/** Stand-in for the VideoPlayerView in previews. */
@Composable
private fun PreviewPlayer() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colorResource(PlayerR.color.black))
    )
}

// endregion

// region Previews

@Preview(name = "landscape / online", showBackground = true, widthDp = 780, heightDp = 360)
@Composable
private fun MainScreenLandscapeOnlinePreview() {
    BooTheme {
        MainScreen(state = previewMainUiState(isLandscape = true, showTitle = true), actions = previewMainActions) { PreviewPlayer() }
    }
}

@Preview(name = "landscape / offline", showBackground = true, widthDp = 780, heightDp = 360)
@Composable
private fun MainScreenLandscapeOfflinePreview() {
    BooTheme {
        MainScreen(
            state = previewMainUiState(isLandscape = true, offlineMode = true, videos = previewVideoRows.take(3), currentVideoId = null),
            actions = previewMainActions,
        ) { PreviewPlayer() }
    }
}

@Preview(name = "portrait / online", showBackground = true, widthDp = 360, heightDp = 780)
@Composable
private fun MainScreenPortraitOnlinePreview() {
    BooTheme {
        MainScreen(state = previewMainUiState(isLandscape = false, showTitle = true), actions = previewMainActions) { PreviewPlayer() }
    }
}

@Preview(name = "portrait / offline", showBackground = true, widthDp = 360, heightDp = 780)
@Composable
private fun MainScreenPortraitOfflinePreview() {
    BooTheme {
        MainScreen(
            state = previewMainUiState(isLandscape = false, offlineMode = true, videos = previewVideoRows.take(3), currentVideoId = null),
            actions = previewMainActions,
        ) { PreviewPlayer() }
    }
}

@Preview(name = "portrait / privacy guard / dark", showBackground = true, widthDp = 360, heightDp = 780, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun MainScreenPortraitPrivacyGuardDarkPreview() {
    BooTheme {
        MainScreen(
            state = previewMainUiState(isLandscape = false, offlineModeAvailable = false, privacyGuard = true),
            actions = previewMainActions,
        ) { PreviewPlayer() }
    }
}

@Preview(name = "landscape / fullscreen", showBackground = true, widthDp = 780, heightDp = 360)
@Composable
private fun MainScreenFullscreenPreview() {
    BooTheme {
        MainScreen(state = previewMainUiState(isLandscape = true, showListPanel = false, showTitle = true), actions = previewMainActions) { PreviewPlayer() }
    }
}

// endregion

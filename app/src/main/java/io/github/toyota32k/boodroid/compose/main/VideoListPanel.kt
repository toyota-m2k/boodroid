package io.github.toyota32k.boodroid.compose.main

import android.content.res.Configuration
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import io.github.toyota32k.boodroid.R
import io.github.toyota32k.boodroid.compose.theme.BooTheme
import io.github.toyota32k.lib.player.R as PlayerR

/**
 * video_list_panel + panel_video_list.xml: toolbar and video list on a colorPrimary background.
 * The size (300dp wide in landscape, 240dp high in portrait) is given by the caller through [modifier].
 */
@Composable
fun VideoListPanel(
    state: MainUiState,
    actions: MainActions,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.primary)
            .testTag(MainScreenTestTags.LIST_PANEL)
    ) {
        VideoListToolbar(state = state, actions = actions)
        // 1dp of the panel background stays visible at start / end / bottom of the list.
        VideoList(
            videos = state.videos,
            currentVideoId = state.currentVideoId,
            onVideoClick = actions.onVideoClick,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(start = 1.dp, end = 1.dp, bottom = 1.dp)
        )
    }
}

/**
 * toolbar: application title and the icon buttons (online, offline, select, refresh, host, setting).
 */
@Composable
fun VideoListToolbar(
    state: MainUiState,
    actions: MainActions,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.primary)
            .testTag(MainScreenTestTags.TOOLBAR),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ToolbarTitle(
            text = stringResource(R.string.app_name),
            modifier = Modifier
                .padding(start = 5.dp)
                .testTag(MainScreenTestTags.TITLE_BUTTON)
        )
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.End,
        ) {
            if (state.offlineMode) {
                ToolbarIconButton(R.drawable.ic_cloud, actions.onSetupOfflineMode, Modifier.testTag(MainScreenTestTags.ONLINE_BUTTON))
            }
            if (!state.offlineMode && state.offlineModeAvailable) {
                ToolbarIconButton(R.drawable.ic_briefcase, actions.onSetupOfflineMode, Modifier.testTag(MainScreenTestTags.OFFLINE_BUTTON))
            }
            if (state.offlineMode) {
                ToolbarIconButton(R.drawable.ic_select, actions.onSelectOfflineVideo, Modifier.testTag(MainScreenTestTags.SELECT_BUTTON))
            }
            if (!state.offlineMode) {
                ToolbarIconButton(R.drawable.ic_refresh, actions.onRefresh, Modifier.testTag(MainScreenTestTags.REFRESH_BUTTON))
            }
            ToolbarIconButton(R.drawable.ic_wifi, actions.onHostSettings, Modifier.testTag(MainScreenTestTags.HOST_BUTTON))
            ToolbarIconButton(R.drawable.ic_setting, actions.onPreferences, Modifier.testTag(MainScreenTestTags.SETTING_BUTTON))
        }
    }
}

/**
 * boo_title_button: a Widget.MaterialComponents.Button.TextButton used as a label (it has no click action).
 * Keeps the text button metrics: 88dp x 48dp minimum, 8dp horizontal padding, button text style at 20sp bold.
 */
@Composable
fun ToolbarTitle(
    text: String,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 88.dp, minHeight = 48.dp)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = MaterialTheme.colorScheme.onPrimary,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = TextUnit.Unspecified,
                // MaterialComponents button text: 0.0892857143 em letter spacing, font padding included.
                letterSpacing = 0.0892857143.em,
                platformStyle = PlatformTextStyle(includeFontPadding = true),
            ),
        )
    }
}

/**
 * ImageButton of the toolbar: media_button_width x media_button_height (40dp), icon centered at its own size,
 * colorOnPrimary tint and a bounded ripple (?attr/selectableItemBackground).
 * The legacy buttons have no content description; tests address them by test tag.
 */
@Composable
fun ToolbarIconButton(
    @DrawableRes icon: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(
                width = dimensionResource(PlayerR.dimen.media_button_width),
                height = dimensionResource(PlayerR.dimen.media_button_height),
            )
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimary,
        )
    }
}

/**
 * video_list (VideoListView): vertical list on a colorSurface background.
 * Rows whose id equals [currentVideoId] are highlighted, and the list scrolls to show the current row.
 */
@Composable
fun VideoList(
    videos: List<VideoRowUiState>,
    currentVideoId: String?,
    onVideoClick: (index: Int) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
) {
    LaunchedEffect(currentVideoId, videos) {
        val index = if (currentVideoId == null) -1 else videos.indexOfFirst { it.id == currentVideoId }
        if (index >= 0) {
            listState.scrollToShow(index)
        }
    }
    LazyColumn(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surface)
            .testTag(MainScreenTestTags.VIDEO_LIST),
        state = listState,
    ) {
        itemsIndexed(items = videos, key = { _, row -> row.key }) { index, row ->
            VideoListItem(
                name = row.name,
                selected = row.id == currentVideoId,
                onClick = { onVideoClick(index) },
            )
        }
    }
}

/**
 * Same as RecyclerView.scrollToPosition: no animation, and only as far as needed to make the row visible
 * (nothing happens when it is already fully visible).
 */
private suspend fun LazyListState.scrollToShow(index: Int) {
    val before = layoutInfo
    val visible = before.visibleItemsInfo.firstOrNull { it.index == index }
    if (visible != null &&
        visible.offset >= before.viewportStartOffset &&
        visible.offset + visible.size <= before.viewportEndOffset
    ) {
        return
    }
    val isBelow = if (visible != null) {
        visible.offset > before.viewportStartOffset
    } else {
        index > (before.visibleItemsInfo.lastOrNull()?.index ?: -1)
    }
    // Puts the row at the top of the viewport, or as close to it as the end of the list allows.
    scrollToItem(index)
    if (isBelow) {
        // A row below the viewport ends up at the bottom edge instead: scroll back by the distance that is
        // left between the row and the bottom edge. It is measured after scrollToItem(), because near the end
        // of the list the row does not reach the top (the scroll is clamped) and may already be at the bottom.
        val after = layoutInfo
        val item = after.visibleItemsInfo.firstOrNull { it.index == index } ?: return
        val delta = after.viewportEndOffset - (item.offset + item.size)
        if (delta > 0) {
            scrollBy(-delta.toFloat())
        }
    }
}

/**
 * list_item_video.xml: the name on a normal (colorSurface / colorOnSurface) or selected
 * (colorSecondary / colorOnSecondary) background, and the 1dp bottom line of bordered_list_item_bg.
 * Like the legacy row it has no ripple.
 */
@Composable
fun VideoListItem(
    name: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = name,
            modifier = Modifier
                .fillMaxWidth()
                .background(if (selected) colorScheme.secondary else colorScheme.surface)
                .clickable(interactionSource = null, indication = null, onClick = onClick)
                .semantics { this.selected = selected }
                .testTag(MainScreenTestTags.VIDEO_ITEM)
                .padding(horizontal = 6.dp, vertical = 8.dp),
            color = if (selected) colorScheme.onSecondary else colorScheme.onSurface,
            // Legacy TextView metrics: no letter spacing, the font's own line height, font padding included.
            style = MaterialTheme.typography.bodyMedium.copy(
                letterSpacing = 0.sp,
                lineHeight = TextUnit.Unspecified,
                platformStyle = PlatformTextStyle(includeFontPadding = true),
            ),
        )
        // @color/on_surface_30 = ?attr/colorOnSurface at 30% alpha
        HorizontalDivider(thickness = 1.dp, color = colorScheme.onSurface.copy(alpha = 0.30f))
    }
}

// region Previews

@Preview(showBackground = true, widthDp = 300, heightDp = 360)
@Composable
private fun VideoListPanelOnlinePreview() {
    BooTheme {
        VideoListPanel(state = previewMainUiState(isLandscape = true), actions = previewMainActions)
    }
}

@Preview(showBackground = true, widthDp = 360, heightDp = 240)
@Composable
private fun VideoListPanelOfflinePreview() {
    BooTheme {
        VideoListPanel(
            state = previewMainUiState(isLandscape = false, offlineMode = true, videos = previewVideoRows.take(3), currentVideoId = null),
            actions = previewMainActions,
        )
    }
}

@Preview(showBackground = true, widthDp = 300, heightDp = 360, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun VideoListPanelDarkPreview() {
    BooTheme {
        VideoListPanel(state = previewMainUiState(isLandscape = true), actions = previewMainActions)
    }
}

@Preview(showBackground = true, widthDp = 300)
@Composable
private fun VideoListToolbarNoOfflinePreview() {
    BooTheme {
        VideoListToolbar(state = previewMainUiState(isLandscape = true, offlineModeAvailable = false), actions = previewMainActions)
    }
}

@Preview(showBackground = true, widthDp = 300)
@Composable
private fun VideoListItemPreview() {
    BooTheme {
        Column {
            VideoListItem(name = "Sample Video 01 - Opening", selected = false, onClick = {})
            VideoListItem(name = "Sample Video 02 - First Chapter", selected = true, onClick = {})
            VideoListItem(
                name = "Sample Video 04 - A very long video title that does not fit into a single line of the list panel and has to wrap",
                selected = false,
                onClick = {},
            )
        }
    }
}

// endregion

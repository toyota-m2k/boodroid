package io.github.toyota32k.boodroid.compose.main

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.toyota32k.boodroid.R
import io.github.toyota32k.boodroid.compose.PanelIconButton
import io.github.toyota32k.boodroid.data.VideoItem
import io.github.toyota32k.lib.player.model.IMediaSourceWithChapter

class VideoListActions(
    val onSetupOfflineMode: () -> Unit,
    /** オフラインモードで再生する動画を選ぶ */
    val onSelectOfflineVideo: () -> Unit,
    val onRefresh: () -> Unit,
    val onHostSettings: () -> Unit,
    val onPreferences: () -> Unit,
    val onVideoClick: (IMediaSourceWithChapter) -> Unit,
)

/**
 * ツールバーと動画リスト
 */
@Composable
fun VideoListPanel(
    videos: List<IMediaSourceWithChapter>,
    currentVideoId: String?,
    offlineMode: Boolean,
    offlineModeAvailable: Boolean,
    actions: VideoListActions,
    modifier: Modifier = Modifier,
) {
    Column(modifier.background(MaterialTheme.colorScheme.primary)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.app_name),
                Modifier.padding(start = 13.dp),
                color = MaterialTheme.colorScheme.onPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
            )
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End) {
                if (offlineMode) {
                    ToolbarButton(R.drawable.ic_cloud, R.string.offline_mode, actions.onSetupOfflineMode)
                    ToolbarButton(R.drawable.ic_select, R.string.select_video_label, actions.onSelectOfflineVideo)
                } else {
                    if (offlineModeAvailable) {
                        ToolbarButton(R.drawable.ic_briefcase, R.string.offline_mode, actions.onSetupOfflineMode)
                    }
                    ToolbarButton(R.drawable.ic_refresh, R.string.refresh, actions.onRefresh)
                }
                ToolbarButton(R.drawable.ic_wifi, R.string.host_setting, actions.onHostSettings)
                ToolbarButton(R.drawable.ic_setting, R.string.preferences, actions.onPreferences)
            }
        }
        VideoList(
            videos,
            currentVideoId,
            actions.onVideoClick,
            Modifier.weight(1f).fillMaxWidth().padding(start = 1.dp, end = 1.dp, bottom = 1.dp),
        )
    }
}

@Composable
private fun ToolbarButton(@DrawableRes icon: Int, @StringRes description: Int, onClick: () -> Unit) {
    PanelIconButton(icon, stringResource(description), onClick, tint = MaterialTheme.colorScheme.onPrimary)
}

/**
 * 動画リスト。再生中の動画を強調し、再生中の動画が変わったら、見えるところまでスクロールする。
 */
@Composable
private fun VideoList(
    videos: List<IMediaSourceWithChapter>,
    currentVideoId: String?,
    onVideoClick: (IMediaSourceWithChapter) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(currentVideoId, videos) {
        val index = videos.indexOfFirst { it.id == currentVideoId }
        if (index >= 0) listState.scrollToShow(index)
    }
    // サーバーの id が重複しない保証はないので、key は指定しない
    LazyColumn(modifier.background(MaterialTheme.colorScheme.surface), listState) {
        items(videos) { item ->
            VideoListItem(item, item.id == currentVideoId) { onVideoClick(item) }
        }
    }
}

@Composable
private fun VideoListItem(item: IMediaSourceWithChapter, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (selected) colors.secondary else colors.surface)
            .selectable(selected, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (item is VideoItem && item.isNew) {
            Text(
                "NEW",
                Modifier.padding(start = 6.dp).background(colors.tertiary).padding(horizontal = 3.dp, vertical = 1.dp),
                color = colors.onTertiary,
                fontSize = 6.sp,
                lineHeight = 8.sp,
            )
        }
        Text(
            item.name,
            Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            color = if (selected) colors.onSecondary else colors.onSurface,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    HorizontalDivider(color = colors.onSurface.copy(alpha = 0.3f))
}

/**
 * 指定した行がすべて見えるところまで、必要なだけスクロールする（すでに見えていれば何もしない）。
 */
private suspend fun LazyListState.scrollToShow(index: Int) {
    val before = layoutInfo
    val visible = before.visibleItemsInfo.firstOrNull { it.index == index }
    if (visible != null && visible.offset >= before.viewportStartOffset && visible.offset + visible.size <= before.viewportEndOffset) {
        return
    }
    val isBelow = if (visible != null) {
        visible.offset > before.viewportStartOffset
    } else {
        index > (before.visibleItemsInfo.lastOrNull()?.index ?: -1)
    }
    scrollToItem(index) // 先頭に表示される
    if (isBelow) {
        // 下にあった行は、下端に表示されるところまで戻す
        val after = layoutInfo
        val item = after.visibleItemsInfo.firstOrNull { it.index == index } ?: return
        val delta = after.viewportEndOffset - (item.offset + item.size)
        if (delta > 0) scrollBy(-delta.toFloat())
    }
}

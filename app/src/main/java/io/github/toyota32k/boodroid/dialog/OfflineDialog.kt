package io.github.toyota32k.boodroid.dialog

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.toyota32k.boodroid.BooApplication
import io.github.toyota32k.boodroid.R
import io.github.toyota32k.boodroid.data.ISizedItem
import io.github.toyota32k.boodroid.data.VideoItem
import io.github.toyota32k.boodroid.data.VideoListSource
import io.github.toyota32k.boodroid.offline.CachedVideoItem
import io.github.toyota32k.boodroid.offline.OfflineManager
import io.github.toyota32k.boodroid.viewmodel.AppViewModel
import io.github.toyota32k.compose.dialog.UtComposeDialog
import io.github.toyota32k.compose.dialog.UtComposeTask
import io.github.toyota32k.compose.dialog.UtComposeTaskViewModel
import io.github.toyota32k.compose.dialog.showYesNoMessageBox
import io.github.toyota32k.lib.player.common.formatSize
import io.github.toyota32k.lib.player.common.formatTime
import io.github.toyota32k.utils.UtObservableFlag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * オフラインモードの設定ダイアログ（Compose 版）
 * 左のリスト（サーバーの動画）から選んで、右のリスト（端末に保存する動画）に加える。
 * 右のリストは、長押ししてドラッグすると並べ替えられる。
 */
class OfflineDialog : UtComposeDialog() {
    data class Selectable<T>(val value:T, val selected:Boolean=false)

    class OfflineDialogViewModel : UtComposeTaskViewModel() {
        val offlineMode = MutableStateFlow(AppViewModel.instance.offlineMode)
        val preferAudio = MutableStateFlow(AppViewModel.instance.preferAudioOnOfflineMode)
        val supportExtractAudio:Flow<Boolean> = AppViewModel.instance.capability.map { it.canExtractAudio }

        val sourceList = MutableStateFlow<List<Selectable<VideoItem>>>(emptyList())
        val targetList = MutableStateFlow<List<Selectable<ISizedItem>>>(emptyList())

        private val selectedSources:List<VideoItem>
            get() = sourceList.value.mapNotNull { if(it.selected) it.value else null }

        private var prepared:Boolean = false
        val loadingSources = UtObservableFlag()

        val downloadProgress = OfflineManager.DownloadProgress()

        fun prepare(sources:List<VideoItem>?) {
            if(prepared) return
            prepared = true
            targetList.value = BooApplication.instance.offlineManager.getOfflineVideos().map { Selectable(it) }
            if(sources!=null) {
                sourceList.value = sources.map { Selectable(it) }
            } else if(loadingSources.trySetIfNot()) {
                viewModelScope.launch {
                    try {
                        val list = withContext(Dispatchers.IO) {
                            VideoListSource.retrieve(0)?.list
                        }
                        if (list != null) {
                            sourceList.value = list.map { Selectable(it as VideoItem) }
                        }
                    } finally {
                        loadingSources.reset()
                    }
                }
            }
        }

        private fun <T> MutableStateFlow<List<Selectable<T>>>.toggle(index:Int) {
            update { list ->
                list.toMutableList().apply { this[index] = this[index].copy(selected = !this[index].selected) }
            }
        }
        private fun <T> MutableStateFlow<List<Selectable<T>>>.unselectAll() {
            update { list -> list.map { if(it.selected) it.copy(selected = false) else it } }
        }

        fun toggleSource(index:Int) = sourceList.toggle(index)
        fun toggleTarget(index:Int) = targetList.toggle(index)

        fun moveTarget(from:Int, to:Int) {
            targetList.update { list ->
                if (from !in list.indices || to !in list.indices) return@update list
                list.toMutableList().apply { add(to, removeAt(from)) }
            }
        }

        private fun notInTarget(src:VideoItem):Boolean {
            return targetList.value.none {
                when(val v = it.value) {
                    is VideoItem -> v.uri == src.uri
                    is CachedVideoItem -> v.id == src.uri
                    else -> false
                }
            }
        }

        fun addToTargets() {
            val adding = selectedSources.filter(this::notInTarget).map { Selectable<ISizedItem>(it, true) }
            targetList.update { list -> list.map { if(it.selected) it.copy(selected = false) else it } + adding }
            sourceList.unselectAll()
        }

        fun deleteFromTargets() {
            targetList.update { list -> list.filterNot { it.selected } }
        }

        fun clearSelection() {
            sourceList.unselectAll()
            targetList.unselectAll()
        }

        fun clearTargets() {
            targetList.value = emptyList()
        }

        suspend fun complete():Boolean {
            if(loadingSources.flagged) return false

            val newList = OfflineManager.instance.setOfflineVideos(targetList.value.map { it.value }, preferAudio.value, downloadProgress) ?: return false
            val oldMode = AppViewModel.instance.offlineMode
            val newMode = if(!oldMode && !offlineMode.value && newList.isNotEmpty()) {
                task.awaitSubTask {
                    showYesNoMessageBox(R.string.app_name, R.string.query_enter_offline_mode)
                }
            } else offlineMode.value
            AppViewModel.instance.updateOfflineMode(newMode, filter = false, updateList = true, preferAudio = preferAudio.value)
            return true
        }
    }

    init {
        widthOption = WidthOption.FULL
        heightOption = HeightOption.FULL
        cancellable = false
        leftButtonType = ButtonType.CANCEL
        rightButtonType = ButtonType.DONE
    }

    override suspend fun confirmToCompletePositive(): Boolean {
        return owner.createViewModel<OfflineDialogViewModel>().complete()
    }

    @Composable
    override fun Content() {
        val vm = viewModel<OfflineDialogViewModel>()
        // ダウンロード中は、中身を覆って操作できなくし、ボタンも押せなくする
        val busy = OfflineManager.instance.busy.collectAsState(false).value
        SideEffect {
            bodyGuardVisible = busy
            leftButtonEnabled = !busy
            rightButtonEnabled = !busy
        }

        val offlineMode by vm.offlineMode.collectAsState()
        val preferAudio by vm.preferAudio.collectAsState()
        val supportExtractAudio by vm.supportExtractAudio.collectAsState(false)
        val sources by vm.sourceList.collectAsState()
        val targets by vm.targetList.collectAsState()

        // 文字の大きさは、View 版（14sp）に合わせる
        ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
            DialogBody(vm, offlineMode, preferAudio, supportExtractAudio, sources, targets)
        }
    }

    @Composable
    private fun DialogBody(
        vm: OfflineDialogViewModel,
        offlineMode: Boolean,
        preferAudio: Boolean,
        supportExtractAudio: Boolean,
        sources: List<Selectable<VideoItem>>,
        targets: List<Selectable<ISizedItem>>,
    ) {
        val anySource = sources.any { it.selected }
        val anyTarget = targets.any { it.selected }
        val buttonPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)

        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = offlineMode, onCheckedChange = { vm.offlineMode.value = it })
                Text(stringResource(R.string.enable_offline_mode), Modifier.padding(start = 8.dp))
                Spacer(Modifier.weight(1f))
                if (supportExtractAudio) {
                    Checkbox(checked = preferAudio, onCheckedChange = { vm.preferAudio.value = it })
                    Text(stringResource(R.string.prefer_audio))
                }
            }
            Row(Modifier.weight(1f).fillMaxWidth()) {
                VideoListPane(
                    label = stringResource(R.string.source_list_label),
                    items = sources,
                    onToggle = vm::toggleSource,
                    onMove = null,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
                // 横向きで高さが足りないときはスクロールする
                Box(Modifier.width(120.dp).fillMaxHeight().padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                    Column(
                        Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Button(onClick = vm::addToTargets, enabled = anySource, modifier = Modifier.fillMaxWidth(), contentPadding = buttonPadding) {
                            Text(stringResource(R.string.add_arrow), maxLines = 1, softWrap = false)
                        }
                        Button(onClick = vm::deleteFromTargets, enabled = anyTarget, modifier = Modifier.fillMaxWidth(), contentPadding = buttonPadding) {
                            Text(stringResource(R.string.del_arrow), maxLines = 1, softWrap = false)
                        }
                        Button(onClick = vm::clearSelection, enabled = anySource || anyTarget, modifier = Modifier.fillMaxWidth(), contentPadding = buttonPadding) {
                            Text(stringResource(R.string.reset), maxLines = 1, softWrap = false)
                        }
                        Button(onClick = vm::clearTargets, enabled = targets.isNotEmpty(), modifier = Modifier.fillMaxWidth(), contentPadding = buttonPadding) {
                            Text(stringResource(R.string.clear_all), maxLines = 1, softWrap = false)
                        }
                    }
                }
                VideoListPane(
                    label = stringResource(R.string.target_list_label),
                    items = targets,
                    onToggle = vm::toggleTarget,
                    onMove = vm::moveTarget,
                    totalOfAll = true,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }
    }

    /**
     * ラベル・リスト・合計（サイズと時間）
     * @param onMove null でなければ、長押しからのドラッグで並べ替えられる
     * @param totalOfAll true ならすべての項目の合計、false なら選択した項目の合計
     */
    @Composable
    private fun <T:ISizedItem> VideoListPane(
        label:String,
        items:List<Selectable<T>>,
        onToggle:(Int)->Unit,
        onMove:((Int,Int)->Unit)?,
        modifier:Modifier = Modifier,
        totalOfAll:Boolean = false,
    ) {
        val counted = if (totalOfAll) items else items.filter { it.selected }
        val totalSize = counted.sumOf { it.value.size }
        val totalTime = counted.sumOf { it.value.duration }

        val listState = rememberLazyListState()
        // ドラッグ中の項目（キー）と、指に合わせてずらしている量
        var draggingKey by remember { mutableStateOf<Any?>(null) }
        var dragOffset by remember { mutableFloatStateOf(0f) }

        /**
         * 長押しからのドラッグで並べ替える。
         * リストのスクロールより先に指の動きを受け取れるよう、リスト全体ではなく各項目に付ける。
         */
        fun Modifier.reorderable(key: Any, onMove: (Int, Int) -> Unit): Modifier = pointerInput(key) {
            detectDragGesturesAfterLongPress(
                onDragStart = { draggingKey = key; dragOffset = 0f },
                onDrag = { change, amount ->
                    change.consume()
                    dragOffset += amount.y
                    val visible = listState.layoutInfo.visibleItemsInfo
                    val current = visible.firstOrNull { it.key == key } ?: return@detectDragGesturesAfterLongPress
                    val center = current.offset + dragOffset + current.size / 2f
                    val target = visible.firstOrNull { it.key != key && center.toInt() in it.offset until it.offset + it.size }
                    if (target != null) {
                        onMove(current.index, target.index)
                        // 入れ替わった分、ずらしている量を戻す（指の下に項目が残るように）
                        dragOffset += current.offset - target.offset
                    }
                },
                onDragEnd = { draggingKey = null; dragOffset = 0f },
                onDragCancel = { draggingKey = null; dragOffset = 0f },
            )
        }

        Column(modifier) {
            Text(label, fontWeight = FontWeight.Bold)
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline)
                    .padding(1.dp),
            ) {
                itemsIndexed(items, key = { index, item -> if (onMove != null) item.value.id else index }) { index, item ->
                    val key = if (onMove != null) item.value.id else index
                    // ドラッグを始めても modifier の並びが変わらないようにする（変わるとジェスチャーが途切れる）
                    val dragging = key == draggingKey
                    val itemModifier = if (onMove == null) Modifier else Modifier
                        .zIndex(if (dragging) 1f else 0f)
                        .graphicsLayer { translationY = if (dragging) dragOffset else 0f }
                        .reorderable(key, onMove)
                    VideoListItem(item.value.name, item.selected, itemModifier) { onToggle(index) }
                }
            }
            Row {
                Column(Modifier.padding(end = 5.dp)) {
                    Text(stringResource(R.string.total_size_label), maxLines = 1, softWrap = false)
                    Text(stringResource(R.string.total_time_label), maxLines = 1, softWrap = false)
                }
                Column {
                    Text(formatSize(totalSize), maxLines = 1, softWrap = false)
                    Text(formatTime(totalTime * 1000, totalTime * 1000), maxLines = 1, softWrap = false)
                }
            }
        }
    }

    @Composable
    private fun VideoListItem(name:String, selected:Boolean, modifier:Modifier, onClick:()->Unit) {
        val colors = MaterialTheme.colorScheme
        Text(
            name,
            color = if (selected) colors.onSecondary else colors.onSurface,
            modifier = modifier
                .fillMaxWidth()
                .background(if (selected) colors.secondary else colors.surface)
                .clickable(onClick = onClick)
                .padding(horizontal = 6.dp, vertical = 8.dp),
        )
        Spacer(Modifier.height(1.dp))
    }

    /**
     * ダウンロード中の表示（中身の覆いの上）
     */
    @Composable
    override fun BoxScope.BodyGuardContent() {
        val vm = viewModel<OfflineDialogViewModel>()
        val progress = vm.downloadProgress
        val showProgressBar by progress.showProgressBar.collectAsState()
        val message by progress.message.collectAsState()
        val percentInBytes by progress.percentInBytes.collectAsState(0)
        val percentInCount by progress.percentInCount.collectAsState(0)
        val length by progress.length.collectAsState()
        val received by progress.received.collectAsState()
        val count by progress.count.collectAsState()
        val index by progress.index.collectAsState()

        // KB単位で整形
        fun stringInKb(size: Long): String = String.format(Locale.US, "%,d KB", size / 1000L)

        Column(
            Modifier.align(Alignment.Center).width(300.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (showProgressBar) {
                LinearProgressIndicator(progress = { percentInBytes / 100f }, modifier = Modifier.fillMaxWidth())
                Text("${stringInKb(received)} / ${stringInKb(length)}", Modifier.padding(top = 5.dp))
                LinearProgressIndicator(progress = { percentInCount / 100f }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
                Text("$index / $count", Modifier.padding(top = 5.dp))
            } else {
                CircularProgressIndicator()
            }
            if (message.isNotEmpty()) {
                Text(message, Modifier.padding(top = 20.dp))
            }
        }
    }

    companion object {
        fun setupOfflineMode(videoList:List<VideoItem>?) {
            UtComposeTask.launch(OfflineDialog::class.java.name) {
                createViewModel<OfflineDialogViewModel>().prepare(videoList)
                showDialog(OfflineDialog())
            }
        }
    }
}

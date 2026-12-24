package io.github.toyota32k.boodroid.dialog

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.toyota32k.boodroid.BooApplication
import io.github.toyota32k.boodroid.R
import io.github.toyota32k.boodroid.offline.OfflineManager
import io.github.toyota32k.boodroid.viewmodel.AppViewModel
import io.github.toyota32k.compose.dialog.UtComposeDialog
import io.github.toyota32k.compose.dialog.UtComposeTask
import io.github.toyota32k.compose.dialog.UtComposeTaskViewModel
import io.github.toyota32k.compose.dialog.showYesNoMessageBox
import io.github.toyota32k.lib.player.common.formatTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * オフラインモードで再生する動画を選ぶダイアログ（Compose 版）
 */
class VideoSelectDialog : UtComposeDialog() {
    class VideoSelectDialogViewModel : UtComposeTaskViewModel() {
        val videoList = OfflineManager.instance.getOfflineVideos()
        val enableFilter = MutableStateFlow(AppViewModel.instance.offlineFilter)
        /** 選択された動画の id */
        val selection = MutableStateFlow(videoList.filter { it.filter > 0 }.map { it.id }.toSet())

        fun select(id: String, selected: Boolean) {
            selection.update { if (selected) it + id else it - id }
        }

        suspend fun complete() {
            val selected = selection.value
            videoList.forEach { it.filter = if (it.id in selected) 1 else 0 }
            OfflineManager.instance.updateFilter(videoList)
            if (!AppViewModel.instance.offlineFilter && !enableFilter.value && selected.isNotEmpty()) {
                // 選択したがフィルターを有効化していない？
                val appName = BooApplication.instance.getString(R.string.app_name)
                if (task.awaitSubTask { showYesNoMessageBox(appName, "Enable Filter") }) {
                    enableFilter.value = true
                }
            }
            AppViewModel.instance.updateOfflineMode(true, enableFilter.value, preferAudio = AppViewModel.instance.preferAudioOnOfflineMode, updateList = true)
        }
    }

    init {
        noHeader = true
        widthOption = WidthOption.FULL
        heightOption = HeightOption.FULL
        cancellable = false
        leftButtonType = ButtonType.CANCEL
        rightButtonType = ButtonType.DONE
    }

    override suspend fun confirmToCompletePositive(): Boolean {
        owner.createViewModel<VideoSelectDialogViewModel>().complete()
        return true
    }

    @Composable
    override fun Content() {
        val vm = viewModel<VideoSelectDialogViewModel>()
        val enableFilter by vm.enableFilter.collectAsState()
        val selection by vm.selection.collectAsState()
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.select_video_label), Modifier.weight(1f), fontWeight = FontWeight.Bold)
                Row(
                    Modifier.toggleable(enableFilter, role = Role.Switch) { vm.enableFilter.value = it },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.enable_filter), Modifier.padding(horizontal = 8.dp))
                    Switch(enableFilter, onCheckedChange = null)
                }
            }
            LazyColumn(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
                    .border(1.dp, MaterialTheme.colorScheme.outline)
                    .padding(1.dp),
            ) {
                items(vm.videoList) { item ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .toggleable(item.id in selection, role = Role.Checkbox) { vm.select(item.id, it) }
                            .padding(horizontal = 6.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(item.id in selection, onCheckedChange = null)
                        Text(item.name, Modifier.padding(start = 12.dp))
                    }
                    HorizontalDivider()
                }
            }
            Row(Modifier.align(Alignment.End)) {
                val totalTime = vm.videoList.sumOf { if (it.id in selection) it.duration else 0L } * 1000
                Text(stringResource(R.string.total_time_label), Modifier.padding(end = 10.dp))
                Text(formatTime(totalTime, totalTime))
            }
        }
    }

    companion object {
        fun setupOfflineVideoFilter() {
            UtComposeTask.launch(VideoSelectDialog::class.java.name) {
                showDialog(VideoSelectDialog())
            }
        }
    }
}

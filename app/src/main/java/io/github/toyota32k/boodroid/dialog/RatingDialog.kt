package io.github.toyota32k.boodroid.dialog

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.toyota32k.boodroid.R
import io.github.toyota32k.boodroid.compose.DropdownSelector
import io.github.toyota32k.boodroid.compose.MarkSelector
import io.github.toyota32k.boodroid.compose.RatingSelector
import io.github.toyota32k.boodroid.compose.Section
import io.github.toyota32k.boodroid.data.VideoItem
import io.github.toyota32k.boodroid.viewmodel.AppViewModel
import io.github.toyota32k.boodroid.viewmodel.RatingViewModel
import io.github.toyota32k.compose.dialog.UtComposeDialog
import io.github.toyota32k.compose.dialog.UtComposeTask
import io.github.toyota32k.compose.dialog.UtGuardColor
import io.github.toyota32k.compose.dialog.showConfirmMessageBox

/**
 * 動画の評価（Rating / Mark / Category）とオフライン登録を設定するダイアログ（Compose 版）。
 * ヘッダもフッタも持たず、値を変えるとすぐサーバーに送る。背景をタップすると閉じる。
 */
class RatingDialog : UtComposeDialog() {
    companion object {
        fun show(item: VideoItem) {
            UtComposeTask.launch(RatingDialog::class.java.name) {
                createViewModel<RatingViewModel>().prepare(item)
                showDialog(RatingDialog())
            }
        }

        private val LABEL_SIZE = 18.sp
        private val SPACING = 10.dp
        private val BUSY_COLOR = UtGuardColor.custom(Color(0x60000000))
    }

    init {
        draggable = true
        widthOption = WidthOption.LIMIT(480)
        heightOption = HeightOption.AUTO_SCROLL
        gravityOption = GravityOption.CENTER
        noHeader = true
        noFooter = true
    }

    override suspend fun confirmToCompletePositive(): Boolean {
        return !owner.createViewModel<RatingViewModel>().busy.value
    }

    override suspend fun confirmToCompleteNegative(): Boolean {
        return !owner.createViewModel<RatingViewModel>().offlineDataHandling.value
    }

    @Composable
    override fun Content() {
        val vm = viewModel<RatingViewModel>()
        val cap = AppViewModel.instance.capability.value
        // SideEffect の中だけで読む値は、by で受けると変化を購読できない（再コンポーズされない）ので、ここで読む
        val busy = vm.busy.collectAsState().value
        val prepared = vm.prepared.collectAsState().value
        val hasError by vm.hasError.collectAsState()
        SideEffect {
            // 読み込み中は暗くして進捗リングを出す。読み込んだ後（送信中）は、見た目を変えずに操作だけ止める。
            bodyGuardColor = if (prepared) UtGuardColor.TRANSPARENT else BUSY_COLOR
            centerProgressVisible = !prepared
            bodyGuardVisible = busy
        }
        LaunchedEffect(hasError) {
            if (hasError && !vm.errorReported) {
                vm.errorReported = true
                vm.launchSubTask {
                    showConfirmMessageBox(null, "cannot access the video item.")
                    onNegative()
                }
            }
        }

        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(SPACING)) {
            val name by vm.name.collectAsState()
            Text(
                name,
                fontSize = 18.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.extraSmall)
                    .padding(8.dp),
            )
            if (vm.supportRating) {
                Section(stringResource(R.string.rating_label), labelSize = LABEL_SIZE) {
                    val rating by vm.rating.collectAsState()
                    RatingSelector(cap.ratingList, rating) { vm.rating.value = it }
                }
            }
            if (vm.supportMark || vm.supportCategory) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalArrangement = Arrangement.spacedBy(SPACING)) {
                    if (vm.supportMark) {
                        Section(stringResource(R.string.mark_label), labelSize = LABEL_SIZE) {
                            val mark by vm.mark.collectAsState()
                            MarkSelector(cap.markList, isSelected = { it == mark }) { m, checked -> vm.mark.value = if (checked) m else 0 }
                        }
                    }
                    if (vm.supportCategory) {
                        Section(stringResource(R.string.category_label), labelSize = LABEL_SIZE) {
                            val category by vm.category.collectAsState()
                            DropdownSelector(cap.categoryList.map { it.label }, category, { vm.category.value = it }) { it }
                        }
                    }
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(35.dp), verticalArrangement = Arrangement.spacedBy(SPACING)) {
                if (vm.supportSyncItemSelection) {
                    Section(stringResource(R.string.sync_selection_label), labelSize = LABEL_SIZE) {
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            OutlinedButton(onClick = { AppViewModel.instance.syncToServer(); onPositive() }) {
                                Icon(painterResource(R.drawable.ic_up), contentDescription = null)
                            }
                            OutlinedButton(onClick = { AppViewModel.instance.syncFromServer(); onPositive() }) {
                                Icon(painterResource(R.drawable.ic_down), contentDescription = null)
                            }
                        }
                    }
                }
                Section(stringResource(R.string.offline_label), labelSize = LABEL_SIZE) {
                    OfflineSwitch(vm)
                }
            }
        }
    }

    @Composable
    private fun OfflineSwitch(vm: RatingViewModel) {
        val offline by vm.offline.collectAsState()
        val handling by vm.offlineDataHandling.collectAsState()
        val progress by vm.uploadProgress.collectAsState()
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Switch(checked = offline, onCheckedChange = { vm.offline.value = it })
            if (handling) {
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        progress = { progress / 100f },
                        modifier = Modifier.size(48.dp),
                        color = MaterialTheme.colorScheme.tertiary,
                        trackColor = MaterialTheme.colorScheme.surfaceBright,
                    )
                    Text("$progress", fontSize = 12.sp)
                }
            }
        }
    }
}

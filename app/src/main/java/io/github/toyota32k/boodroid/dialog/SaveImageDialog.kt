package io.github.toyota32k.boodroid.dialog

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.toyota32k.boodroid.R
import io.github.toyota32k.boodroid.compose.LabeledCheckbox
import io.github.toyota32k.compose.dialog.UtComposeDialog
import io.github.toyota32k.compose.dialog.UtComposeTaskViewModel
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * スナップショットをどうするか（ファイルに保存・壁紙に設定）を選ぶダイアログ（Compose 版）
 */
class SaveImageDialog : UtComposeDialog() {
    class SaveImageViewModel : UtComposeTaskViewModel() {
        val saveAsFile = MutableStateFlow(false)
        val setWallpaper = MutableStateFlow(false)
    }

    init {
        leftButtonType = ButtonType.CANCEL
        rightButtonType = ButtonType.DONE
        title = "Snapshot"
        gravityOption = GravityOption.CENTER
        widthOption = WidthOption.COMPACT
        heightOption = HeightOption.COMPACT
    }

    @Composable
    override fun Content() {
        val vm = viewModel<SaveImageViewModel>()
        val saveAsFile = vm.saveAsFile.collectAsState().value
        val setWallpaper = vm.setWallpaper.collectAsState().value
        SideEffect { rightButtonEnabled = saveAsFile || setWallpaper }

        Column(Modifier.padding(30.dp)) {
            LabeledCheckbox(stringResource(R.string.save_as_file), saveAsFile, { vm.saveAsFile.value = it })
            LabeledCheckbox(stringResource(R.string.wallpaper), setWallpaper, { vm.setWallpaper.value = it })
        }
    }
}

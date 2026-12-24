package io.github.toyota32k.boodroid.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.toyota32k.boodroid.R
import io.github.toyota32k.boodroid.compose.LabeledCheckbox
import io.github.toyota32k.boodroid.compose.Section
import io.github.toyota32k.compose.dialog.UtComposeDialog
import io.github.toyota32k.compose.dialog.UtComposeTaskViewModel
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * 画像の使いみち（ファイルに保存、または壁紙に設定）を選ぶダイアログ（Compose 版）
 */
class WallpaperDialog : UtComposeDialog() {
    class WallpaperDialogViewModel : UtComposeTaskViewModel() {
        val saveFile = MutableStateFlow(false)
        val useCropHint = MutableStateFlow(false)
        val lockScreen = MutableStateFlow(false)
        val homeScreen = MutableStateFlow(false)
    }

    init {
        leftButtonType = ButtonType.CANCEL
        rightButtonType = ButtonType.DONE
        title = "Wallpaper"
        gravityOption = GravityOption.CENTER
        widthOption = WidthOption.COMPACT
        heightOption = HeightOption.AUTO_SCROLL
    }

    @Composable
    override fun Content() {
        val vm = viewModel<WallpaperDialogViewModel>()
        val saveFile = vm.saveFile.collectAsState().value
        val lockScreen = vm.lockScreen.collectAsState().value
        val homeScreen = vm.homeScreen.collectAsState().value
        val useCropHint by vm.useCropHint.collectAsState()
        SideEffect { rightButtonEnabled = lockScreen || homeScreen || saveFile }

        Column(
            Modifier.width(IntrinsicSize.Max).padding(horizontal = 40.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Section(stringResource(R.string.file)) {
                LabeledCheckbox(stringResource(R.string.save_as_file), saveFile, { vm.saveFile.value = it }, Modifier.fillMaxWidth())
            }
            HorizontalDivider()
            Section(stringResource(R.string.wallpaper)) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .toggleable(useCropHint, enabled = !saveFile, role = Role.Switch) { vm.useCropHint.value = it }
                        .heightIn(min = 48.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.set_clop_hint), Modifier.weight(1f))
                    Switch(useCropHint, onCheckedChange = null, enabled = !saveFile)
                }
                LabeledCheckbox(stringResource(R.string.wallpaper_lock_screen), lockScreen, { vm.lockScreen.value = it }, Modifier.fillMaxWidth(), enabled = !saveFile)
                LabeledCheckbox(stringResource(R.string.wallpaper_home_screen), homeScreen, { vm.homeScreen.value = it }, Modifier.fillMaxWidth(), enabled = !saveFile)
            }
        }
    }
}

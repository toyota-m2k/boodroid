package io.github.toyota32k.boodroid.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.toyota32k.boodroid.BooApplication
import io.github.toyota32k.boodroid.R
import io.github.toyota32k.boodroid.common.PackageUtil
import io.github.toyota32k.boodroid.compose.LabeledCheckbox
import io.github.toyota32k.boodroid.compose.Section
import io.github.toyota32k.boodroid.data.Settings
import io.github.toyota32k.boodroid.viewmodel.AppViewModel
import io.github.toyota32k.compose.dialog.UtComposeDialog
import io.github.toyota32k.compose.dialog.UtComposeTask
import io.github.toyota32k.compose.dialog.UtComposeTaskViewModel
import io.github.toyota32k.compose.themes.BuiltInThemes
import io.github.toyota32k.compose.themes.ContrastLevel
import io.github.toyota32k.compose.themes.NightMode
import io.github.toyota32k.compose.themes.ThemeSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

/**
 * 環境設定ダイアログ（Compose 版）
 * テーマの変更は、選んだ時点で AppViewModel.themePreview を通して BooTheme が反映する。
 * 保存するのは OK のときだけで、キャンセルすると元のテーマに戻る。
 */
class PreferencesDialog : UtComposeDialog() {
    class PreferencesViewModel : UtComposeTaskViewModel() {
        private val settings = AppViewModel.instance.settings
        val dayNightMode = MutableStateFlow(settings.themeSettings.nightMode)
        val theme = MutableStateFlow(settings.themeSettings.theme)
        val contrastLevel = MutableStateFlow(settings.themeSettings.contrast)
        val showTitleOnScreen = MutableStateFlow(settings.showTitleOnScreen)
        val loopPlayback = MutableStateFlow(settings.loopPlayback)
        /** 入力中の文字列（空のこともある） */
        val slideInterval = MutableStateFlow(settings.slideInterval.toString())

        init {
            combine(theme, contrastLevel, dayNightMode, ::ThemeSettings)
                .onEach { AppViewModel.instance.setThemePreview(it) }
                .launchIn(viewModelScope)
        }

        /** OK（保存後）・キャンセルのどちらで閉じても呼ばれる。以後は、保存されている設定に従う。 */
        override fun onCleared() {
            AppViewModel.instance.setThemePreview(null)
            super.onCleared()
        }

        fun save() {
            val current = AppViewModel.instance.settings
            Settings(current,
                themeSettings = ThemeSettings(theme.value, contrastLevel.value, dayNightMode.value),
                showTitleOnScreen = showTitleOnScreen.value,
                loopPlayback = loopPlayback.value,
                slideInterval = slideInterval.value.toIntOrNull() ?: current.slideInterval)
            .save(BooApplication.instance, needRefresh = false)
        }
    }

    init {
        val context = BooApplication.instance
        title = "${PackageUtil.appName(context)} v${PackageUtil.getVersion(context)}"
        heightOption = HeightOption.AUTO_SCROLL
        widthOption = WidthOption.LIMIT(400)
        leftButtonType = ButtonType.CANCEL
        rightButtonType = ButtonType.OK
        gravityOption = GravityOption.CENTER
        draggable = true
    }

    @Composable
    override fun Content() {
        val vm = viewModel<PreferencesViewModel>()
        val slideInterval = vm.slideInterval.collectAsState().value
        SideEffect { rightButtonEnabled = slideInterval.toIntOrNull() != null }

        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Group(R.string.player_text) {
                val showTitle by vm.showTitleOnScreen.collectAsState()
                val loop by vm.loopPlayback.collectAsState()
                LabeledCheckbox(stringResource(R.string.show_title_on_screen), showTitle, { vm.showTitleOnScreen.value = it }, Modifier.fillMaxWidth())
                LabeledCheckbox(stringResource(R.string.loop_playback), loop, { vm.loopPlayback.value = it }, Modifier.fillMaxWidth())
            }
            Group(R.string.slide_interval_title) {
                OutlinedTextField(
                    value = slideInterval,
                    onValueChange = { text -> vm.slideInterval.value = text.filter { it in '0'..'9' } },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    isError = slideInterval.toIntOrNull() == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
            Group(R.string.color_variation_title) {
                Dropdown(R.string.day_night_hint, NightMode.entries, vm.dayNightMode) { it.toString() }
                Dropdown(R.string.color_contrast_hint, ContrastLevel.entries, vm.contrastLevel) { it.toString() }
                Dropdown(R.string.theme_hint, BuiltInThemes.all, vm.theme) { it.name }
            }
        }
    }

    @Composable
    private fun Group(titleId: Int, content: @Composable ColumnScope.() -> Unit) {
        Section(stringResource(titleId)) {
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(4.dp), content = content)
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun <T> Dropdown(hintId: Int, items: List<T>, value: MutableStateFlow<T>, label: (T) -> String) {
        val selected by value.collectAsState()
        var expanded by remember { mutableStateOf(false) }
        ExposedDropdownMenuBox(expanded, onExpandedChange = { expanded = it }) {
            TextField(
                value = label(selected),
                onValueChange = {},
                modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                readOnly = true,
                singleLine = true,
                label = { Text(stringResource(hintId)) },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                colors = ExposedDropdownMenuDefaults.textFieldColors(),
            )
            ExposedDropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                items.forEach { item ->
                    DropdownMenuItem(
                        text = { Text(label(item)) },
                        onClick = {
                            value.value = item
                            expanded = false
                        },
                        contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                    )
                }
            }
        }
    }

    companion object {
        fun show() {
            UtComposeTask.launch(PreferencesDialog::class.java.name) {
                val vm = createViewModel<PreferencesViewModel>()
                if (showDialog(PreferencesDialog()).status.ok) {
                    vm.save()
                }
            }
        }
    }
}

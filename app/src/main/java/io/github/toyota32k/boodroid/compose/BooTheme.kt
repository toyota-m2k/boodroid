package io.github.toyota32k.boodroid.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import io.github.toyota32k.boodroid.viewmodel.AppViewModel
import io.github.toyota32k.compose.themes.UtTheme

/**
 * アプリのテーマ。環境設定で選ばれたテーマ・コントラスト・昼夜に従い、設定が変わるとすぐに反映する。
 * 環境設定ダイアログの表示中は、保存前でも、そこで選択中のテーマを反映する。
 *
 * ウィンドウの背景（XML のテーマ）は端末の昼夜に従うので、ステータスバーの下なども含めて、画面全体に背景色を塗る。
 */
@Composable
fun BooTheme(content: @Composable () -> Unit) {
    val settings by AppViewModel.instance.settingsFlow.collectAsState()
    val preview by AppViewModel.instance.themePreview.collectAsState()
    UtTheme(preview ?: settings.themeSettings) {
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            content()
        }
    }
}

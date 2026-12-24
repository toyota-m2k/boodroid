package io.github.toyota32k.boodroid

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import io.github.toyota32k.boodroid.compose.BooTheme
import io.github.toyota32k.boodroid.compose.wallpaper.WallpaperScreen
import io.github.toyota32k.boodroid.viewmodel.WallpaperViewModel
import io.github.toyota32k.compose.dialog.UtComposeDialogHost
import io.github.toyota32k.logger.UtLog

/**
 * 画像を切り抜いて、ファイルに保存、または壁紙に設定する画面
 */
class WallpaperActivity : ComponentActivity() {
    private val logger = UtLog("WP", BooApplication.logger)
    private val viewModel: WallpaperViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!viewModel.prepare(intent)) {
            logger.error("cannot start WallpaperActivity")
            finish()
            return
        }
        enableEdgeToEdge()
        // ステータスバーとナビゲーションバーを隠す（スワイプで一時的に表示される）
        WindowCompat.getInsetsController(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        setContent {
            BooTheme {
                UtComposeDialogHost {
                    val finished by viewModel.finished.collectAsState()
                    LaunchedEffect(finished) {
                        if (finished) finish()
                    }
                    WallpaperScreen(viewModel, onCancel = ::finish)
                }
            }
        }
    }
}

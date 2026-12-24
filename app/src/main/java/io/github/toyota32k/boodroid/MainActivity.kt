package io.github.toyota32k.boodroid

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.media.session.MediaSession
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import io.github.toyota32k.boodroid.common.compatGetParcelableExtra
import io.github.toyota32k.boodroid.common.compatRegisterReceiver
import io.github.toyota32k.boodroid.compose.BooTheme
import io.github.toyota32k.boodroid.compose.main.MainScreen
import io.github.toyota32k.boodroid.viewmodel.AppViewModel
import io.github.toyota32k.boodroid.viewmodel.MainViewModel
import io.github.toyota32k.compose.dialog.UtComposeDialogHost
import io.github.toyota32k.compose.dialog.UtComposeTask
import io.github.toyota32k.compose.dialog.showRadioSelectionBox
import io.github.toyota32k.compose.dialog.showYesNoMessageBox
import io.github.toyota32k.lib.player.model.PlayerControllerModel
import io.github.toyota32k.lib.player.model.PlayerControllerModel.WindowMode
import io.github.toyota32k.lib.player.model.PlaylistPlayerModel
import io.github.toyota32k.lib.themes.ThemeDelegate
import io.github.toyota32k.logger.UtLog
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

/**
 * メイン画面。
 *
 * PinP をサポートするため、AndroidManifest の configChanges で、回転しても作り直されないようにしている。
 * 縦横のレイアウトの切り替えは、MainScreen（Compose）が行う。
 */
class MainActivity : AppCompatActivity() {
    private val logger = UtLog("Main", BooApplication.logger)
    private val viewModel :MainViewModel by lazy { MainViewModel.instanceFor(this) }
    private val appViewModel:AppViewModel by lazy { AppViewModel.instance }
    private val controlPanelModel: PlayerControllerModel get() = viewModel.controlPanelModel
    private val playerModel get() = controlPanelModel.playerModel

    private val mediaSession by lazy { MediaSession(this, "Boo") }

    override fun onCreate(savedInstanceState: Bundle?) {
        appViewModel.settings.applyTheme(this, ThemeDelegate.ApplyMode.IMMEDIATE)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            BooTheme {
                UtComposeDialogHost {
                    // ダイアログの表示中は、ダイアログの戻るキー処理が優先される
                    val windowMode by controlPanelModel.windowMode.collectAsState()
                    BackHandler(enabled = windowMode != WindowMode.PINP) { onBackKey() }
                    MainScreen(viewModel, onSelectSecureMode = ::selectSecureMode)
                }
            }
        }

        // 認証が必要なサーバーでは、画面のキャプチャを禁止する
        appViewModel.capability
            .onEach { cap -> setSecureMode(cap.needAuth) }
            .launchIn(lifecycleScope)

        // 設定でテーマが変更されたら反映する（変更がなければ何も起きない）
        appViewModel.settingsFlow
            .onEach { it.applyTheme(this, ThemeDelegate.ApplyMode.RECREATE) }
            .launchIn(lifecycleScope)

        controlPanelModel.windowMode
            .onEach { mode ->
                when (mode) {
                    WindowMode.NORMAL-> layoutForNormal()
                    WindowMode.FULLSCREEN->layoutForFullscreen()
                    WindowMode.PINP->layoutForPinP()
                }
            }
            .launchIn(lifecycleScope)

        handleUriInIntent(intent)

        startPlayerService()

        // Headset Button 対応
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // ヘッドセットからのボタンイベント監視を開始
            mediaSession.isActive = true
            mediaSession.setCallback(object: MediaSession.Callback() {
                override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
                    val action = mediaButtonIntent.action
                    if (Intent.ACTION_MEDIA_BUTTON == action) {
                        val event = mediaButtonIntent.compatGetParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
                        if (event?.action == KeyEvent.ACTION_DOWN) {
                            when (event.keyCode) {
                                KeyEvent.KEYCODE_MEDIA_PLAY -> playerModel.togglePlay()
                                KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_MEDIA_STOP -> playerModel.stop()
                                KeyEvent.KEYCODE_MEDIA_NEXT -> appViewModel.videoListSource?.next()
                                KeyEvent.KEYCODE_MEDIA_PREVIOUS -> appViewModel.videoListSource?.previous()
                                // 他のキーコードに対する処理を追加
                            }
                        }
                    }
                    return super.onMediaButtonEvent(mediaButtonIntent)
                }
            })
        }
    }

    // region セキュアモード（画面のキャプチャの許可・禁止）

    private fun setSecureMode(sm:Boolean) {
        if (sm) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    private fun selectSecureMode() {
        val current = (window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
        UtComposeTask.launch("setSecureMode") {
            val index = showRadioSelectionBox("Secure Mode", listOf("Allow Capture", "Disallow Capture"), if(current) 1 else 0)
            if (index >= 0) {
                setSecureMode(index == 1)
            }
        }
    }

    // endregion

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleUriInIntent(intent)
    }

    private var playerServiceIntent:Intent? = null
    private fun startPlayerService() {
        try {
            logger.info("startForegroundService calling.")
            Intent(this, PlayerNotificationService::class.java).also { intent->
                playerServiceIntent = intent
                startForegroundService(intent)
            }
        } catch(e:Throwable) {
            logger.stackTrace(e, "cannot start service.")
        }
    }

    private fun stopPlayerService() {
        logger.debug()
        playerServiceIntent?.also { intent->
            stopService(intent)
        }
    }

    private fun isAcceptableUrl(url:String?):Boolean {
        if(url==null) return false
        if(!url.startsWith("https://")) return false
        val host = url.toUri().host ?: return false
        return host.contains("youtube.com")||host.contains("youtu.be")
    }

    private fun handleUriInIntent(intent:Intent?) : Boolean {
        if(intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            intent.getStringExtra(Intent.EXTRA_TEXT)?.let {
                logger.debug(it)
                if(isAcceptableUrl(it)) {
                    viewModel.registerYouTubeUrl(it)
                    return true
                }
            }
        }
        return false
    }

    private var mPlayingOnPause = false
    override fun onResume() {
        super.onResume()
        logger.debug()
        keepScreenOn(true)
        if (appViewModel.needAuth) {
            // セキュアなサーバーの場合は必ず認証する
            appViewModel.authentication.withAuth(force=true) {
                if (mPlayingOnPause) {
                    // onPauseで再生を止めた場合再生を再開
                    mPlayingOnPause = false
                    viewModel.playerModel.play()
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        logger.debug()
        keepScreenOn(false)
        appViewModel.storeCurrentPlayingInfo(false)
        mPlayingOnPause = false
        if (appViewModel.needAuth) {
            appViewModel.authentication.reset()
            mPlayingOnPause = viewModel.playerModel.isPlaying.value
            if (mPlayingOnPause) {
                // セキュアなサーバーの場合は再生を止める
                viewModel.playerModel.pause()
            }
        }
    }

    private fun keepScreenOn(sw:Boolean) {
        if(sw) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // region 画面モード（リストの表示・非表示は MainScreen が行う）

    private val insetsController get() = WindowCompat.getInsetsController(window, window.decorView)

    private fun layoutForFullscreen() {
        logger.debug()
        controlPanelModel.showControlPanel.value = false
        keepScreenOn(true)
        insetsController.hide(WindowInsetsCompat.Type.systemBars())
    }

    private fun layoutForNormal() {
        logger.debug()
        controlPanelModel.showControlPanel.value = true
        keepScreenOn(false)
        insetsController.show(WindowInsetsCompat.Type.systemBars())
    }

    private fun layoutForPinP() {
        logger.debug()
        if (appViewModel.needAuth) return   // 認証ができないので PinPは禁止
        controlPanelModel.showControlPanel.value = false
        enterPinP()
    }

    // endregion

    override fun onDestroy() {
        logger.debug()
        // ヘッドセットからのボタンイベント監視を終了
        mediaSession.isActive = false
        mediaSession.setCallback(null)
        super.onDestroy()
    }

    private fun onBackKey() {
        if (controlPanelModel.windowMode.value == WindowMode.FULLSCREEN) {
            controlPanelModel.setWindowMode(WindowMode.NORMAL)
        } else {
            queryToFinish()
        }
    }

    private fun queryToFinish() {
        UtComposeTask.launch("finish") {
            if(showYesNoMessageBox("BooDroid", "Finish BooDroid")) {
                stopPlayerService()
                finishAndRemoveTask()
            }
        }
    }

    // region PinP
    private var isPinP = false
    /**
     * PinPに遷移する
     * （PinPから通常モードへの遷移はシステムに任せる。というより、そのようなAPIは存在しない。）
     */
    private fun enterPinP() {
        if(isPinP) return
        val size = controlPanelModel.playerModel.videoSize.value

        val w = size?.width ?: 100
        val h = size?.height ?: 100
        val ro = Rational(w, h)
        val rational = when {
            ro.isNaN || ro.isInfinite || ro.isZero -> Rational(1, 1)
            ro.toFloat() > 2.39 -> Rational(239, 100)
            ro.toFloat() < 1 / 2.39 -> Rational(100, 239)
            else -> ro
        }
        val param = PictureInPictureParams.Builder()
            .setAspectRatio(rational)
            .setActions(listOf(playAction, pauseAction, nextAction))
            .build()
        if (!enterPictureInPictureMode(param)) {
            logger.error("cannot enter PinP mode.")
            controlPanelModel.setWindowMode(WindowMode.NORMAL)
        }
    }

    /**
     * PinP中のアクション
     */
    private enum class Action(val code:Int) {
        PLAY(1),
        PAUSE(2),
        NEXT(3),
    }

    private val pinpBroadcastReceiver: BroadcastReceiver by lazy {       // PinP中のコマンド（ブロードキャスト）を受け取るレシーバー
        object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent == null || intent.action != INTENT_NAME) {
                    return
                }
                when (intent.getIntExtra(ACTION_TYPE_KEY, -1)) {
                    Action.PAUSE.code -> controlPanelModel.playerModel.stop()
                    Action.PLAY.code -> controlPanelModel.playerModel.play()
                    Action.NEXT.code -> (controlPanelModel.playerModel as PlaylistPlayerModel).next()
                    else -> {}
                }
            }
        }
    }

    /**
     * PinP内のボタン
     */
    private fun createPinPAction(action: Action, @DrawableRes iconId: Int, @StringRes titleId: Int): RemoteAction {
        val title = getText(titleId)
        val pendingIntent = PendingIntent.getBroadcast(
            this, action.code,
            Intent(INTENT_NAME).setPackage(packageName).putExtra(ACTION_TYPE_KEY, action.code), PendingIntent.FLAG_IMMUTABLE)
        return RemoteAction(Icon.createWithResource(this, iconId), title, title, pendingIntent)
    }
    private val playAction by lazy { createPinPAction(Action.PLAY, R.drawable.ic_play, R.string.play) }
    private val pauseAction by lazy { createPinPAction(Action.PAUSE, R.drawable.ic_pause, R.string.pause) }
    private val nextAction by lazy { createPinPAction(Action.NEXT, R.drawable.ic_next, R.string.skipNext) }

    private var pinpJob:Job? = null
    /**
     * PinPモードが開始される
     */
    private fun onEnterPinP() {
        logger.debug()
        isPinP = true

        pinpJob = controlPanelModel.playerModel.isPlaying.onEach { playing->
            playAction.isEnabled = !playing
            pauseAction.isEnabled = playing
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                playAction.setShouldShowIcon(!playing)
                pauseAction.setShouldShowIcon(playing)
            }
        }.launchIn(lifecycleScope)

        compatRegisterReceiver(pinpBroadcastReceiver, IntentFilter(INTENT_NAME), exported = false)
    }

    /**
     * PinPモードが終了する
     */
    private fun onExitPinP() {
        logger.debug()
        isPinP = false
        pinpJob?.cancel()
        pinpJob = null
        unregisterReceiver(pinpBroadcastReceiver)
        controlPanelModel.setWindowMode(WindowMode.NORMAL)
    }

    /**
     * PinPモードが変更されるときの通知
     */
    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        logger.debug("pinp=$isInPictureInPictureMode")
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        if(!isInPictureInPictureMode) {
            onExitPinP()
        } else {
            onEnterPinP()
        }
    }

    // endregion

    companion object {
        private const val INTENT_NAME = "io.github.toyota32k.boodroid.PLAYER_ACTION"
        private const val ACTION_TYPE_KEY = "ActionType"
    }
}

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
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import io.github.toyota32k.binder.Binder
import io.github.toyota32k.binder.BoolConvert
import io.github.toyota32k.binder.command.bindCommand
import io.github.toyota32k.binder.multiVisibilityBinding
import io.github.toyota32k.binder.textBinding
import io.github.toyota32k.binder.visibilityBinding
import io.github.toyota32k.boodroid.common.compatGetParcelableExtra
import io.github.toyota32k.boodroid.common.compatRegisterReceiver
import io.github.toyota32k.boodroid.compose.ComposeMigrationFlags
import io.github.toyota32k.boodroid.compose.main.MainActions
import io.github.toyota32k.boodroid.compose.main.MainScreen
import io.github.toyota32k.boodroid.compose.main.MainScreenHostState
import io.github.toyota32k.boodroid.compose.main.MainUiState
import io.github.toyota32k.boodroid.compose.main.VideoRowUiState
import io.github.toyota32k.boodroid.compose.theme.BooTheme
import io.github.toyota32k.boodroid.data.VideoItem
import io.github.toyota32k.boodroid.databinding.ActivityMainBinding
import io.github.toyota32k.boodroid.databinding.PanelVideoListBinding
import io.github.toyota32k.boodroid.databinding.ViewMainPlayerBinding
import io.github.toyota32k.boodroid.dialog.RatingDialog
import io.github.toyota32k.boodroid.viewmodel.AppViewModel
import io.github.toyota32k.boodroid.viewmodel.MainViewModel
import io.github.toyota32k.dialog.UtDialogConfig
import io.github.toyota32k.dialog.UtDialogHelper
import io.github.toyota32k.dialog.UtRadioSelectionBox
import io.github.toyota32k.dialog.broker.IUtActivityBrokerStoreProvider
import io.github.toyota32k.dialog.broker.UtActivityBrokerStore
import io.github.toyota32k.dialog.broker.UtPermissionBroker
import io.github.toyota32k.dialog.broker.pickers.UtCreateFilePicker
import io.github.toyota32k.dialog.mortal.UtMortalActivity
import io.github.toyota32k.dialog.task.UtImmortalTask
import io.github.toyota32k.dialog.task.showYesNoMessageBox
import io.github.toyota32k.lib.player.model.PlayerControllerModel
import io.github.toyota32k.lib.player.model.PlayerControllerModel.WindowMode
import io.github.toyota32k.lib.player.model.PlaylistPlayerModel
import io.github.toyota32k.lib.player.view.VideoPlayerView
import io.github.toyota32k.logger.UtLog
import io.github.toyota32k.utils.android.CompatBackKeyDispatcher
import io.github.toyota32k.utils.gesture.Direction
import io.github.toyota32k.utils.gesture.UtScaleGestureManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch

class MainActivity : UtMortalActivity(), IUtActivityBrokerStoreProvider {
    override val logger = UtLog("Main", BooApplication.logger)
    override val activityBrokers = UtActivityBrokerStore(this, UtCreateFilePicker(), UtPermissionBroker())

    private val binder = Binder()
    private val viewModel :MainViewModel by lazy { MainViewModel.instanceFor(this) }
    private val appViewModel:AppViewModel by lazy { AppViewModel.instance }
    private val controlPanelModel: PlayerControllerModel get() = viewModel.controlPanelModel
    private val playerModel get() = controlPanelModel.playerModel

    private lateinit var controls: ActivityMainBinding
    private lateinit var panel: PanelVideoListBinding

    private var landscape:Boolean? = null
    private val Configuration.isLandscape : Boolean
        get() = this.orientation == Configuration.ORIENTATION_LANDSCAPE

    private lateinit var gestureManager: UtScaleGestureManager

    /**
     * リストパネルの表示状態（Normal: 表示 / Fullscreen, PinP: 非表示）と、現在のコンテンツが Compose かどうかを保持する。
     * layoutForNormal / layoutForFullscreen / onEnterPinP は、setListPanelVisible() 経由でこの状態を更新し、
     * 旧レイアウト(XML)の場合のみ controls のビューに反映する。
     */
    private val mainScreenHostState = MainScreenHostState()

    /**
     * 普通のActivityなら、onCreate()の中で setContentViewしてバインドするが、PinPをサポートするために、
     * AndroidManifestで、
     * > android:configChanges="screenSize|smallestScreenSize|screenLayout|orientation"
     * を指定する必要があり、デバイスを回転しても onCreate()が呼ばれなくなったので、
     * 回転に伴うリソースの切り替えを、onConfigurationChanged から自前で実装する必要が生じた。
     * そのため、setContentViewがらみの処理を切り出しておく。
     */
    private fun initViews() {
        logger.debug("mode=${controlPanelModel.windowMode.value}")

        if (ComposeMigrationFlags.mainActivityCompose.get()) {
            initComposeViews()
        } else {
            initLegacyViews()
        }
    }

    /**
     * 旧レイアウト (activity_main.xml + ViewBinding) による初期化
     */
    private fun initLegacyViews() {
        mainScreenHostState.composeActive = false

        controls = ActivityMainBinding.inflate(layoutInflater)
        panel = PanelVideoListBinding.bind(controls.videoListPanel)
        setContentView(controls.root)

        binder.reset()
        binder.owner(this)

//        playerView = findViewById(R.id.player)
//        controlPanel = findViewById(R.id.controller)
//        videoListView = findViewById(R.id.video_list)
//        splitter = findViewById(R.id.splitter)
//
//        listPanel = findViewById(R.id.video_list_panel)

        panel.videoList.bindViewModel(binder)

//        val selectButton = findViewById<ImageButton>(R.id.select_button)
//        val upButton = findViewById<ImageButton>(R.id.up_button)
//        val downButton = findViewById<ImageButton>(R.id.down_button)
//        val syncButton = findViewById<ImageButton>(R.id.sync_button)
//        val offlineButton = findViewById<ImageButton>(R.id.offline_button)
//        val onlineButton = findViewById<ImageButton>(R.id.online_button)
//        val refreshButton = findViewById<ImageButton>(R.id.refresh_button)
//        val settingButton = findViewById<ImageButton>(R.id.setting_button)
//        val titleText = findViewById<TextView>(R.id.title_text)

        binder
            .owner(this)
            .bindCommand(viewModel.selectOfflineVideoCommand, panel.selectButton)
            .bindCommand(viewModel.setupOfflineModeCommand, panel.onlineButton,panel.offlineButton)
//            .bindCommand(viewModel.syncWithServerCommand, panel.syncButton)
            .bindCommand(appViewModel.refreshCommand, panel.refreshButton, true)
//            .bindCommand(appViewModel.settingCommand, panel.settingButton)
            .bindCommand(appViewModel.hostSettingsCommand, panel.hostButton)
            .bindCommand(appViewModel.preferencesCommand, panel.settingButton)
//            .bindCommand(controlPanelModel.commandPlayerTapped, this::onPlayerTapped)
            // リロードボタンは オンラインモードのときだけ表示する
            .visibilityBinding(panel.refreshButton, appViewModel.offlineModeFlow, BoolConvert.Inverse)
            // オフラインボタンは、オンラインモードで、オフラインモード対応サーバーの場合だけ表示する。
            .visibilityBinding(panel.offlineButton, combine(appViewModel.offlineModeFlow,viewModel.offlineModeAvailable) {off,av-> !off && av })
            // 選択アイテム同期ボタンは、オンラインモードで、サーバーがアイテム選択に対応している場合だけ表示する。
//            .visibilityBinding(panel.syncButton, combine(appViewModel.offlineModeFlow,viewModel.syncCommandAvailable) {off,av-> !off && av })
            // オンラインボタン、再生アイテム選択ボタンは、オフラインモードの場合のみ表示する。
            .multiVisibilityBinding(arrayOf(panel.onlineButton,panel.selectButton), appViewModel.offlineModeFlow)
            .visibilityBinding(controls.titleText, appViewModel.showTitleOnScreen)
            .textBinding(controls.titleText, playerModel.currentSource.map { it?.name ?: ""})
            .visibilityBinding(controls.privacyGuard, viewModel.privacyGuard)

        controls.videoViewer.bindViewModel(controlPanelModel, binder)

        when(controlPanelModel.windowMode.value) {
            WindowMode.FULLSCREEN -> layoutForFullscreen()
            WindowMode.NORMAL -> layoutForNormal()
            else -> { logger.error("unexpected state on windowMode.") }
        }

//        viewModel.playerModel.requestAuthentication.bind(this) { current->
//            UtImmortalSimpleTask.run {
//                appViewModel.authentication.authentication(true)
//                viewModel.playerModel.playAt(current.source, current.position)
//                true
//            }
//        }

//        if(!viewModel.serverAvailable) {
//            appViewModel.settingCommand.invoke()
//        }


        // 最近(2024/3/28現在)のAndroid Studioのテンプレートが書き出すコード（２）
//        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
//            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
//            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
//            insets
//        }
        setupWindowInsetsListener(controls.root, UtDialogConfig.SystemZone.SYSTEM_BARS)
//        {
//            if (controlPanelModel.windowMode.value == WindowMode.FULLSCREEN) {
//                SupportInsetsType.SYS_IME
//            } else {
//                SupportInsetsType.ALL
//            }
//        }

        // Gesture / Scaling
        setupGestureManager(controls.videoViewer)
    }

    /**
     * プレイヤービューに対するジェスチャー（タップ／ロングタップ／ダブルタップ／縦フリック／拡大・スクロール）を設定する。
     * VideoPlayerView のインスタンスごとに１回だけ呼ぶこと。
     */
    private fun setupGestureManager(videoViewer: VideoPlayerView) {
        gestureManager = UtScaleGestureManager(this.applicationContext, enableDoubleTap = true, videoViewer.manipulationTarget, minScale = 1f)
            .setup(this) {
                onTap {
                    playerModel.togglePlay()
                }
                onLongTap {
                    selectSecureMode()
                }
                onDoubleTap {
                    gestureManager.agent.resetScrollAndScale()
                }
                onFlickVertical { event->
                    val mode = controlPanelModel.windowMode.value
                    when {
                        mode == WindowMode.FULLSCREEN && event.direction== Direction.Start -> controlPanelModel.setWindowMode(WindowMode.NORMAL)
                        mode == WindowMode.NORMAL && event.direction == Direction.End -> controlPanelModel.setWindowMode(WindowMode.FULLSCREEN)
                        else -> { logger.error("unexpected state on windowMode.") }
                    }
                }
            }
    }

    // region Compose (ComposeMigrationFlags.mainActivityCompose)

    /**
     * Compose (MainScreen) による初期化。
     * 旧レイアウトと同様、回転のたびに呼ばれてコンテンツ (ComposeView) を作り直す。controls / panel には触らない。
     */
    private fun initComposeViews() {
        mainScreenHostState.composeActive = true

        // setContentView() の中でコンポジション（= createPlayerView() でのバインド）が実行される可能性があるので、
        // binder のリセットは、それより前に行っておく。
        binder.reset()
        binder.owner(this)

        val isLandscape = landscape ?: resources.configuration.isLandscape
        val actions = MainActions(
            onSelectOfflineVideo = { viewModel.selectOfflineVideoCommand.invoke() },
            onSetupOfflineMode = { viewModel.setupOfflineModeCommand.invoke() },
            onRefresh = { appViewModel.refreshCommand.invoke(true) },
            onHostSettings = { appViewModel.hostSettingsCommand.invoke() },
            onPreferences = { appViewModel.preferencesCommand.invoke() },
            onVideoClick = ::onVideoItemTapped,
        )
        val composeView = ComposeView(this).apply {
            setContent {
                BooTheme {
                    MainScreenHost(isLandscape, actions)
                }
            }
        }
        setContentView(composeView)

        when(controlPanelModel.windowMode.value) {
            WindowMode.FULLSCREEN -> layoutForFullscreen()
            WindowMode.NORMAL -> layoutForNormal()
            else -> { logger.error("unexpected state on windowMode.") }
        }

        setupWindowInsetsListener(composeView, UtDialogConfig.SystemZone.SYSTEM_BARS)
    }

    /**
     * 既存の ViewModel のフローから MainUiState を組み立てて MainScreen を表示する。
     * - 初期値は StateFlow.value から得るので、最初のフレームから正しい状態になる。
     * - PinP からの復帰でライフサイクル依存の collect が止まる問題があるので、collectAsStateWithLifecycle は使わない。
     *   リストパネルの表示状態は、windowMode を collect せず、mainScreenHostState から得る。
     */
    @Composable
    private fun MainScreenHost(isLandscape: Boolean, actions: MainActions) {
        val offlineMode by appViewModel.offlineModeFlow.collectAsState()
        val capability by appViewModel.capability.collectAsState()
        val authenticated by appViewModel.authentication.authenticated.collectAsState()
        val showTitle by appViewModel.showTitleOnScreen.collectAsState()
        val currentSource by appViewModel.currentSource.collectAsState()
        val playingSource by playerModel.currentSource.collectAsState()
        val listSource by appViewModel.videoListSourceFlow.collectAsState()
        val videos = remember(listSource) {
            listSource.list.mapIndexed { index, item ->
                // id の一意性はサーバー任せなので、キーにはインデックスを含める
                VideoRowUiState(key = "$index:${item.id}", id = item.id, name = item.name)
            }
        }
        val state = MainUiState(
            isLandscape = isLandscape,
            showListPanel = mainScreenHostState.showListPanel,
            offlineMode = offlineMode,
            offlineModeAvailable = !capability.needAuth,
            showTitle = showTitle,
            title = playingSource?.name ?: "",
            privacyGuard = !authenticated && capability.needAuth,
            videos = videos,
            currentVideoId = currentSource?.id,
        )
        MainScreen(state = state, actions = actions, modifier = Modifier.fillMaxSize()) {
            AndroidView(
                factory = { createPlayerView() },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    /**
     * Compose版のプレイヤービューを作成する（AndroidView の factory から、ビューのインスタンスごとに１回だけ呼ばれる）。
     * 旧レイアウトの video_viewer と同じ属性、同じバインド、同じジェスチャー設定。
     */
    private fun createPlayerView(): VideoPlayerView {
        val videoViewer = ViewMainPlayerBinding.inflate(layoutInflater).root
        videoViewer.bindViewModel(controlPanelModel, binder)
        setupGestureManager(videoViewer)
        return videoViewer
    }

    /**
     * Compose版のリストアイテムがタップされた（VideoListView.onItemTapped と同じ処理）。
     * - 再生中のアイテムなら RatingDialog を開く（VideoItem の場合のみ）
     * - それ以外なら、そのアイテムを再生する
     */
    private fun onVideoItemTapped(index: Int) {
        val listSource = appViewModel.videoListSource ?: return
        val videoItem = listSource.list.getOrNull(index) ?: return
        if (appViewModel.currentSource.value == videoItem) {
            if (videoItem is VideoItem) {
                RatingDialog.show(videoItem)
            }
        } else {
            listSource.setCurrentSource(videoItem)
        }
    }

    // endregion

//    private var updatingTheme:Boolean = false
//    fun restartActivityToUpdateTheme() {
//        updatingTheme = true
//        finish()
//        startActivity(Intent(this, MainActivity::class.java))
//    }

    private val mediaSession by lazy { MediaSession(this, "Boo") }
    private val compatBackKeyDispatcher = CompatBackKeyDispatcher()


    fun selectSecureMode() {
        val current = (window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE) != 0
        UtImmortalTask.launchTask("setSecureMode") {
            val next = showDialog(taskName) { UtRadioSelectionBox.create("Secure Mode", arrayOf("Allow Capture", "Disallow Capture"), if(current) 1 else 0) }.selectedIndex == 1
            if(current!=next) {
                if(next) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }
        }
    }

    private fun setSecureMode(sm:Boolean) {
        if (sm) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    private var watchingSecureMode:Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        //setTheme(AppViewModel.instance.settings.themeId)
        appViewModel.settings.applyTheme(this)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()  // 最近(2024/3/28現在)のAndroid Studioのテンプレートが書き出すコード（１）。。。タブレットでステータスバーなどによってクライアント領域が不正になる現象が回避できるっぽい。、

        landscape = resources.configuration.isLandscape
        initViews()

        if (!watchingSecureMode) {
            logger.debug("WSM: begin")
            watchingSecureMode = true

            appViewModel.capability.onEach { cap ->
                setSecureMode(cap.needAuth)
            }.onCompletion {
                logger.debug("WSM: end")
                watchingSecureMode = false
            }.launchIn(lifecycleScope)
        } else {
            logger.debug("WSM: already watching")
        }
//        lifecycleScope.launch {
//            repeatOnLifecycle(Lifecycle.State.STARTED) {
//                logger.debug("collection START")
//                AppViewModel.instance.controlPanelModel.windowMode.collect { mode->
//                    when (mode) {
//                        ControlPanelModel.WindowMode.NORMAL-> layoutForNormal()
//                        ControlPanelModel.WindowMode.FULLSCREEN->layoutForFullscreen()
//                        ControlPanelModel.WindowMode.PINP->layoutForPinP()
//                    }
//                }
//            }
//            logger.debug("collection END")
//        }

        controlPanelModel.windowMode
            .onEach { mode ->
                when (mode) {
                    WindowMode.NORMAL-> layoutForNormal()
                    WindowMode.FULLSCREEN->layoutForFullscreen()
                    WindowMode.PINP->layoutForPinP()
                }
            }
            .onStart { logger.debug("mode collection BEGIN") }
            .onCompletion { logger.debug("mode collection END") }
            .launchIn(viewModel.viewModelScope)
//            .launchIn(lifecycleScope)

        // 最初は lifecycleScopeを使っていたが、PinPから復帰したとき、
        // onPictureInPictureModeChanged --> onConfigurationChanged の間に、lifecycleScope（windowsModeの監視のonEach）が終了し、
        // その後、onConfigurationChangedや、onResumeで、onEachを再開を試みたが、どういうわけか、開始されない（なぜだろう）。
        // repeatOnLifecycle を使う方法も試したが、そもそも、PinPからの復帰では、onStartが来ないので役に立たなかった。
        // ちなみに、PinPに入って出るときのライフサイクルイベントは次のようになっていた。
        //
        //        :: PinPボタンタップ
        //        onPause
        //        onPictureInPictureModeChanged: pinp=true
        //        onEnterPinP
        //        onConfigurationChanged
        //
        //        :: 復帰ボタンタップ
        //        onPictureInPictureModeChanged: pinp=false
        //        onExitPinP
        //        onCreate$3.invokeSuspend: mode collection END	::このタイミングでlifecycleが死ぬ
        //        onConfigurationChanged
        //        onResume
        //
        // このイベントから、Activityは PinP に入るとき、Pause され、PinP から復帰するときに Resume されていることがわかる。
        // つまり、PinP中、Activity は Pauseされている、ということらしい。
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

        // Back Key のカスタマイズ
        compatBackKeyDispatcher.register(this) {
            onBackKeyDown()
        }
    }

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
        if (intent == null) return false

        // bootube:// スキーム (PairingQrDialog の QR からの起動)
//        if (intent.action == Intent.ACTION_VIEW) {
//            intent.data?.let { uri ->
//                val pairing = PairingUri.parse(uri)
//                if (pairing != null) {
//                    acceptPairing(pairing)
//                    return true
//                }
//            }
//        }

        if(intent.action == Intent.ACTION_SEND) {
            if(intent.type == "text/plain") {
                intent.getStringExtra(Intent.EXTRA_TEXT)?.let {
                    logger.debug(it)
                    if(isAcceptableUrl(it)) {
                        viewModel.registerYouTubeUrl(it)
                        return true
                    }
                }
            }
        }
        return false
    }

    /**
     * QR ペアリングで受け取った情報を確認ダイアログ経由でホストリストに追加する。
     * 同一 address のエントリがあれば差し替え (fingerprint 更新等の運用ケースを救う)。
     */
//    private fun acceptPairing(pairing: PairingUri.Pairing) {
//        UtImmortalTask.launchTask("acceptPairing") {
//            val fpShort = pairing.fingerprint?.take(23)?.let { "$it..." } ?: "(none)"
//            val msg = buildString {
//                appendLine("Add this BooTube server?")
//                appendLine()
//                appendLine("Name: ${pairing.name}")
//                appendLine("Address: ${pairing.host}:${pairing.port}")
//                appendLine("Scheme: ${if (pairing.httpsOnly) "HTTPS" else "HTTP"}")
//                append("Fingerprint: $fpShort")
//            }
//            if (showYesNoMessageBox(getString(R.string.app_name), msg)) {
//                addPairedHost(pairing)
//            }
//        }
//    }

//    private fun addPairedHost(pairing: PairingUri.Pairing) {
//        val entity = pairing.toEntity()
//        val cur = AppViewModel.instance.settings
//        val newList = cur.hostList.toMutableList()
//        val idx = newList.indexOfFirst { it.address == entity.address }
//        if (idx >= 0) newList[idx] = entity else newList.add(entity)
//        val activeIdx = newList.indexOfFirst { it.address == entity.address }
//        val newSettings = Settings(cur, hostList = newList, activeHostIndex = activeIdx)
//        newSettings.save(this)
//        // Settings.save 内部で AppViewModel.instance.settings = this の setter が走り、
//        // refreshCommand が走ってリスト再取得される。
//    }

    /**
     * 回転によるレイアウト変更を自力でやる。
     */
    override fun onConfigurationChanged(newConfig: Configuration) {
        logger.debug("$newConfig")
        super.onConfigurationChanged(newConfig)
        if(!isPinP) {
            newConfig.isLandscape.also { land ->
                if (land != landscape) {
                    landscape = land
                    val refuge  = UtDialogHelper.refugeAll(this)
                    initViews()
                    refuge?.restore(this)
                }
            }
        }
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

    override fun onStart() {
        super.onStart()
        logger.debug()
    }

    override fun onRestart() {
        super.onRestart()
        logger.debug()
    }


    override fun onStop() {
        super.onStop()
        logger.debug()
    }

//    private fun onPlayerTapped() {
//        when(controlPanelModel.windowMode.value) {
//            WindowMode.FULLSCREEN-> {
//                controlPanel.visibility = if(controlPanel.visibility == View.VISIBLE) View.GONE else View.VISIBLE
//            }
//            ControlPanelModel.WindowMode.NORMAL -> {
//                controlPanelModel.commandTogglePlay.invoke()
//            }
//            else -> {}
//        }
//    }

    private fun keepScreenOn(sw:Boolean) {
        if(sw) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private fun layoutForPinP() {
//        appViewModel.keepAlive(true)
        logger.debug()
        if (appViewModel.needAuth) return   // 認証ができないので PinPは禁止
        controlPanelModel.showControlPanel.value = false
        enterPinP()
   }

    private val exceptPlayerViews:Array<View> get() = arrayOf(controls.videoListPanel)

    /**
     * プレイヤー以外のビュー（リストパネル）の表示／非表示を切り替える。
     * Compose版では mainScreenHostState の更新だけで、controls には触らない（lateinit が未初期化のため）。
     */
    private fun setListPanelVisible(visible: Boolean) {
        mainScreenHostState.showListPanel = visible
        if (!mainScreenHostState.composeActive) {
            for(v in exceptPlayerViews) {
                v.visibility = if (visible) View.VISIBLE else View.GONE
            }
        }
    }

    private fun layoutForFullscreen() {
//        appViewModel.keepAlive(true)
        logger.debug()
        controlPanelModel.showControlPanel.value = false
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setListPanelVisible(false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.hide(
                WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars()
            )
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = (
                    View.SYSTEM_UI_FLAG_IMMERSIVE
                    // Set the content to appear under the system bars so that the
                    // content doesn't resize when the system bars hide and show.
                    or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    // Hide the nav bar and status bar
//                    or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
//                    or View.SYSTEM_UI_FLAG_FULLSCREEN
                    )
        }
    }

    private fun layoutForNormal() {
//        appViewModel.keepAlive(false)
        logger.debug()
        controlPanelModel.showControlPanel.value = true
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setListPanelVisible(true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.show(
                WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars()
            )
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility =
                (      View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN)
        }
    }


    override fun onDestroy() {
        logger.debug()
        if(isFinishing) {
            logger.debug("finishing")
//            val current = playerModel.currentSource.value
//            if (current != null) {
//                val pos = playerModel.playerSeekPosition.value
//                LastPlayInfo.set(BooApplication.instance.applicationContext, current.id, pos, true)
//            }
//            if(!updatingTheme) {
//                logger.debug("activity finishing")
//                stopPlayerService()
//            }
        }

        // ヘッドセットからのボタンイベント監視を終了
        mediaSession.isActive = false
        mediaSession.setCallback(null)

        super.onDestroy()
        binder.reset()
    }

    private fun queryToFinish() {
        UtImmortalTask.launchTask {
            if(showYesNoMessageBox("BooDroid", "Finish BooDroid")) {
                stopPlayerService()
                finishAndRemoveTask()
            }
        }
    }

    private fun onBackKeyDown():Boolean {
        when(controlPanelModel.windowMode.value) {
            WindowMode.NORMAL-> queryToFinish()
            WindowMode.FULLSCREEN->controlPanelModel.setWindowMode(WindowMode.NORMAL)
            else-> return false
        }
        return true
    }

//    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
//        if(keyCode==KeyEvent.KEYCODE_BACK && Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
//            return onBackKeyDown()
//        }
//        return super.onKeyDown(keyCode, event)
//    }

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
        enterPictureInPictureMode(param)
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
                    Action.NEXT.code -> (controlPanelModel.playerModel as PlaylistPlayerModel).commandNext.invoke()
                    else -> {}
                }
            }
        }
    }

//    private val headsetBroadcastReceiver: BroadcastReceiver = object : BroadcastReceiver() {
//        override fun onReceive(context: Context, intent: Intent) {
//            val action = intent.action
//            if (Intent.ACTION_MEDIA_BUTTON == action) {
//                val event = intent.compatGetParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)
//                if (event?.action == KeyEvent.ACTION_DOWN) {
//                    when (event.keyCode) {
//                        KeyEvent.KEYCODE_MEDIA_PLAY -> viewModel.controlPanelModel.commandPlay.invoke()
//                        KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_MEDIA_STOP -> viewModel.controlPanelModel.commandPause.invoke()
//                        KeyEvent.KEYCODE_MEDIA_NEXT -> viewModel.controlPanelModel.commandNext.invoke()
//                        KeyEvent.KEYCODE_MEDIA_PREVIOUS -> viewModel.controlPanelModel.commandPrev.invoke()
//                        // 他のキーコードに対する処理を追加
//                    }
//                }
//            }
//        }
//    }



    /**
     * PinP内のPlayボタン
     */
    private val playAction: RemoteAction by lazy {
        val context = this
        val icon = Icon.createWithResource(context, io.github.toyota32k.lib.player.R.drawable.ic_play)
        val title = context.getText(R.string.play)
        val pendingIntent = PendingIntent.getBroadcast(
            context, Action.PLAY.code,
            Intent(INTENT_NAME).setPackage(packageName).putExtra(ACTION_TYPE_KEY, Action.PLAY.code), PendingIntent.FLAG_IMMUTABLE)
        RemoteAction(icon, title, title, pendingIntent)
    }

    /**
     * PinP内のPauseボタン
     */
    private val pauseAction: RemoteAction by lazy {
        val context = this
        val icon = Icon.createWithResource(context, io.github.toyota32k.lib.player.R.drawable.ic_pause)
        val title = context.getText(R.string.pause)
        val pendingIntent = PendingIntent.getBroadcast(
            context, Action.PAUSE.code,
            Intent(INTENT_NAME).setPackage(packageName).putExtra(ACTION_TYPE_KEY, Action.PAUSE.code), PendingIntent.FLAG_IMMUTABLE)
        RemoteAction(icon, title, title, pendingIntent)
    }

    /**
     * 先頭へシーク
     */
    private val nextAction:RemoteAction by lazy {
        val context = this
        val icon = Icon.createWithResource(context, io.github.toyota32k.lib.player.R.drawable.ic_next)
        val title = context.getText(R.string.skipNext)
        val pendingIntent = PendingIntent.getBroadcast(
            context, Action.NEXT.code,
            Intent(INTENT_NAME).setPackage(packageName).putExtra(ACTION_TYPE_KEY, Action.NEXT.code),PendingIntent.FLAG_IMMUTABLE)
        RemoteAction(icon, title, title, pendingIntent)
    }

    private var pinpScope:CoroutineScope? = null
    /**
     * PinPモードが開始される
     */
    private fun onEnterPinP() {
        logger.debug()
        isPinP = true

        setListPanelVisible(false)

        pinpScope = CoroutineScope(lifecycleScope.coroutineContext)
        controlPanelModel.playerModel.isPlaying.onEach { playing->
            playAction.isEnabled = !playing
            pauseAction.isEnabled = playing
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                playAction.setShouldShowIcon(!playing)
                pauseAction.setShouldShowIcon(playing)
            }
        }.launchIn(pinpScope!!)

        compatRegisterReceiver(pinpBroadcastReceiver, IntentFilter(INTENT_NAME), exported = false)
    }

    /**
     * PinPモードが終了する
     */
    private fun onExitPinP() {
        logger.debug()
        isPinP = false
        landscape = null
        pinpScope?.cancel()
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
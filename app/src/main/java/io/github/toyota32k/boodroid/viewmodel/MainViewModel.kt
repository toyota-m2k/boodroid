package io.github.toyota32k.boodroid.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import io.github.toyota32k.binder.Binder
import io.github.toyota32k.binder.command.LiteUnitCommand
import io.github.toyota32k.binder.list.ObservableList
import io.github.toyota32k.boodroid.BooApplication
import io.github.toyota32k.boodroid.MainActivity
import io.github.toyota32k.boodroid.R
import io.github.toyota32k.boodroid.data.NetClient
import io.github.toyota32k.boodroid.data.ServerCapability
import io.github.toyota32k.boodroid.data.VideoItem
import io.github.toyota32k.boodroid.data.VideoListSource
import io.github.toyota32k.boodroid.data.WhatsNewModel
import io.github.toyota32k.boodroid.dialog.OfflineDialog
import io.github.toyota32k.boodroid.dialog.VideoSelectDialog
import io.github.toyota32k.boodroid.offline.OfflineManager
import io.github.toyota32k.dialog.task.UtImmortalTask
import io.github.toyota32k.dialog.task.showConfirmMessageBox
import io.github.toyota32k.lib.player.model.PlayerControllerModel
import io.github.toyota32k.logger.UtLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject

class MainViewModel : ViewModel() {
    companion object {
        fun instanceFor(owner: MainActivity): MainViewModel {
            return ViewModelProvider(owner, ViewModelProvider.NewInstanceFactory())[MainViewModel::class.java].prepare(owner)
        }
        val logger = UtLog("MVM", BooApplication.logger)
    }

    lateinit var controlPanelModel: PlayerControllerModel
    val playerModel get() = controlPanelModel.playerModel
    private val appViewModel: AppViewModel by lazy { AppViewModel.instance }

    val setupOfflineModeCommand = LiteUnitCommand()

    val selectOfflineVideoCommand = LiteUnitCommand()

//    val syncCommandAvailable = appViewModel.capability.map { it.hasView }       // ヘッドレスサーバーに対しては、このコマンドは無意味
    val offlineModeAvailable = appViewModel.capability.map { !it.needAuth }     // 認証を要求するサーバーではオフラインモードは使えない

    val privacyGuard = combine(appViewModel.authentication.authenticated, appViewModel.capability) { auth, cap->
        !auth && cap.needAuth
    }

    private var prepared = false
    private val disposer = Binder()

    private fun prepare(@Suppress("UNUSED_PARAMETER") owner:MainActivity):MainViewModel {
        if(!prepared) {
            prepared = true
            controlPanelModel = appViewModel.controlPanelModelSource.fetch()
            disposer.register(
                appViewModel.refreshCommand.bindForever { viewModelScope.launch { refreshVideoList(it)} },
                setupOfflineModeCommand.bindForever { setupOfflineMode() },
                selectOfflineVideoCommand.bindForever { setupOfflineFilter() }
            )
            viewModelScope.launch { refreshVideoList(false) }
        }
        return this
    }

    override fun onCleared() {
//        super.onCleared()
        if(prepared) {
            prepared = false
            disposer.reset()
            AppViewModel.instance.controlPanelModelSource.release(controlPanelModel)
        }
    }

    // 通信中フラグ
    private val loading = MutableStateFlow(false)
    private var lastUpdate : Long = 0L

    private data class PlayPositionInfo(val index:Int, val position:Long)

//    fun savePlayPositionInfo() {
//        val current = playerModel.currentSource.value
//        if (current != null) {
//            val pos = playerModel.playerSeekPosition.value
//            LastPlayInfo.set(BooApplication.instance.applicationContext, current.id, pos, true)
//            appViewModel.settings.hostAddress?.also { address ->
//                PlayInfoOnHost.set(address, current.id, pos)
//            }
//        }
//    }
//
//    private fun getPlayPositionInfo(list:List<IMediaSource>):PlayPositionInfo {
//        var index = -1
//        var position = 0L
//        // 再生中なら、同じ場所から再開
//        val current = playerModel.currentSource.value
//        if(current!=null) {
//            index = list.indexOfFirst { it.id == current.id }
//            position = playerModel.playerSeekPosition.value
//        }
//        // 再生中でなければ、前回の再生位置から復元
//        if(index<0) {
//            val lpi = LastPlayInfo.get(BooApplication.instance)
//            if (lpi != null) {
//                index = list.indexOfFirst { lpi.id == it.id }
//                position = if (index >= 0) lpi.position else 0L
//            }
//        }
//        return PlayPositionInfo(index, position)
//    }

    var serverAvailable: Boolean = false
        private set

    private suspend fun refreshVideoListFromServer() {
        AppViewModel.logger.debug()
        if (loading.value) {
            AppViewModel.logger.error("busy.")
            return
        }
        val src = try {
            loading.value = true
            withContext(Dispatchers.IO) {
                val cap = ServerCapability.get(
                    appViewModel.settings.hostAddress,
                    appViewModel.settings.activeHost?.isHttps == true,
                )
                serverAvailable = cap != null
                appViewModel.setCapability(cap ?: ServerCapability.empty)
                VideoListSource.retrieve()?.apply {
                    if (whatsNew.hasNewItems.value) {
                        for(v in whatsNew.whatsNewList.toList()) {
                            (list.firstOrNull { it.id == v.id } as? VideoItem)?.isNew = true
                        }
                    }
                }
            }
        } catch (e: Throwable) {
            AppViewModel.logger.stackTrace(e)
            null
        } finally {
            loading.value = false
        }
        if (src != null) {
            lastUpdate = src.modifiedDate

            AppViewModel.instance.restoreLastPlayingPosition(src)
//                AppViewModel.logger.debug("list.count=${src.list.size}")
//                val pos = getPlayPositionInfo(src.list)
//                src.setCurrentSource(pos.index, pos.position)
//                if(updateTimerTask==null) {
//                    updateTimerTask = Timer().run {
//                        schedule(60000,60000) {
//                            updateVideoList()
//                        }
//                    }
//                }
            AppViewModel.instance.videoListSource = src
            AppViewModel.instance.settings.hostAddress?.apply {
                whatsNew.kick(this, lastUpdate, ::onItemListChanged)
            }
        } else {
            AppViewModel.logger.debug("list empty")
            lastUpdate = 0L
            AppViewModel.instance.videoListSource = null
            whatsNew.cancel()
        }
    }

    private fun refreshVideoListFromLocal() {
        AppViewModel.logger.debug()
        val appViewModel = AppViewModel.instance
//        val listSource = appViewModel.videoListSource ?: return
        val om = OfflineManager.instance
        if (om.busy.flagged) return
        val list = om.getOfflineVideos().run {
            if(appViewModel.offlineFilter) {
                filter { it.filter>0 }
            } else this
        }
        if(list.isEmpty()) {
            UtImmortalTask.launchTask("emptyOfflineMode") {
                val context = BooApplication.instance
                showConfirmMessageBox(context.getString(R.string.offline_mode), context.getString(R.string.offline_empty_list))
            }
        }

        appViewModel.videoListSource = VideoListSource(list, lastUpdate).apply {
            AppViewModel.instance.restoreLastPlayingPosition(this)
//            setCurrentSource(pos.index, pos.position)
        }
    }

    private suspend fun onItemListChanged(name:String):Long? {
        if (name!= AppViewModel.instance.settings.activeHost?.address) return null
        refreshVideoList(false)
        return AppViewModel.instance.videoListSource?.modifiedDate
    }

    suspend fun refreshVideoList(manualRefresh:Boolean) {
        if (manualRefresh) {
            // 手動更新の場合は、再生位置を保存しておく
            appViewModel.storeCurrentPlayingInfo(false)
        }

        if(AppViewModel.instance.offlineMode) {
            refreshVideoListFromLocal()
        } else {
            if(!serverAvailable && manualRefresh) {
                AppViewModel.instance.hostSettingsCommand.invoke()
            } else {
                refreshVideoListFromServer()
            }
        }
    }

    // YouTube url をサーバーに登録
    fun registerYouTubeUrl(rawUrl:String) {
        val urlParam = rawUrl.split("\r", "\n", " ", "\t").firstOrNull { it.isNotBlank() } ?: return
        val url = AppViewModel.url.register(urlParam) ?: return
        CoroutineScope(Dispatchers.IO).launch {
            val req = Request.Builder()
                .url(url)
                .get()
                .build()
            try {
                NetClient.executeAsync(req)
            } catch (e:Throwable) {
                AppViewModel.logger.stackTrace(e)
            }
        }
    }

//    private fun showMenu() {
//        val list = OfflineManager.instance.database.dataTable().getAll()
//        if(list.isEmpty()) {
//            setupOfflineMode()
//            return
//        }
//
//        UtImmortalSimpleTask.run("OfflineMenu") {
//            val context = BooApplication.instance.applicationContext
//            fun s(@StringRes id:Int):String = context.getString(id)
//            val menuItems = arrayOf(
//                s(if(AppViewModel.instance.offlineMode) R.string.menu_item_exit_offline_mode else R.string.menu_item_enter_offline_mode),
//                s(R.string.menu_item_setup_offline_mode),
//                s(R.string.menu_item_select_offline_videos),
//            )
//            val dlg = showDialog(taskName) { UtSingleSelectionBox.create(s(R.string.app_name), menuItems) }
//            if(dlg.status.positive) {
//                when(dlg.selectedIndex) {
//                    0-> AppViewModel.instance.updateOfflineMode(!AppViewModel.instance.offlineMode, filter = AppViewModel.instance.offlineFilter, updateList = false)
//                    1-> setupOfflineMode()
//                    2-> setupOfflineFilter()
//                }
//            }
//            true
//        }
//    }

    /**
     * オフラインモードの設定
     */
    private fun setupOfflineMode() {
        playerModel.pause()
        val list:List<VideoItem>? =if(!AppViewModel.instance.offlineMode) {
            @Suppress("UNCHECKED_CAST")
            AppViewModel.instance.videoListSource?.list?.mapNotNull { it as? VideoItem }
        } else null
        OfflineDialog.setupOfflineMode(list)
    }

    /**
     *
     */
    private fun setupOfflineFilter() {
        playerModel.pause()
        VideoSelectDialog.setupOfflineVideoFilter()
    }

    // region What's new!
    val whatsNew = WhatsNewModel()

    // endregion

}
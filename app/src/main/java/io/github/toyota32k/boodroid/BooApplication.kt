package io.github.toyota32k.boodroid

import android.app.Application
import android.util.Log
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import io.github.toyota32k.boodroid.offline.OfflineManager
import io.github.toyota32k.boodroid.viewmodel.AppViewModel
import io.github.toyota32k.compose.dialog.UtComposeDialogConfig
import io.github.toyota32k.compose.dialog.UtComposeTaskManager
import io.github.toyota32k.logger.UtLog
import io.github.toyota32k.logger.UtLogConfig
import io.github.toyota32k.utils.UtLazyResetableValue
import io.github.toyota32k.utils.UtLib

class BooApplication : Application(), ViewModelStoreOwner {
    private val mViewModelStore = UtLazyResetableValue { ViewModelStore() }

    val offlineManager: OfflineManager by lazy { OfflineManager(this) }

    override val viewModelStore: ViewModelStore
        get() = mViewModelStore.value

    private fun releaseViewModelStore() {
        mViewModelStore.reset { it.clear() }
    }

    init {
        instance_ = this
    }

    override fun onCreate() {
        super.onCreate()
        UtLib.initialize(applicationContext)
        UtComposeTaskManager.application = this
        UtComposeDialogConfig.draggable = true
        UtLogConfig.logLevel =
            if (BuildConfig.DEBUG) {
                Log.DEBUG
            } else {
                Log.INFO
            }

        val appViewModel = AppViewModel.instance
        if (!AppViewModel.instance.settings.isValid) {
            appViewModel.openHostSettings()
        }
    }

    override fun onTerminate() {
        logger.debug()
        releaseViewModelStore()
        super.onTerminate()
    }

    companion object {
        private lateinit var instance_:BooApplication
        val instance get() = instance_
        val logger = UtLog("Boo.", namespace = "io.github.toyota32k.")
    }
}

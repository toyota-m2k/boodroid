package io.github.toyota32k.boodroid.viewmodel

import android.content.Context
import androidx.annotation.StringRes
import androidx.lifecycle.viewModelScope
import io.github.toyota32k.boodroid.BooApplication
import io.github.toyota32k.boodroid.R
import io.github.toyota32k.boodroid.common.PackageUtil
import io.github.toyota32k.boodroid.data.BooTubeDiscovery
import io.github.toyota32k.boodroid.data.FingerprintSourceImpl
import io.github.toyota32k.boodroid.data.HostAddressEntity
import io.github.toyota32k.boodroid.data.PlayInfoOnHost
import io.github.toyota32k.boodroid.data.ServerCapability
import io.github.toyota32k.boodroid.data.Settings
import io.github.toyota32k.boodroid.data.SettingsOnServer
import io.github.toyota32k.boodroid.data.SourceType
import io.github.toyota32k.boodroid.dialog.HostAddressDialog
import io.github.toyota32k.compose.dialog.UtComposeTask
import io.github.toyota32k.compose.dialog.UtComposeTaskViewModel
import io.github.toyota32k.compose.dialog.showOkCancelMessageBox
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class HostSettingsViewModel : UtComposeTaskViewModel() {
    val activeHost = MutableStateFlow<HostAddressEntity?>(null)
    val hostList = MutableStateFlow<List<HostAddressEntity>>(emptyList())

    val sourceType = MutableStateFlow(SourceType.DB)

    val rating = MutableStateFlow(0)
    val marks = MutableStateFlow<List<Int>>(emptyList())
    val category = MutableStateFlow("All")
    lateinit var settingsOnServer: MutableMap<String,SettingsOnServer>
    val capability = MutableStateFlow<ServerCapability?>(null)

    val context:Context get() = BooApplication.instance.applicationContext
    lateinit var originalSettings: Settings

    private var prepared: Boolean = false
    fun prepare(): HostSettingsViewModel {
        if (!prepared) {
            prepared = true
            load()
        }
        return this
    }

    private val fingerprintSource = FingerprintSourceImpl { hostList.value }

    /** ダイアログからさらにダイアログを開く処理。ボタンの連打で重ならないように、1 つずつ動かす。 */
    private var subTask: Job? = null
    fun launchExclusive(block: suspend UtComposeTask.() -> Unit) {
        if (subTask?.isActive == true) return
        subTask = launchSubTask(block)
    }

    private fun isSameHost(e1: HostAddressEntity, e2: HostAddressEntity):Boolean {
        return e1.address == e2.address && e1.serviceName == e2.serviceName
    }

    fun checkAndAddHost(entity: HostAddressEntity) {
        if(entity.address.isBlank()) return
        var new = entity
        val org = hostList.value.find { isSameHost(it, entity) }
        if (org != entity) {
            if(org!=null) {
                // 既存エントリーの更新
                if (entity.name.isBlank() && org.name.isNotBlank()) {
                    new = HostAddressEntity(entity, name = org.name)
                }
                hostList.update { list -> list.map { if (it == org) new else it } }
            } else {
                // 新規エントリー
                hostList.update { it + new }
            }
        }
        activeHost.value = new
    }

    fun addHost() = launchExclusive {
        val v = HostAddressDialog.getHostAddress(this, activeHost.value)
        if(v!=null && v.address.isNotBlank()) {
            checkAndAddHost(v)
        }
    }

    fun removeHost(entity: HostAddressEntity) = launchExclusive {
        if(confirm(R.string.confirm_remove_host)) {
            val target = hostList.value.find { isSameHost(it, entity) } ?: return@launchExclusive
            hostList.update { it - target }
            if(target == activeHost.value) {
                activeHost.value = hostList.value.firstOrNull()
            }
            PlayInfoOnHost.remove(entity.address)
        }
    }

    fun editHost(entity: HostAddressEntity) = launchExclusive {
        val v = HostAddressDialog.getHostAddress(this, entity)
        if(v!=null && entity!=v && v.address.isNotBlank()) {
            hostList.update { it - entity + v }
            if(activeHost.value == null || activeHost.value==entity) {
                activeHost.value = v
            }
        }
    }

    /**
     * Done ボタンが押されたとき：設定を保存する。
     * @return ダイアログを閉じてよければ true
     */
    suspend fun complete():Boolean {
        if (hostList.value.isEmpty() && !task.awaitSubTask { confirm(R.string.confirm_close_with_no_host) }) {
            return false
        }
        settings.save(context, needRefresh = true)  // save の中で AppViewModelに設定される
        return true
    }

    val settings: Settings
        get() = Settings(originalSettings,
            activeHostIndex = hostList.value.indexOfFirst { it.address == activeHost.value?.address },
            hostList = hostList.value,
            sourceType = sourceType.value,
            settingsOnServer = settingsOnServer.toMap()
        )

    fun load() {
        originalSettings = Settings.load(context)
        val s = originalSettings
        activeHost.value = if(0<=s.activeHostIndex && s.activeHostIndex<s.hostList.size) s.hostList[s.activeHostIndex] else null
        hostList.value = s.hostList
        sourceType.value = s.sourceType

        settingsOnServer = s.settingsOnServer.toMutableMap()

        combine(activeHost,capability, rating,marks,category) {h,a,r,m,c->
            if(h!=null&&a!=null) {
                Pair(h, SettingsOnServer(r,m,c))
            } else null
        }.onEach {
            if (it!=null) {
                settingsOnServer[it.first.address] = it.second
            }
        }.launchIn(viewModelScope)

        activeHost.onEach {
            updateOnHostSelection(it)
        }.launchIn(viewModelScope)

        updateOnHostSelection(activeHost.value)
        AppViewModel.instance.setTempFingerprintSource(fingerprintSource)
    }

    private fun updateOnHostSelection(host: HostAddressEntity?) {
        rating.value = 0
        marks.value = emptyList()
        category.value = "All"
        capability.value = null
        if (host == null) return
        loadServerCapability(host)
    }
    private fun loadServerCapability(host: HostAddressEntity) {
        viewModelScope.launch {
            val cap = ServerCapability.get(host.address, host.isHttps) ?: return@launch
            val sos = settingsOnServer[host.address] ?: SettingsOnServer.clean
            if (host.address != activeHost.value?.address) return@launch

            if (cap.ratingList.isValidRating(sos.minRating)) {
                rating.value = sos.minRating
            }
            if (cap.markList.isValidMarks(sos.marks)) {
                marks.value = sos.marks
            }
            if (cap.categoryList.isValidCategory(sos.category)) {
                category.value = sos.category
            }
            capability.value = cap
        }
    }
    fun onActiveHostSelected(host:HostAddressEntity) {
        if(activeHost.value != host) {
            // host changed
            activeHost.value = host
            // mDNS-SD で発見済みのエントリは、現在の IP/port を再解決して保存値を更新する。
            // PC が DHCP リース更新等で IP を変えた場合に追従する。
            if (!host.serviceName.isNullOrEmpty()) {
                viewModelScope.launch { refreshHostAddress(host) }
            }
        } else if(capability.value == null) {
            // capability not loaded
            loadServerCapability(host)
        }
    }

    private suspend fun refreshHostAddress(host: HostAddressEntity) {
        val svc = host.serviceName ?: return
        val resolved = BooTubeDiscovery.resolveOnce(context, svc) ?: return
        val newAddr = "${resolved.host}:${resolved.port}"
        if (newAddr == host.address) return
        if (host !in hostList.value) return
        val updated = host.copy(
            address = newAddr,
            fingerprint = resolved.fingerprint ?: host.fingerprint,
            isHttps = resolved.isHttps || host.isHttps,
            hostname = resolved.hostname ?: host.hostname,
        )
        hostList.update { list -> list.map { if (it == host) updated else it } }
        if (activeHost.value == host) activeHost.value = updated
    }

    override fun onCleared() {
        AppViewModel.instance.resetTempFingerprintSource()
        super.onCleared()
    }

    companion object {
        private suspend fun UtComposeTask.confirm(@StringRes id:Int):Boolean =
            showOkCancelMessageBox(R.string.app_name, id)
    }
}

package io.github.toyota32k.boodroid.dialog

import android.Manifest
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.toyota32k.boodroid.BooApplication
import io.github.toyota32k.boodroid.R
import io.github.toyota32k.boodroid.compose.LabeledCheckbox
import io.github.toyota32k.boodroid.data.BooTubeDiscovery
import io.github.toyota32k.boodroid.data.HostAddressEntity
import io.github.toyota32k.compose.dialog.UtComposeDialog
import io.github.toyota32k.compose.dialog.UtComposeTask
import io.github.toyota32k.compose.dialog.UtComposeTaskViewModel
import io.github.toyota32k.compose.dialog.UtGuardColor
import io.github.toyota32k.compose.dialog.requestPermission
import io.github.toyota32k.compose.dialog.showConfirmMessageBox
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * ホスト（BooTube サーバー）のアドレスを入力するダイアログ（Compose 版）。
 * mDNS で見つけたサーバーから選ぶこともできる。
 */
class HostAddressDialog : UtComposeDialog() {
    class HostAddressDialogViewModel : UtComposeTaskViewModel() {
        val name = MutableStateFlow("")
        val address = MutableStateFlow("")
        val isHttps = MutableStateFlow(false)

        /** mDNS で発見したサーバー由来のメタ情報 */
        data class DiscoveredHostInfo(
            val serviceName: String,
            val fingerprint: String? = null,
            val isHttps: Boolean = false,
            val hostname: String? = null,
        ) {
            companion object {
                fun fromHostAddressEntity(src:HostAddressEntity): DiscoveredHostInfo? {
                    val serviceName = src.serviceName ?: return null
                    return DiscoveredHostInfo(serviceName,src.fingerprint,src.isHttps,src.hostname)
                }
            }
        }

        private var selectedHost: DiscoveredHostInfo? = null

        private val discovery = BooTubeDiscovery(BooApplication.instance.applicationContext)
        val discoveredServers: StateFlow<List<BooTubeDiscovery.DiscoveredServer>> get() = discovery.services
        val discovering = MutableStateFlow(false)

        fun toHostAddressEntity(): HostAddressEntity {
            return HostAddressEntity(
                name = name.value,
                address = address.value,
                serviceName = selectedHost?.serviceName,
                fingerprint = selectedHost?.fingerprint,
                isHttps = selectedHost?.isHttps ?: isHttps.value,
                hostname = selectedHost?.hostname,
            )
        }

        fun applyHostAddressEntity(src: HostAddressEntity?) {
            if (src==null) return
            name.value = src.name
            address.value = src.address
            isHttps.value = src.isHttps
            selectedHost = DiscoveredHostInfo.fromHostAddressEntity(src)
        }

        /** 発見リスト中の 1 件をユーザが選択したとき呼ばれる。UI 入力にも反映する。 */
        fun selectDiscovered(server: BooTubeDiscovery.DiscoveredServer) {
            name.value = server.serviceName
            address.value = "${server.host}:${server.port}"
            isHttps.value = server.isHttps
            selectedHost = DiscoveredHostInfo(server.serviceName, server.fingerprint, server.isHttps, server.hostname)
        }

        /**
         * address が手で書き換えられた。
         * mDNS の検索中なら、発見元の serviceName と無関係な host を指定された可能性があるので、
         * 発見済みのサーバーと一致しなければメタ情報を捨てる。
         */
        fun editAddress(newAddress: String) {
            if (newAddress == address.value) return
            address.value = newAddress
            if (discovering.value && discoveredServers.value.none { "${it.host}:${it.port}" == newAddress }) {
                selectedHost = null
            }
        }

        /** HTTPS を使うかどうかが手で切り替えられた。発見時の情報より、ユーザーの指定を優先する。 */
        fun editHttps(value: Boolean) {
            isHttps.value = value
            selectedHost = selectedHost?.copy(isHttps = value)
        }

        /** （開始されていなければ）mDNS の検索を始める */
        fun discover() {
            launchSubTask {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN && !requestPermission(Manifest.permission.ACCESS_LOCAL_NETWORK)) {
                    BooApplication.logger.warn(PERMISSION_DENIED)
                    showConfirmMessageBox("mDNS", PERMISSION_DENIED)
                    return@launchSubTask
                }
                if (!discovering.value) {
                    discovering.value = true
                    discovery.start()
                }
            }
        }

        override fun onCleared() {
            discovery.stop()
            super.onCleared()
        }
    }

    companion object {
        private const val PERMISSION_DENIED = "ACCESS_LOCAL_NETWORK permission denied. mDNS discovery cannot be performed."

        /**
         * ダイアログを開いて、入力されたホストを返す。キャンセルされたら null。
         * @param task 呼び出し元のダイアログのタスク（このサブタスクとして開く）
         */
        suspend fun getHostAddress(task: UtComposeTask, initialHost: HostAddressEntity?): HostAddressEntity? {
            return task.awaitSubTask {
                val vm = createViewModel<HostAddressDialogViewModel>().apply { applyHostAddressEntity(initialHost) }
                if (showDialog(HostAddressDialog()).status.ok) vm.toHostAddressEntity() else null
            }
        }
    }

    init {
        draggable = true
        guardColor = UtGuardColor.DIM
        widthOption = WidthOption.LIMIT(400)
        heightOption = HeightOption.AUTO_SCROLL
        gravityOption = GravityOption.CENTER
        leftButtonType = ButtonType.CANCEL
        rightButtonType = ButtonType.OK
        title = BooApplication.instance.getString(R.string.host_addr_label)
    }

    @Composable
    override fun Content() {
        val vm = viewModel<HostAddressDialogViewModel>()
        val name by vm.name.collectAsState()
        val address = vm.address.collectAsState().value
        val isHttps by vm.isHttps.collectAsState()
        val discovering by vm.discovering.collectAsState()
        SideEffect { rightButtonEnabled = address.isNotBlank() }

        Column(Modifier.fillMaxWidth()) {
            if (discovering) {
                DiscoveredServers(vm)
            } else {
                Button(onClick = vm::discover) { Text(stringResource(R.string.discover_servers)) }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            OutlinedTextField(
                value = address,
                onValueChange = vm::editAddress,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(stringResource(R.string.host_address_label)) },
                placeholder = { Text(stringResource(R.string.host_hint)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
            )
            OutlinedTextField(
                value = name,
                onValueChange = { vm.name.value = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text(stringResource(R.string.host_name_label)) },
                placeholder = { Text(stringResource(R.string.name_hint)) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            )
            LabeledCheckbox(stringResource(R.string.use_https), isHttps, vm::editHttps, Modifier.fillMaxWidth())
        }
    }

    @Composable
    private fun DiscoveredServers(vm: HostAddressDialogViewModel) {
        val servers by vm.discoveredServers.collectAsState()
        Text(stringResource(R.string.discovered_servers_label), fontWeight = FontWeight.Bold)
        Column(
            Modifier.fillMaxWidth().heightIn(min = 60.dp, max = 160.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (servers.isEmpty()) {
                Text(stringResource(R.string.no_servers_discovered), Modifier.padding(20.dp))
            }
            servers.forEach { server ->
                Row(
                    Modifier.fillMaxWidth().clickable { vm.selectDiscovered(server) }.padding(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(server.serviceName, fontWeight = FontWeight.Bold)
                        val endpoint = "${server.host}:${server.port}"
                        // hostname があれば「TOYOTA-PC.local (192.168.0.153:3501)」形式
                        Text(
                            if (server.hostname.isNullOrEmpty()) endpoint else "${server.hostname} ($endpoint)",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Text(if (server.isHttps) "HTTPS" else "HTTP", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

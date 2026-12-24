package io.github.toyota32k.boodroid.dialog

import android.Manifest
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.toyota32k.boodroid.BooApplication
import io.github.toyota32k.boodroid.R
import io.github.toyota32k.boodroid.common.PackageUtil
import io.github.toyota32k.boodroid.compose.DropdownSelector
import io.github.toyota32k.boodroid.compose.LabeledRadioButton
import io.github.toyota32k.boodroid.compose.MarkSelector
import io.github.toyota32k.boodroid.compose.RatingSelector
import io.github.toyota32k.boodroid.compose.Section
import io.github.toyota32k.boodroid.data.HostAddressEntity
import io.github.toyota32k.boodroid.data.PairingUri
import io.github.toyota32k.boodroid.data.ServerCapability
import io.github.toyota32k.boodroid.data.SourceType
import io.github.toyota32k.boodroid.viewmodel.HostSettingsViewModel
import io.github.toyota32k.compose.dialog.UtComposeDialog
import io.github.toyota32k.compose.dialog.UtGuardColor
import io.github.toyota32k.compose.dialog.requestPermission

/**
 * 接続先のホストと、動画リストの絞り込みを設定するダイアログ（Compose 版）
 */
class HostSettingsDialog : UtComposeDialog() {
    init {
        val context = BooApplication.instance
        title = "${PackageUtil.appName(context)} v${PackageUtil.getVersion(context)}"
        cancellable = false
        draggable = true
        guardColor = UtGuardColor.THEME_SEE_THROUGH
        val isPhone = context.resources.configuration.smallestScreenWidthDp < 600
        if (isPhone) {
            widthOption = WidthOption.FULL
            heightOption = HeightOption.FULL
            scrollable = true
        } else {
            widthOption = WidthOption.LIMIT(500)
            heightOption = HeightOption.AUTO_SCROLL
        }
        gravityOption = GravityOption.CENTER
        leftButtonType = ButtonType.CANCEL
        rightButtonType = ButtonType.DONE
    }

    override suspend fun confirmToCompletePositive(): Boolean {
        return owner.createViewModel<HostSettingsViewModel>().complete()
    }

    @Composable
    override fun Content() {
        val vm = viewModel<HostSettingsViewModel>()
        val capability = vm.capability.collectAsState().value
        SideEffect { rightButtonEnabled = capability != null }

        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            HostList(vm)
            val sourceType by vm.sourceType.collectAsState()
            Section(stringResource(R.string.src_type_label)) {
                Row(Modifier.selectableGroup()) {
                    SourceType.entries.forEach { type ->
                        LabeledRadioButton(stringResource(type.labelId), type == sourceType) { vm.sourceType.value = type }
                    }
                }
            }
            if (sourceType == SourceType.DB && capability != null) {
                Filters(vm, capability)
            }
        }
    }

    @Composable
    private fun HostList(vm: HostSettingsViewModel) {
        val context = LocalContext.current
        val hosts by vm.hostList.collectAsState()
        val activeHost by vm.activeHost.collectAsState()
        val hasCamera = remember { QRCodeDialog.hasCamera(context) }
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.host_addr_label), fontWeight = FontWeight.Bold)
                IconButton(onClick = vm::addHost) {
                    Icon(painterResource(R.drawable.ic_plus), stringResource(R.string.add_button), tint = MaterialTheme.colorScheme.primary)
                }
                if (hasCamera) {
                    IconButton(onClick = { pairingWithQRCode(vm) }) {
                        Icon(painterResource(R.drawable.ic_qr_code), stringResource(R.string.scan_qr_code), tint = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 150.dp)
                    .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.extraSmall)
                    .padding(horizontal = 5.dp),
            ) {
                if (hosts.isEmpty()) {
                    Text(stringResource(R.string.no_host), Modifier.align(Alignment.Center))
                }
                Column {
                    hosts.forEach { HostItem(vm, it, it == activeHost) }
                }
            }
        }
    }

    @Composable
    private fun HostItem(vm: HostSettingsViewModel, host: HostAddressEntity, active: Boolean) {
        Row(
            Modifier.fillMaxWidth().clickable { vm.onActiveHostSelected(host) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painterResource(R.drawable.ic_check),
                contentDescription = null,
                modifier = Modifier.size(24.dp).alpha(if (active) 1f else 0f),
                tint = MaterialTheme.colorScheme.primary,
            )
            Column(Modifier.weight(1f).padding(horizontal = 5.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(host.name.ifBlank { "no name" }, fontWeight = FontWeight.Bold)
                    if (host.isHttps) {
                        Icon(painterResource(R.drawable.ic_lock), contentDescription = "HTTPS", modifier = Modifier.padding(start = 4.dp).size(16.dp))
                    }
                }
                Text(
                    if (host.hostname.isNullOrEmpty()) host.address else "${host.hostname} (${host.address})",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            IconButton(onClick = { vm.editHost(host) }) {
                Icon(painterResource(R.drawable.ic_edit), stringResource(R.string.edit_host))
            }
            IconButton(onClick = { vm.removeHost(host) }) {
                Icon(painterResource(R.drawable.ic_close), stringResource(R.string.remove_host))
            }
        }
    }

    /** 動画リストの絞り込み（サーバーが対応しているものだけ） */
    @Composable
    private fun Filters(vm: HostSettingsViewModel, capability: ServerCapability) {
        if (capability.supportRating.readable) {
            val rating by vm.rating.collectAsState()
            Section(stringResource(R.string.rating_label)) {
                RatingSelector(capability.ratingList, rating) { vm.rating.value = it }
            }
        }
        if (capability.supportMark.readable) {
            val marks by vm.marks.collectAsState()
            Section(stringResource(R.string.mark_label)) {
                MarkSelector(capability.markList, isSelected = { it in marks }) { mark, checked ->
                    vm.marks.value = if (checked) marks + mark else marks - mark
                }
            }
        }
        if (capability.supportCategory.readable) {
            val category by vm.category.collectAsState()
            val labels = capability.categoryList.map { it.label }
            Section(stringResource(R.string.category_label)) {
                DropdownSelector(labels, category, { vm.category.value = it }, enabled = labels.size > 1) { it }
            }
        }
    }

    private fun pairingWithQRCode(vm: HostSettingsViewModel) = vm.launchExclusive {
        if (!requestPermission(Manifest.permission.CAMERA)) return@launchExclusive
        val text = QRCodeDialog.show("Pairing", "Scan QR Code on your Boo App") { it.startsWith("bootube:") } ?: return@launchExclusive
        val pairing = PairingUri.parse(text.toUri()) ?: return@launchExclusive
        vm.checkAndAddHost(pairing.toEntity())
    }
}

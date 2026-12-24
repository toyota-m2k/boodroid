package io.github.toyota32k.boodroid.dialog

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.toyota32k.boodroid.data.WhatsNewModel
import io.github.toyota32k.boodroid.viewmodel.AppViewModel
import io.github.toyota32k.compose.dialog.UtComposeDialog
import io.github.toyota32k.compose.dialog.UtComposeTask
import io.github.toyota32k.compose.dialog.UtComposeTaskViewModel

/**
 * 新着の動画を知らせるダイアログ（Compose 版）。タップすると、その動画を再生する。
 * 表示中に新着が増えれば一覧に加わり、すべて再生されて新着がなくなれば閉じる。
 */
class WhatsNewDialog : UtComposeDialog() {
    class WhatsNewViewModel : UtComposeTaskViewModel() {
        lateinit var whatsNewModel: WhatsNewModel
    }

    init {
        title = "What's New"
        draggable = true
        widthOption = WidthOption.LIMIT(350)
        heightOption = HeightOption.COMPACT
        gravityOption = GravityOption.CENTER
        noFooter = true
        useCompactCloseButton = true
    }

    @Composable
    override fun Content() {
        val items by viewModel<WhatsNewViewModel>().whatsNewModel.whatsNewList.collectAsState()
        var selectedId by remember { mutableStateOf<String?>(null) }

        LaunchedEffect(items.isEmpty()) {
            if (items.isEmpty()) onPositive()
        }

        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 300.dp)) {
            items(items) { item ->
                val selected = item.id == selectedId
                Text(
                    item.name,
                    color = if (selected) MaterialTheme.colorScheme.onSecondary else Color.Unspecified,
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(if (selected) MaterialTheme.colorScheme.secondary else Color.Transparent)
                        .clickable {
                            selectedId = item.id
                            AppViewModel.instance.videoListSource?.goto(item.id)
                        }
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                )
            }
        }
    }

    companion object {
        /** 新着を表示する。すでに表示中なら何もしない（表示中の一覧に加わる）。 */
        fun show(model: WhatsNewModel) {
            UtComposeTask.launch(WhatsNewDialog::class.java.name) {
                createViewModel<WhatsNewViewModel>().whatsNewModel = model
                showDialog(WhatsNewDialog())
            }
        }
    }
}

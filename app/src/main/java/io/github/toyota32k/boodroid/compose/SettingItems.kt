package io.github.toyota32k.boodroid.compose

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MultiChoiceSegmentedButtonRow
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import io.github.toyota32k.boodroid.BooApplication
import io.github.toyota32k.boodroid.data.MarkList
import io.github.toyota32k.boodroid.data.RatingList

/*
 * 設定系のダイアログ（HostSettings / HostAddress / Preferences / Rating / Wallpaper）で共用する部品
 */

/** 見出しつきの項目 */
@Composable
fun Section(label: String, modifier: Modifier = Modifier, labelSize: TextUnit = TextUnit.Unspecified, content: @Composable () -> Unit) {
    Column(modifier) {
        Text(label, fontSize = labelSize, fontWeight = FontWeight.Bold)
        content()
    }
}

/** ラベルつきチェックボックス（ラベルをタップしても切り替わる） */
@Composable
fun LabeledCheckbox(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Row(
        modifier.toggleable(checked, enabled = enabled, role = Role.Checkbox, onValueChange = onCheckedChange).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled, modifier = Modifier.padding(horizontal = 8.dp))
        Text(label)
    }
}

/** ラベルつきラジオボタン */
@Composable
fun RowScope.LabeledRadioButton(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier.selectable(selected, role = Role.RadioButton, onClick = onSelect).heightIn(min = 48.dp).padding(end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, modifier = Modifier.padding(horizontal = 8.dp))
        Text(label)
    }
}

/**
 * タップすると一覧が開き、1 つ選ぶボタン
 */
@Composable
fun <T> DropdownSelector(items: List<T>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, label: (T) -> String) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { expanded = true }, enabled = enabled, modifier = Modifier.widthIn(min = 160.dp)) {
            Text(label(selected), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            items.forEach { item ->
                DropdownMenuItem(
                    text = { Text(label(item), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    onClick = {
                        onSelect(item)
                        expanded = false
                    },
                )
            }
        }
    }
}

/**
 * アイコンだけのトグルボタンの列
 */
@Composable
private fun IconToggleRow(icons: List<Pair<Painter, String>>, isSelected: (Int) -> Boolean, onCheckedChange: (Int, Boolean) -> Unit) {
    MultiChoiceSegmentedButtonRow {
        icons.forEachIndexed { index, (icon, description) ->
            SegmentedButton(
                checked = isSelected(index),
                onCheckedChange = { onCheckedChange(index, it) },
                shape = SegmentedButtonDefaults.itemShape(index, icons.size),
                icon = {},
            ) {
                Icon(icon, contentDescription = description)
            }
        }
    }
}

/**
 * Rating を 1 つ選ぶ。選ばれているボタンをもう一度押すと、サーバーの既定値（ratingList.default）に戻す。
 */
@Composable
fun RatingSelector(ratingList: RatingList, rating: Int, onChange: (Int) -> Unit) {
    val items = ratingList.take(RatingList.defaultIcons.size)
    val icons = items.mapIndexed { index, info ->
        val vector = remember(info.svgPath) { imageVectorFromSvgPath(info.svgPath) }
        val painter = if (vector != null) rememberVectorPainter(vector) else painterResource(RatingList.defaultIcons[index])
        painter to info.label
    }
    IconToggleRow(
        icons = icons,
        isSelected = { items[it].rating == rating },
        onCheckedChange = { index, checked -> onChange(if (checked) items[index].rating else ratingList.default) },
    )
}

/**
 * Mark を選ぶ。1 つだけ選ばせるか、いくつでも選ばせるかは、[onToggle] の側で決める。
 */
@Composable
fun MarkSelector(markList: MarkList, isSelected: (Int) -> Boolean, onToggle: (mark: Int, checked: Boolean) -> Unit) {
    val items = markList.take(MarkList.defaultIcons.size)
    IconToggleRow(
        icons = items.mapIndexed { index, info -> painterResource(MarkList.defaultIcons[index]) to info.label },
        isSelected = { isSelected(items[it].mark) },
        onCheckedChange = { index, checked -> onToggle(items[index].mark, checked) },
    )
}

/** SVG の path 文字列から ImageVector を作る（24×24）。作れなければ null */
private fun imageVectorFromSvgPath(path: String): ImageVector? {
    if (path.isBlank()) return null
    return try {
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(PathParser().parsePathString(path).toNodes(), pathFillType = PathFillType.EvenOdd, fill = SolidColor(Color.Black))
            .build()
    } catch (e: Throwable) {
        BooApplication.logger.error(e)
        null
    }
}

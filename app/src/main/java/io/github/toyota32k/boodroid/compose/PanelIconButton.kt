package io.github.toyota32k.boodroid.compose

import androidx.annotation.DrawableRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/** ツールバー用のアイコンボタン（40dp。IconButton より詰めて並べられる） */
@Composable
fun PanelIconButton(@DrawableRes icon: Int, description: String?, onClick: () -> Unit, tint: Color, modifier: Modifier = Modifier) {
    Box(
        modifier.size(40.dp).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), contentDescription = description, tint = tint)
    }
}

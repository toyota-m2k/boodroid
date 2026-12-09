package io.github.toyota32k.boodroid.compose.theme

import android.content.Context
import android.util.TypedValue
import androidx.annotation.AttrRes
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.appcompat.R as AppCompatR
import com.google.android.material.R as MaterialR

/**
 * Compose Material 3 theme of BooDroid.
 *
 * The XML theme of an Activity is selected at runtime (Settings.applyTheme: BaseTheme, DynamicTheme, theme overlays
 * of the themes library, day/night), so the color scheme is not a fixed palette: the slots used by the migrated
 * screens are read from the theme of the current context. Slots that are not bridged, and attributes the theme
 * does not define, keep the Material 3 defaults. Typography and shapes are the Compose defaults (the XML themes
 * do not override them).
 */
@Composable
fun BooTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val dark = isSystemInDarkTheme()
    val colorScheme = remember(context, configuration, dark) {
        context.colorSchemeFromTheme(if (dark) darkColorScheme() else lightColorScheme())
    }
    MaterialTheme(colorScheme = colorScheme, content = content)
}

private fun Context.colorSchemeFromTheme(base: ColorScheme): ColorScheme = base.copy(
    primary = themeColor(AppCompatR.attr.colorPrimary) ?: base.primary,
    onPrimary = themeColor(MaterialR.attr.colorOnPrimary) ?: base.onPrimary,
    secondary = themeColor(MaterialR.attr.colorSecondary) ?: base.secondary,
    onSecondary = themeColor(MaterialR.attr.colorOnSecondary) ?: base.onSecondary,
    surface = themeColor(MaterialR.attr.colorSurface) ?: base.surface,
    onSurface = themeColor(MaterialR.attr.colorOnSurface) ?: base.onSurface,
)

/** Color of a theme attribute, or null when the theme does not define it. */
private fun Context.themeColor(@AttrRes attr: Int): Color? {
    val value = TypedValue()
    if (!theme.resolveAttribute(attr, value, true)) return null
    return when {
        value.type in TypedValue.TYPE_FIRST_COLOR_INT..TypedValue.TYPE_LAST_COLOR_INT -> Color(value.data)
        value.resourceId != 0 -> Color(ContextCompat.getColor(this, value.resourceId))
        else -> null
    }
}

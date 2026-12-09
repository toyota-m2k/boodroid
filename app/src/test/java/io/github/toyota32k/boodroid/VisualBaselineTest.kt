package io.github.toyota32k.boodroid

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.ColorInt
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.recyclerview.widget.RecyclerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.material.color.MaterialColors
import io.github.toyota32k.boodroid.compose.main.MainActions
import io.github.toyota32k.boodroid.compose.main.MainScreen
import io.github.toyota32k.boodroid.compose.main.MainScreenTestTags
import io.github.toyota32k.boodroid.compose.main.MainUiState
import io.github.toyota32k.boodroid.compose.main.VideoRowUiState
import io.github.toyota32k.boodroid.compose.theme.BooTheme
import io.github.toyota32k.boodroid.databinding.ActivityMainBinding
import io.github.toyota32k.boodroid.databinding.ListItemVideoBinding
import io.github.toyota32k.boodroid.databinding.PanelVideoListBinding
import io.github.toyota32k.boodroid.databinding.ViewMainPlayerBinding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import io.github.toyota32k.utils.UtLib
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLog
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.math.roundToInt

/**
 * Baseline ("before") screenshots of the legacy XML UI of MainActivity:
 * activity_main.xml (layout/ = landscape, layout-port/ = portrait), panel_video_list.xml and list_item_video.xml.
 *
 * MainActivity itself is not launched (AppViewModel singleton, foreground service, media player).
 * The real layout files are inflated into a plain AppCompatActivity with BaseTheme pinned, and the view states
 * that MainActivity / VideoListView normally drive through bindings are applied from fixed data.
 *
 * Every method has a 1:1 Compose counterpart later (`<method>_compose`).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = Application::class, qualifiers = VisualBaselineTest.PORTRAIT)
class VisualBaselineTest {

    /** Used by the `_compose` methods only: settles recompositions and gives access to the semantics tree. */
    @get:Rule
    val composeRule = createEmptyComposeRule()

    /** Host for the inflated layout. BaseTheme is pinned so the output does not depend on dynamic colors. */
    class HostActivity : AppCompatActivity() {
        override fun onCreate(savedInstanceState: Bundle?) {
            setTheme(R.style.BaseTheme)
            super.onCreate(savedInstanceState)
        }
    }

    /** Fixed UI state; mirrors the inputs of the legacy bindings in MainActivity.initViews(). */
    private data class UiState(
        val offline: Boolean = false,
        val offlineModeAvailable: Boolean = true,
        val showTitle: Boolean = false,
        val title: String = "",
        val privacyGuard: Boolean = false,
        val names: List<String> = VIDEO_NAMES,
        val selectedIndex: Int = -1,
    )

    /**
     * Stand-in for the adapter created by VideoListView.bindViewModel (which needs AppViewModel.instance).
     * Same item layout and the same normal / selected colors as VideoListView.
     */
    private class FixedVideoAdapter(
        context: Context,
        private val names: List<String>,
        private val selectedIndex: Int,
    ) : RecyclerView.Adapter<FixedVideoAdapter.Holder>() {
        class Holder(val controls: ListItemVideoBinding) : RecyclerView.ViewHolder(controls.root)

        @ColorInt val normalColor = MaterialColors.getColor(context, com.google.android.material.R.attr.colorSurface, Color.WHITE)
        @ColorInt val normalTextColor = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnSurface, Color.BLACK)
        @ColorInt val selectedColor = MaterialColors.getColor(context, com.google.android.material.R.attr.colorSecondary, Color.BLUE)
        @ColorInt val selectedTextColor = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnSecondary, Color.WHITE)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
            Holder(ListItemVideoBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun getItemCount(): Int = names.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            holder.controls.videoItemText.apply {
                text = names[position]
                if (position == selectedIndex) {
                    background = ColorDrawable(selectedColor)
                    setTextColor(selectedTextColor)
                } else {
                    background = ColorDrawable(normalColor)
                    setTextColor(normalTextColor)
                }
            }
        }
    }

    private class Rendered(
        val activity: HostActivity,
        val controls: ActivityMainBinding,
        val panel: PanelVideoListBinding,
        val adapter: FixedVideoAdapter,
        val bitmap: Bitmap,
    ) {
        val density: Float get() = activity.resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).roundToInt()

        /** Pixel of the bitmap at an offset inside [view]. */
        fun pixelIn(view: View, dx: Int, dy: Int): Int {
            val loc = IntArray(2)
            view.getLocationInWindow(loc)
            return bitmap.getPixel(loc[0] + dx, loc[1] + dy)
        }
    }

    private fun render(state: UiState): Rendered {
        ShadowLog.stream = System.out
        // BooApplication.onCreate() is bypassed (it creates AppViewModel); keep the one library init the views need.
        UtLib.initialize(RuntimeEnvironment.getApplication())
        val activity = Robolectric.buildActivity(HostActivity::class.java).setup().get()
        val controls = ActivityMainBinding.inflate(activity.layoutInflater)
        activity.setContentView(controls.root)
        val panel = PanelVideoListBinding.bind(controls.videoListPanel)

        // Toolbar visibility rules of MainActivity.initViews() (hidden = GONE).
        panel.refreshButton.visibility = visibleIf(!state.offline)
        panel.offlineButton.visibility = visibleIf(!state.offline && state.offlineModeAvailable)
        panel.onlineButton.visibility = visibleIf(state.offline)
        panel.selectButton.visibility = visibleIf(state.offline)

        // Player overlays.
        controls.titleText.text = state.title
        controls.titleText.visibility = visibleIf(state.showTitle)
        controls.privacyGuard.visibility = visibleIf(state.privacyGuard)

        // List content.
        val adapter = FixedVideoAdapter(activity, state.names, state.selectedIndex)
        // The selected row is one that is already visible (the state right after tapping a row), so the list is
        // not scrolled: VideoListView.scrollToPosition() is a no-op for a visible row once the list is laid out.
        panel.videoList.adapter = adapter

        ShadowLooper.idleMainLooper()

        // Lay the whole window out at the full display size, then draw it.
        val metrics = activity.resources.displayMetrics
        val decor = activity.window.decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(metrics.widthPixels, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(metrics.heightPixels, View.MeasureSpec.EXACTLY)
        )
        decor.layout(0, 0, metrics.widthPixels, metrics.heightPixels)
        ShadowLooper.idleMainLooper()

        val bitmap = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE) // opaque background, same as for the Compose capture
        decor.draw(canvas)

        val viewer = controls.videoViewer
        println(
            "BASELINE_INFO: display=${metrics.widthPixels}x${metrics.heightPixels} density=${metrics.density} " +
                "root=${controls.root.width}x${controls.root.height} " +
                "panel=${controls.videoListPanel.width}x${controls.videoListPanel.height} " +
                "videoViewer=${viewer.javaClass.name} ${viewer.width}x${viewer.height} children=${viewer.childCount} " +
                "listChildren=${panel.videoList.childCount}"
        )
        return Rendered(activity, controls, panel, adapter, bitmap)
    }

    private fun visibleIf(visible: Boolean): Int = if (visible) View.VISIBLE else View.GONE

    // region common assertions

    private fun assertLandscape(r: Rendered) {
        assertEquals(LANDSCAPE_WIDTH_PX, r.bitmap.width)
        assertEquals(LANDSCAPE_HEIGHT_PX, r.bitmap.height)
        assertEquals("list panel is 300dp wide in landscape", r.dp(300), r.controls.videoListPanel.width)
        assertEquals(r.controls.root.height, r.controls.videoListPanel.height)
        assertEquals("player is to the right of the panel", r.controls.videoListPanel.right, leftInRoot(r, r.controls.videoViewer))
    }

    private fun assertPortrait(r: Rendered) {
        assertEquals(PORTRAIT_WIDTH_PX, r.bitmap.width)
        assertEquals(PORTRAIT_HEIGHT_PX, r.bitmap.height)
        assertEquals("list panel is 240dp high in portrait", r.dp(240), r.controls.videoListPanel.height)
        assertEquals(r.controls.root.width, r.controls.videoListPanel.width)
        assertEquals("player is below the panel", r.controls.videoListPanel.bottom, topInRoot(r, r.controls.videoViewer))
    }

    private fun leftInRoot(r: Rendered, view: View): Int {
        val a = IntArray(2); val b = IntArray(2)
        view.getLocationInWindow(a); r.controls.root.getLocationInWindow(b)
        return a[0] - b[0]
    }

    private fun topInRoot(r: Rendered, view: View): Int {
        val a = IntArray(2); val b = IntArray(2)
        view.getLocationInWindow(a); r.controls.root.getLocationInWindow(b)
        return a[1] - b[1]
    }

    private fun assertAlwaysVisible(r: Rendered) {
        assertEquals(View.VISIBLE, r.panel.booTitleButton.visibility)
        assertEquals("BooDroid title", r.activity.getString(R.string.app_name), r.panel.booTitleButton.text.toString())
        assertEquals(View.VISIBLE, r.panel.hostButton.visibility)
        assertEquals(View.VISIBLE, r.panel.settingButton.visibility)
        assertEquals("media button is 40dp", r.dp(40), r.panel.settingButton.width)
        assertEquals("media button is 40dp", r.dp(40), r.panel.settingButton.height)
        assertTrue("video viewer is laid out", r.controls.videoViewer.width > 0 && r.controls.videoViewer.height > 0)
    }

    private fun assertOnlineToolbar(r: Rendered, offlineAvailable: Boolean = true) {
        assertAlwaysVisible(r)
        assertEquals(View.VISIBLE, r.panel.refreshButton.visibility)
        assertEquals(if (offlineAvailable) View.VISIBLE else View.GONE, r.panel.offlineButton.visibility)
        assertEquals(View.GONE, r.panel.onlineButton.visibility)
        assertEquals(View.GONE, r.panel.selectButton.visibility)
    }

    private fun assertOfflineToolbar(r: Rendered) {
        assertAlwaysVisible(r)
        assertEquals(View.GONE, r.panel.refreshButton.visibility)
        assertEquals(View.GONE, r.panel.offlineButton.visibility)
        assertEquals(View.VISIBLE, r.panel.onlineButton.visibility)
        assertEquals(View.VISIBLE, r.panel.selectButton.visibility)
    }

    private fun assertList(r: Rendered, expectedCount: Int) {
        assertEquals(expectedCount, r.panel.videoList.adapter?.itemCount)
        assertTrue("rows are laid out", r.panel.videoList.childCount > 0)
        val first = r.panel.videoList.findViewHolderForAdapterPosition(0) as? FixedVideoAdapter.Holder
        if (first != null) {
            assertEquals(VIDEO_NAMES[0], first.controls.videoItemText.text.toString())
        }
    }

    private fun assertNoOverlays(r: Rendered) {
        assertEquals(View.GONE, r.controls.titleText.visibility)
        assertEquals(View.GONE, r.controls.privacyGuard.visibility)
    }

    private fun assertTitleOverlay(r: Rendered) {
        val title = r.controls.titleText
        assertEquals(View.VISIBLE, title.visibility)
        assertEquals(TITLE, title.text.toString())
        assertEquals(View.GONE, r.controls.privacyGuard.visibility)
        assertTrue("title has a size", title.width > 0 && title.height > 0)
        val player = title.parent as View
        assertEquals("title is at the top", 0, title.top)
        assertEquals("title is at the end", player.width, title.right)
    }

    private fun assertPrivacyGuard(r: Rendered) {
        val guard = r.controls.privacyGuard
        assertEquals(View.VISIBLE, guard.visibility)
        assertEquals(r.controls.videoViewer.width, guard.width)
        assertEquals(r.controls.videoViewer.height, guard.height)
        assertEquals(
            "privacy guard covers the player with colorSurface",
            r.adapter.normalColor,
            r.pixelIn(guard, guard.width / 2, guard.height / 2)
        )
    }

    private fun assertSelectedRow(r: Rendered) {
        val holder = r.panel.videoList.findViewHolderForAdapterPosition(SELECTED_INDEX) as? FixedVideoAdapter.Holder
        assertNotNull("selected row is on screen", holder)
        val text = holder!!.controls.videoItemText
        assertEquals(VIDEO_NAMES[SELECTED_INDEX], text.text.toString())
        assertEquals(r.adapter.selectedTextColor, text.currentTextColor)
        assertEquals(
            "selected row is filled with colorSecondary",
            r.adapter.selectedColor,
            r.pixelIn(text, r.dp(2), r.dp(2))
        )
        val other = r.panel.videoList.findViewHolderForAdapterPosition(SELECTED_INDEX - 1) as? FixedVideoAdapter.Holder
        assertNotNull("row above the selected one is on screen", other)
        assertEquals(r.adapter.normalTextColor, other!!.controls.videoItemText.currentTextColor)
        assertEquals(r.adapter.normalColor, r.pixelIn(other.controls.videoItemText, r.dp(2), r.dp(2)))
    }

    // endregion

    // region online

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun online_landscape() {
        val r = render(UiState())
        assertLandscape(r)
        assertOnlineToolbar(r)
        assertList(r, VIDEO_NAMES.size)
        assertNoOverlays(r)
        saveScreenshot(r.bitmap, "online_landscape_01_online")
    }

    @Test
    @Config(qualifiers = PORTRAIT)
    fun online_portrait() {
        val r = render(UiState())
        assertPortrait(r)
        assertOnlineToolbar(r)
        assertList(r, VIDEO_NAMES.size)
        assertNoOverlays(r)
        saveScreenshot(r.bitmap, "online_portrait_01_online")
    }

    // endregion

    // region offline

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun offline_landscape() {
        val r = render(UiState(offline = true, names = OFFLINE_NAMES))
        assertLandscape(r)
        assertOfflineToolbar(r)
        assertList(r, OFFLINE_NAMES.size)
        assertEquals("short list is fully laid out", OFFLINE_NAMES.size, r.panel.videoList.childCount)
        assertNoOverlays(r)
        saveScreenshot(r.bitmap, "offline_landscape_01_offline")
    }

    @Test
    @Config(qualifiers = PORTRAIT)
    fun offline_portrait() {
        val r = render(UiState(offline = true, names = OFFLINE_NAMES))
        assertPortrait(r)
        assertOfflineToolbar(r)
        assertList(r, OFFLINE_NAMES.size)
        assertEquals("short list is fully laid out", OFFLINE_NAMES.size, r.panel.videoList.childCount)
        assertNoOverlays(r)
        saveScreenshot(r.bitmap, "offline_portrait_01_offline")
    }

    // endregion

    // region title overlay

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun titleOverlay_landscape() {
        val r = render(UiState(showTitle = true, title = TITLE))
        assertLandscape(r)
        assertOnlineToolbar(r)
        assertList(r, VIDEO_NAMES.size)
        assertTitleOverlay(r)
        saveScreenshot(r.bitmap, "titleOverlay_landscape_01_titleShown")
    }

    @Test
    @Config(qualifiers = PORTRAIT)
    fun titleOverlay_portrait() {
        val r = render(UiState(showTitle = true, title = TITLE))
        assertPortrait(r)
        assertOnlineToolbar(r)
        assertList(r, VIDEO_NAMES.size)
        assertTitleOverlay(r)
        saveScreenshot(r.bitmap, "titleOverlay_portrait_01_titleShown")
    }

    // endregion

    // region privacy guard (server requires authentication, not authenticated yet: offline mode is unavailable)

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun privacyGuard_landscape() {
        val r = render(UiState(offlineModeAvailable = false, privacyGuard = true))
        assertLandscape(r)
        assertOnlineToolbar(r, offlineAvailable = false)
        assertList(r, VIDEO_NAMES.size)
        assertEquals(View.GONE, r.controls.titleText.visibility)
        assertPrivacyGuard(r)
        saveScreenshot(r.bitmap, "privacyGuard_landscape_01_guardShown")
    }

    @Test
    @Config(qualifiers = PORTRAIT)
    fun privacyGuard_portrait() {
        val r = render(UiState(offlineModeAvailable = false, privacyGuard = true))
        assertPortrait(r)
        assertOnlineToolbar(r, offlineAvailable = false)
        assertList(r, VIDEO_NAMES.size)
        assertEquals(View.GONE, r.controls.titleText.visibility)
        assertPrivacyGuard(r)
        saveScreenshot(r.bitmap, "privacyGuard_portrait_01_guardShown")
    }

    // endregion

    // region list with a selected row

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun listSelected_landscape() {
        val r = render(UiState(selectedIndex = SELECTED_INDEX))
        assertLandscape(r)
        assertOnlineToolbar(r)
        assertList(r, VIDEO_NAMES.size)
        assertNoOverlays(r)
        assertSelectedRow(r)
        saveScreenshot(r.bitmap, "listSelected_landscape_01_rowSelected")
    }

    @Test
    @Config(qualifiers = PORTRAIT)
    fun listSelected_portrait() {
        val r = render(UiState(selectedIndex = SELECTED_INDEX))
        assertPortrait(r)
        assertOnlineToolbar(r)
        assertList(r, VIDEO_NAMES.size)
        assertNoOverlays(r)
        assertSelectedRow(r)
        saveScreenshot(r.bitmap, "listSelected_portrait_01_rowSelected")
    }

    // endregion

    // region Compose ("after") captures: MainScreen with the same fixed data, host, theme, qualifiers and capture

    private class ComposeRendered(
        val activity: HostActivity,
        val composeView: ComposeView,
        val bitmap: Bitmap,
    ) {
        val density: Float get() = activity.resources.displayMetrics.density
        fun dp(value: Int): Int = (value * density).roundToInt()
        @ColorInt val surface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSurface, Color.WHITE)
        @ColorInt val secondary = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSecondary, Color.BLUE)

        /** Pixel of the bitmap at an offset from a position in the Compose root. */
        fun pixelAtRoot(x: Float, y: Float, dx: Int, dy: Int): Int {
            val loc = IntArray(2)
            composeView.getLocationInWindow(loc)
            return bitmap.getPixel(loc[0] + x.roundToInt() + dx, loc[1] + y.roundToInt() + dy)
        }
    }

    private fun renderCompose(state: UiState): ComposeRendered {
        ShadowLog.stream = System.out
        UtLib.initialize(RuntimeEnvironment.getApplication())
        val activity = Robolectric.buildActivity(HostActivity::class.java).setup().get()
        // Same rule as MainActivity.initComposeViews(): the orientation of the configuration selects the layout.
        val isLandscape = activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val uiState = MainUiState(
            isLandscape = isLandscape,
            showListPanel = true,
            offlineMode = state.offline,
            offlineModeAvailable = state.offlineModeAvailable,
            showTitle = state.showTitle,
            title = state.title,
            privacyGuard = state.privacyGuard,
            videos = state.names.mapIndexed { index, name -> VideoRowUiState(key = "$index:video-$index", id = "video-$index", name = name) },
            currentVideoId = if (state.selectedIndex >= 0) "video-${state.selectedIndex}" else null,
        )
        val actions = MainActions(
            onSelectOfflineVideo = {},
            onSetupOfflineMode = {},
            onRefresh = {},
            onHostSettings = {},
            onPreferences = {},
            onVideoClick = {},
        )
        val composeView = ComposeView(activity).apply {
            setContent {
                BooTheme {
                    MainScreen(state = uiState, actions = actions, modifier = Modifier.fillMaxSize()) {
                        // The same real, unbound VideoPlayerView as in the baseline (MainActivity.createPlayerView() without the binding).
                        AndroidView(
                            factory = { ViewMainPlayerBinding.inflate(activity.layoutInflater).root },
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
        activity.setContentView(composeView)

        composeRule.waitForIdle()
        ShadowLooper.idleMainLooper()

        // Lay the whole window out at the full display size, then draw it (same capture as render()).
        val metrics = activity.resources.displayMetrics
        val decor = activity.window.decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(metrics.widthPixels, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(metrics.heightPixels, View.MeasureSpec.EXACTLY)
        )
        decor.layout(0, 0, metrics.widthPixels, metrics.heightPixels)
        composeRule.waitForIdle()
        ShadowLooper.idleMainLooper()

        val bitmap = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.WHITE) // opaque background, same as for the View capture
        decor.draw(canvas)

        println(
            "COMPOSE_INFO: display=${metrics.widthPixels}x${metrics.heightPixels} density=${metrics.density} " +
                "composeView=${composeView.width}x${composeView.height} landscape=$isLandscape"
        )
        val rendered = ComposeRendered(activity, composeView, bitmap)
        logParityDiagnostics(state, rendered)
        return rendered
    }

    // region diagnostics (printed to the test output only; no assertion depends on them)

    private fun rectOf(view: View): android.graphics.Rect {
        val loc = IntArray(2)
        view.getLocationInWindow(loc)
        return android.graphics.Rect(loc[0], loc[1], loc[0] + view.width, loc[1] + view.height)
    }

    private fun composeRect(r: ComposeRendered, bounds: androidx.compose.ui.geometry.Rect): android.graphics.Rect {
        val loc = IntArray(2)
        r.composeView.getLocationInWindow(loc)
        return android.graphics.Rect(
            loc[0] + bounds.left.roundToInt(), loc[1] + bounds.top.roundToInt(),
            loc[0] + bounds.right.roundToInt(), loc[1] + bounds.bottom.roundToInt()
        )
    }

    private fun composeTagRect(r: ComposeRendered, tag: String): android.graphics.Rect? =
        composeRule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.let { composeRect(r, it.boundsInRoot) }

    private fun describeText(view: android.widget.TextView): String {
        val fm = view.paint.fontMetricsInt
        val layout = view.layout
        val line0 = if (layout != null && layout.lineCount > 0) "line0[left=${layout.getLineLeft(0)} right=${layout.getLineRight(0)} top=${layout.getLineTop(0)} base=${layout.getLineBaseline(0)} bottom=${layout.getLineBottom(0)}] height=${layout.height} lineEnds=${(0 until layout.lineCount).map { layout.getLineEnd(it) }}" else ""
        return "textSize=${view.textSize} lineHeight=${view.lineHeight} lines=${view.lineCount} fm[asc=${fm.ascent} desc=${fm.descent} top=${fm.top} bottom=${fm.bottom}] " +
            "bold=${view.typeface?.isBold} fakeBold=${view.paint.isFakeBoldText} letterSpacing=${view.letterSpacing} includeFontPadding=${view.includeFontPadding} " +
            "pad[l=${view.totalPaddingLeft} t=${view.totalPaddingTop} r=${view.totalPaddingRight} b=${view.totalPaddingBottom}] color=${Integer.toHexString(view.currentTextColor)} $line0"
    }

    private fun describeComposeText(node: androidx.compose.ui.semantics.SemanticsNode): String {
        val results = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        node.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        val t = results.firstOrNull() ?: return "(no text layout)"
        val style = t.layoutInput.style
        return "fontSize=${style.fontSize} lineHeightStyle=${style.lineHeight} weight=${style.fontWeight} letterSpacing=${style.letterSpacing} color=${Integer.toHexString(style.color.value.shr(32).toInt())} " +
            "lines=${t.lineCount} size=${t.size} line0[left=${t.getLineLeft(0)} right=${t.getLineRight(0)} top=${t.getLineTop(0)} base=${t.firstBaseline} bottom=${t.getLineBottom(0)}] lineEnds=${(0 until t.lineCount).map { t.getLineEnd(it) }}"
    }

    private fun regionDiff(name: String, a: IntArray, b: IntArray, width: Int, height: Int, rect: android.graphics.Rect) {
        var count = 0
        var l = Int.MAX_VALUE; var t = Int.MAX_VALUE; var rr = -1; var bb = -1
        var maxDelta = 0
        for (y in maxOf(0, rect.top) until minOf(height, rect.bottom)) {
            for (x in maxOf(0, rect.left) until minOf(width, rect.right)) {
                val p = a[y * width + x]; val q = b[y * width + x]
                if (p != q) {
                    count++
                    if (x < l) l = x; if (x > rr) rr = x; if (y < t) t = y; if (y > bb) bb = y
                    val d = maxOf(
                        kotlin.math.abs(Color.red(p) - Color.red(q)),
                        kotlin.math.abs(Color.green(p) - Color.green(q)),
                        kotlin.math.abs(Color.blue(p) - Color.blue(q))
                    )
                    if (d > maxDelta) maxDelta = d
                }
            }
        }
        println("PARITY_DIFF $name rect=${rect.toShortString()} mismatched=$count of ${rect.width() * rect.height()} bbox=[$l,$t][$rr,$bb] maxChannelDelta=$maxDelta")
    }

    private fun hex(pixel: Int): String = Integer.toHexString(pixel)

    private fun findPlayer(view: View): View? {
        if (view is io.github.toyota32k.lib.player.view.VideoPlayerView) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) findPlayer(view.getChildAt(i))?.let { return it }
        }
        return null
    }

    private fun dumpViews(root: View): List<String> {
        val out = mutableListOf<String>()
        fun walk(view: View, depth: Int) {
            val name = if (view.id != View.NO_ID) runCatching { view.resources.getResourceEntryName(view.id) }.getOrDefault("?") else "-"
            val extra = when (view) {
                is android.widget.TextView -> " text='${view.text}' textSize=${view.textSize}"
                else -> ""
            }
            out += "${"  ".repeat(depth)}${view.javaClass.simpleName}#$name vis=${view.visibility} alpha=${view.alpha} enabled=${view.isEnabled} rect=${rectOf(view).toShortString()}$extra"
            if (view is ViewGroup) for (i in 0 until view.childCount) walk(view.getChildAt(i), depth + 1)
        }
        walk(root, 0)
        return out
    }

    /** Renders the legacy layout with the same state and prints the geometry of both trees and per-region pixel differences. */
    private fun logParityDiagnostics(state: UiState, c: ComposeRendered) {
        val v = render(state)
        val w = v.bitmap.width; val h = v.bitmap.height
        if (w != c.bitmap.width || h != c.bitmap.height) {
            println("PARITY size differs: view=${w}x$h compose=${c.bitmap.width}x${c.bitmap.height}")
            return
        }
        val a = IntArray(w * h).also { v.bitmap.getPixels(it, 0, w, 0, 0, w, h) }
        val b = IntArray(w * h).also { c.bitmap.getPixels(it, 0, w, 0, 0, w, h) }

        val viewRects = linkedMapOf<String, android.graphics.Rect?>(
            MainScreenTestTags.LIST_PANEL to rectOf(v.controls.videoListPanel),
            MainScreenTestTags.TOOLBAR to rectOf(v.panel.toolbar),
            MainScreenTestTags.TITLE_BUTTON to rectOf(v.panel.booTitleButton),
            MainScreenTestTags.ONLINE_BUTTON to v.panel.onlineButton.takeIf { it.visibility == View.VISIBLE }?.let(::rectOf),
            MainScreenTestTags.OFFLINE_BUTTON to v.panel.offlineButton.takeIf { it.visibility == View.VISIBLE }?.let(::rectOf),
            MainScreenTestTags.SELECT_BUTTON to v.panel.selectButton.takeIf { it.visibility == View.VISIBLE }?.let(::rectOf),
            MainScreenTestTags.REFRESH_BUTTON to v.panel.refreshButton.takeIf { it.visibility == View.VISIBLE }?.let(::rectOf),
            MainScreenTestTags.HOST_BUTTON to rectOf(v.panel.hostButton),
            MainScreenTestTags.SETTING_BUTTON to rectOf(v.panel.settingButton),
            MainScreenTestTags.VIDEO_LIST to rectOf(v.panel.videoList),
            MainScreenTestTags.PLAYER_AREA to rectOf(v.controls.videoViewer),
            MainScreenTestTags.TITLE_TEXT to v.controls.titleText.takeIf { it.visibility == View.VISIBLE }?.let(::rectOf),
            MainScreenTestTags.PRIVACY_GUARD to v.controls.privacyGuard.takeIf { it.visibility == View.VISIBLE }?.let(::rectOf),
        )
        for ((tag, viewRect) in viewRects) {
            val composeRect = composeTagRect(c, tag)
            println("PARITY_RECT $tag view=${viewRect?.toShortString()} compose=${composeRect?.toShortString()} same=${viewRect == composeRect}")
            if (viewRect != null) regionDiff(tag, a, b, w, h, viewRect)
        }
        regionDiff("whole", a, b, w, h, android.graphics.Rect(0, 0, w, h))

        // player: is the legacy capture itself repeatable, and is the player laid out the same in both hosts?
        if (!state.privacyGuard && !state.showTitle) {
            val v2 = render(state)
            val a2 = IntArray(w * h).also { v2.bitmap.getPixels(it, 0, w, 0, 0, w, h) }
            regionDiff("player_area_view_vs_second_view", a, a2, w, h, rectOf(v.controls.videoViewer))
            regionDiff("whole_view_vs_second_view", a, a2, w, h, android.graphics.Rect(0, 0, w, h))
            val viewPlayer = dumpViews(v.controls.videoViewer)
            val composePlayer = findPlayer(c.composeView)?.let { dumpViews(it) } ?: emptyList()
            println("PARITY_PLAYER_TREE viewNodes=${viewPlayer.size} composeNodes=${composePlayer.size} identical=${viewPlayer == composePlayer}")
            for (i in 0 until maxOf(viewPlayer.size, composePlayer.size)) {
                val x = viewPlayer.getOrNull(i); val y = composePlayer.getOrNull(i)
                if (x != y) println("PARITY_PLAYER_NODE DIFF view=$x compose=$y")
            }
        }

        // rows
        val composeRows = composeRule.onAllNodesWithTag(MainScreenTestTags.VIDEO_ITEM).fetchSemanticsNodes()
        val list = v.panel.videoList
        println("PARITY_ROWS viewChildren=${list.childCount} composeRows=${composeRows.size}")
        for (i in 0 until minOf(8, maxOf(list.childCount, composeRows.size))) {
            val holder = list.findViewHolderForAdapterPosition(i) as? FixedVideoAdapter.Holder
            val itemRect = holder?.let { rectOf(it.itemView) }
            val textRect = holder?.let { rectOf(it.controls.videoItemText) }
            val cRect = composeRows.getOrNull(i)?.let { composeRect(c, it.boundsInRoot) }
            println("PARITY_ROW $i viewItem=${itemRect?.toShortString()} viewText=${textRect?.toShortString()} composeText=${cRect?.toShortString()}")
            if (i == 0 || i == 3) {
                holder?.let { println("PARITY_ROW_TEXT $i view: ${describeText(it.controls.videoItemText)}") }
                composeRows.getOrNull(i)?.let { println("PARITY_ROW_TEXT $i compose: ${describeComposeText(it)}") }
            }
        }
        // divider / row colors
        (list.findViewHolderForAdapterPosition(0) as? FixedVideoAdapter.Holder)?.let { holder ->
            val item = rectOf(holder.itemView)
            val x = item.centerX()
            val column = (item.bottom - 6..item.bottom + 2).joinToString { y -> "y=$y view=${hex(a[y * w + x])} compose=${hex(b[y * w + x])}" }
            println("PARITY_DIVIDER x=$x $column")
        }
        composeRows.firstOrNull()?.let { node ->
            val rect = composeRect(c, node.boundsInRoot)
            val x = rect.centerX()
            val column = (rect.bottom - 3..rect.bottom + 5).joinToString { y -> "y=$y view=${hex(a[y * w + x])} compose=${hex(b[y * w + x])}" }
            println("PARITY_DIVIDER_COMPOSE x=$x $column")
        }

        // toolbar title
        println("PARITY_TITLE view: ${describeText(v.panel.booTitleButton)} minW=${v.panel.booTitleButton.minimumWidth} minH=${v.panel.booTitleButton.minimumHeight} insets=${(v.panel.booTitleButton as? com.google.android.material.button.MaterialButton)?.let { "${it.insetTop}/${it.insetBottom}" }}")
        composeRule.onAllNodes(androidx.compose.ui.test.hasText(c.activity.getString(R.string.app_name)), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.let {
            println("PARITY_TITLE compose: bounds=${composeRect(c, it.boundsInRoot).toShortString()} ${describeComposeText(it)}")
        }
        // title overlay
        if (state.showTitle) {
            println("PARITY_OVERLAY view: ${describeText(v.controls.titleText)} alpha=${v.controls.titleText.alpha}")
            composeRule.onAllNodesWithTag(MainScreenTestTags.TITLE_TEXT).fetchSemanticsNodes().firstOrNull()?.let {
                println("PARITY_OVERLAY compose: ${describeComposeText(it)}")
            }
            val rect = rectOf(v.controls.titleText)
            println("PARITY_OVERLAY_PIXEL at(${rect.left + 2},${rect.top + 2}) view=${hex(a[(rect.top + 2) * w + rect.left + 2])} compose=${hex(b[(rect.top + 2) * w + rect.left + 2])}")
        }
        // colors
        val panel = rectOf(v.controls.videoListPanel)
        val tb = rectOf(v.panel.toolbar)
        println("PARITY_COLOR toolbarBg view=${hex(a[(tb.top + 3) * w + tb.left + 3])} compose=${hex(b[(tb.top + 3) * w + tb.left + 3])}")
        println("PARITY_COLOR panelBottomEdge view=${hex(a[(panel.bottom - 1) * w + panel.centerX()])} compose=${hex(b[(panel.bottom - 1) * w + panel.centerX()])}")
        val listRect = rectOf(v.panel.videoList)
        println("PARITY_COLOR listBottom view=${hex(a[(listRect.bottom - 2) * w + listRect.centerX()])} compose=${hex(b[(listRect.bottom - 2) * w + listRect.centerX()])}")
    }

    // endregion

    /** The Compose path really ran: an attached, visible ComposeView with the MainScreen tree in it. */
    private fun assertComposeHosted(r: ComposeRendered) {
        assertTrue("ComposeView is attached", r.composeView.isAttachedToWindow)
        assertTrue("ComposeView is shown", r.composeView.isShown)
        assertTrue("ComposeView is laid out", r.composeView.width > 0 && r.composeView.height > 0)
        assertEquals("no legacy layout in the Compose host", null, r.activity.findViewById<View>(R.id.video_list_panel))
        composeRule.onNodeWithTag(MainScreenTestTags.LIST_PANEL).assertIsDisplayed()
        composeRule.onNodeWithTag(MainScreenTestTags.PLAYER_AREA).assertIsDisplayed()
        composeRule.onNodeWithText(r.activity.getString(R.string.app_name)).assertIsDisplayed()
        composeRule.onNodeWithTag(MainScreenTestTags.HOST_BUTTON).assertIsDisplayed()
        composeRule.onNodeWithTag(MainScreenTestTags.SETTING_BUTTON).assertIsDisplayed().assertWidthIsEqualTo(40.dp).assertHeightIsEqualTo(40.dp)
    }

    private fun assertComposeLandscape(r: ComposeRendered) {
        assertEquals(LANDSCAPE_WIDTH_PX, r.bitmap.width)
        assertEquals(LANDSCAPE_HEIGHT_PX, r.bitmap.height)
        composeRule.onNodeWithTag(MainScreenTestTags.LIST_PANEL).assertWidthIsEqualTo(300.dp)
    }

    private fun assertComposePortrait(r: ComposeRendered) {
        assertEquals(PORTRAIT_WIDTH_PX, r.bitmap.width)
        assertEquals(PORTRAIT_HEIGHT_PX, r.bitmap.height)
        composeRule.onNodeWithTag(MainScreenTestTags.LIST_PANEL).assertHeightIsEqualTo(240.dp)
    }

    private fun assertComposeTag(tag: String, exists: Boolean) {
        if (exists) composeRule.onNodeWithTag(tag).assertIsDisplayed() else composeRule.onNodeWithTag(tag).assertDoesNotExist()
    }

    private fun assertComposeOnlineToolbar(offlineAvailable: Boolean = true) {
        assertComposeTag(MainScreenTestTags.REFRESH_BUTTON, true)
        assertComposeTag(MainScreenTestTags.OFFLINE_BUTTON, offlineAvailable)
        assertComposeTag(MainScreenTestTags.ONLINE_BUTTON, false)
        assertComposeTag(MainScreenTestTags.SELECT_BUTTON, false)
    }

    private fun assertComposeOfflineToolbar() {
        assertComposeTag(MainScreenTestTags.REFRESH_BUTTON, false)
        assertComposeTag(MainScreenTestTags.OFFLINE_BUTTON, false)
        assertComposeTag(MainScreenTestTags.ONLINE_BUTTON, true)
        assertComposeTag(MainScreenTestTags.SELECT_BUTTON, true)
    }

    /** Real domain data is rendered: the first row shows the first name. */
    private fun assertComposeList(expectedVisibleAtLeast: Int) {
        val rows = composeRule.onAllNodesWithTag(MainScreenTestTags.VIDEO_ITEM)
        assertTrue("rows are laid out", rows.fetchSemanticsNodes().size >= expectedVisibleAtLeast)
        rows.onFirst().assertTextEquals(VIDEO_NAMES[0])
    }

    private fun assertComposeNoOverlays() {
        assertComposeTag(MainScreenTestTags.TITLE_TEXT, false)
        assertComposeTag(MainScreenTestTags.PRIVACY_GUARD, false)
    }

    private fun assertComposeTitleOverlay() {
        composeRule.onNodeWithTag(MainScreenTestTags.TITLE_TEXT).assertIsDisplayed().assertTextEquals(TITLE)
        assertComposeTag(MainScreenTestTags.PRIVACY_GUARD, false)
    }

    private fun assertComposePrivacyGuard(r: ComposeRendered) {
        assertComposeTag(MainScreenTestTags.TITLE_TEXT, false)
        val bounds = composeRule.onNodeWithTag(MainScreenTestTags.PRIVACY_GUARD).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertEquals(
            "privacy guard covers the player with colorSurface",
            r.surface,
            r.pixelAtRoot(bounds.center.x, bounds.center.y, 0, 0)
        )
    }

    private fun assertComposeSelectedRow(r: ComposeRendered) {
        val rows = composeRule.onAllNodesWithTag(MainScreenTestTags.VIDEO_ITEM)
        rows[SELECTED_INDEX].assertTextEquals(VIDEO_NAMES[SELECTED_INDEX]).assertIsSelected()
        rows[SELECTED_INDEX - 1].assertIsNotSelected()
        val selected = rows[SELECTED_INDEX].fetchSemanticsNode().boundsInRoot
        assertEquals("selected row is filled with colorSecondary", r.secondary, r.pixelAtRoot(selected.left, selected.top, r.dp(2), r.dp(2)))
        val other = rows[SELECTED_INDEX - 1].fetchSemanticsNode().boundsInRoot
        assertEquals(r.surface, r.pixelAtRoot(other.left, other.top, r.dp(2), r.dp(2)))
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun online_landscape_compose() {
        val r = renderCompose(UiState())
        assertComposeHosted(r)
        assertComposeLandscape(r)
        assertComposeOnlineToolbar()
        assertComposeList(3)
        assertComposeNoOverlays()
        saveComposeScreenshot(r.bitmap, "online_landscape_01_online")
    }

    @Test
    @Config(qualifiers = PORTRAIT)
    fun online_portrait_compose() {
        val r = renderCompose(UiState())
        assertComposeHosted(r)
        assertComposePortrait(r)
        assertComposeOnlineToolbar()
        assertComposeList(3)
        assertComposeNoOverlays()
        saveComposeScreenshot(r.bitmap, "online_portrait_01_online")
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun offline_landscape_compose() {
        val r = renderCompose(UiState(offline = true, names = OFFLINE_NAMES))
        assertComposeHosted(r)
        assertComposeLandscape(r)
        assertComposeOfflineToolbar()
        assertComposeList(OFFLINE_NAMES.size)
        assertEquals("short list is fully laid out", OFFLINE_NAMES.size, composeRule.onAllNodesWithTag(MainScreenTestTags.VIDEO_ITEM).fetchSemanticsNodes().size)
        assertComposeNoOverlays()
        saveComposeScreenshot(r.bitmap, "offline_landscape_01_offline")
    }

    @Test
    @Config(qualifiers = PORTRAIT)
    fun offline_portrait_compose() {
        val r = renderCompose(UiState(offline = true, names = OFFLINE_NAMES))
        assertComposeHosted(r)
        assertComposePortrait(r)
        assertComposeOfflineToolbar()
        assertComposeList(OFFLINE_NAMES.size)
        assertEquals("short list is fully laid out", OFFLINE_NAMES.size, composeRule.onAllNodesWithTag(MainScreenTestTags.VIDEO_ITEM).fetchSemanticsNodes().size)
        assertComposeNoOverlays()
        saveComposeScreenshot(r.bitmap, "offline_portrait_01_offline")
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun titleOverlay_landscape_compose() {
        val r = renderCompose(UiState(showTitle = true, title = TITLE))
        assertComposeHosted(r)
        assertComposeLandscape(r)
        assertComposeOnlineToolbar()
        assertComposeList(3)
        assertComposeTitleOverlay()
        saveComposeScreenshot(r.bitmap, "titleOverlay_landscape_01_titleShown")
    }

    @Test
    @Config(qualifiers = PORTRAIT)
    fun titleOverlay_portrait_compose() {
        val r = renderCompose(UiState(showTitle = true, title = TITLE))
        assertComposeHosted(r)
        assertComposePortrait(r)
        assertComposeOnlineToolbar()
        assertComposeList(3)
        assertComposeTitleOverlay()
        saveComposeScreenshot(r.bitmap, "titleOverlay_portrait_01_titleShown")
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun privacyGuard_landscape_compose() {
        val r = renderCompose(UiState(offlineModeAvailable = false, privacyGuard = true))
        assertComposeHosted(r)
        assertComposeLandscape(r)
        assertComposeOnlineToolbar(offlineAvailable = false)
        assertComposeList(3)
        assertComposePrivacyGuard(r)
        saveComposeScreenshot(r.bitmap, "privacyGuard_landscape_01_guardShown")
    }

    @Test
    @Config(qualifiers = PORTRAIT)
    fun privacyGuard_portrait_compose() {
        val r = renderCompose(UiState(offlineModeAvailable = false, privacyGuard = true))
        assertComposeHosted(r)
        assertComposePortrait(r)
        assertComposeOnlineToolbar(offlineAvailable = false)
        assertComposeList(3)
        assertComposePrivacyGuard(r)
        saveComposeScreenshot(r.bitmap, "privacyGuard_portrait_01_guardShown")
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun listSelected_landscape_compose() {
        val r = renderCompose(UiState(selectedIndex = SELECTED_INDEX))
        assertComposeHosted(r)
        assertComposeLandscape(r)
        assertComposeOnlineToolbar()
        assertComposeList(3)
        assertComposeNoOverlays()
        assertComposeSelectedRow(r)
        saveComposeScreenshot(r.bitmap, "listSelected_landscape_01_rowSelected")
    }

    @Test
    @Config(qualifiers = PORTRAIT)
    fun listSelected_portrait_compose() {
        val r = renderCompose(UiState(selectedIndex = SELECTED_INDEX))
        assertComposeHosted(r)
        assertComposePortrait(r)
        assertComposeOnlineToolbar()
        assertComposeList(3)
        assertComposeNoOverlays()
        assertComposeSelectedRow(r)
        saveComposeScreenshot(r.bitmap, "listSelected_portrait_01_rowSelected")
    }

    /**
     * The Compose captures have the same file names as their View counterparts (1:1 before / after pairs),
     * so they are written to their own directory.
     */
    private fun saveComposeScreenshot(bitmap: Bitmap, fileName: String) {
        val localDir = File(COMPOSE_SCREENSHOT_DIR)
        if (!localDir.exists()) {
            localDir.mkdirs()
        }
        val file = File(localDir, "$fileName.png")
        try {
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            println("SCREENSHOT_DIR: ${localDir.absolutePath}")
            println("SCREENSHOT_FILE: ${file.name} ${bitmap.width}x${bitmap.height} bytes=${file.length()}")
        } catch (e: IOException) {
            e.printStackTrace()
        }
        assertTrue("screenshot $fileName was written", file.isFile && file.length() > 0)
    }

    // endregion

    private fun saveScreenshot(bitmap: Bitmap, fileName: String) {
        val localDir = File("build/outputs/screenshots/${this::class.java.simpleName}")
        if (!localDir.exists()) {
            localDir.mkdirs()
        }
        val file = File(localDir, "$fileName.png")
        try {
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            println("SCREENSHOT_DIR: ${localDir.absolutePath}")
            println("SCREENSHOT_FILE: ${file.name} ${bitmap.width}x${bitmap.height} bytes=${file.length()}")
        } catch (e: IOException) {
            e.printStackTrace()
        }
        assertTrue("screenshot $fileName was written", file.isFile && file.length() > 0)
    }

    companion object {
        // Samsung Galaxy S25 (2025): 1080 x 2340 px, 480dpi (xxhdpi, density 3.0) -> 360 x 780 dp.
        const val PORTRAIT = "w360dp-h780dp-port-notnight-xxhdpi"
        const val LANDSCAPE = "w780dp-h360dp-land-notnight-xxhdpi"
        const val PORTRAIT_WIDTH_PX = 1080
        const val PORTRAIT_HEIGHT_PX = 2340
        const val LANDSCAPE_WIDTH_PX = 2340
        const val LANDSCAPE_HEIGHT_PX = 1080

        const val COMPOSE_SCREENSHOT_DIR = "build/outputs/screenshots/VisualBaselineTest_compose"

        const val SELECTED_INDEX = 2
        const val TITLE = "Sample Video 03 - Second Chapter"

        /** Enough rows to overflow the panel in both orientations; one long name that wraps. */
        val VIDEO_NAMES: List<String> = listOf(
            "Sample Video 01 - Opening",
            "Sample Video 02 - First Chapter",
            "Sample Video 03 - Second Chapter",
            "Sample Video 04 - A very long video title that does not fit into a single line of the list panel and has to wrap",
            "Sample Video 05",
            "Sample Video 06",
            "Sample Video 07",
            "Sample Video 08",
            "Sample Video 09",
            "Sample Video 10",
            "Sample Video 11",
            "Sample Video 12",
            "Sample Video 13",
            "Sample Video 14",
            "Sample Video 15",
            "Sample Video 16",
            "Sample Video 17",
            "Sample Video 18",
            "Sample Video 19",
            "Sample Video 20",
        )

        /** Small data set (offline library). */
        val OFFLINE_NAMES: List<String> = VIDEO_NAMES.take(3)

        @JvmStatic
        @BeforeClass
        fun clearScreenshots() {
            File("build/outputs/screenshots/VisualBaselineTest")
                .listFiles { file -> file.extension == "png" }
                ?.forEach { it.delete() }
            File(COMPOSE_SCREENSHOT_DIR)
                .listFiles { file -> file.extension == "png" }
                ?.forEach { it.delete() }
        }
    }
}

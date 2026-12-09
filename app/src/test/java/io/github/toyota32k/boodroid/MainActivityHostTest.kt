package io.github.toyota32k.boodroid

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.toyota32k.boodroid.compose.ComposeMigrationFlags
import io.github.toyota32k.boodroid.compose.main.MainScreenTestTags
import io.github.toyota32k.boodroid.data.NetClient
import io.github.toyota32k.boodroid.data.VideoItem
import io.github.toyota32k.boodroid.data.VideoListSource
import io.github.toyota32k.boodroid.view.VideoListView
import io.github.toyota32k.boodroid.viewmodel.AppViewModel
import io.github.toyota32k.lib.player.model.PlayerControllerModel.WindowMode
import io.github.toyota32k.lib.player.view.VideoPlayerView
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.util.Collections

/**
 * Dual-state integration test of the host: the real [MainActivity] (with the real BooApplication, AppViewModel,
 * MainViewModel and player model) launched with [ComposeMigrationFlags.mainActivityCompose] off and on.
 *
 * - flag off: the legacy activity_main.xml is the content, and there is no ComposeView
 * - flag on: the Compose MainScreen is the content, and the legacy views do not exist
 *
 * The application starts with empty settings (no host), so nothing is requested from a server; a ProxySelector
 * guard records every connection attempt and each test asserts that there was none.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = BooApplication::class, qualifiers = "w360dp-h780dp-port-notnight-xxhdpi")
class MainActivityHostTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    /** Records connection attempts and sends them to a closed local port instead of the network. */
    private object NetworkGuard : ProxySelector() {
        val attempts: MutableList<String> = Collections.synchronizedList(mutableListOf())
        override fun select(uri: URI?): List<Proxy> {
            attempts += uri.toString()
            return listOf(Proxy(Proxy.Type.HTTP, InetSocketAddress.createUnresolved("127.0.0.1", 9)))
        }
        override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) {}
    }

    private var savedFlag = false
    private var savedProxySelector: ProxySelector? = null
    private var controller: ActivityController<MainActivity>? = null

    @Before
    fun setUp() {
        savedFlag = ComposeMigrationFlags.mainActivityCompose.get()
        savedProxySelector = ProxySelector.getDefault()
        NetworkGuard.attempts.clear()
        ProxySelector.setDefault(NetworkGuard)
    }

    @After
    fun tearDown() {
        try {
            controller?.pause()?.stop()?.destroy()
        } finally {
            controller = null
            ComposeMigrationFlags.mainActivityCompose.set(savedFlag)
            ProxySelector.setDefault(savedProxySelector)
        }
    }

    // region helpers

    private fun idle() {
        ShadowLooper.idleMainLooper()
        // without a Compose hierarchy (flag off) waitForIdle() only waits for its timeout
        if (ComposeMigrationFlags.mainActivityCompose.get()) {
            composeRule.waitForIdle()
            ShadowLooper.idleMainLooper()
        }
    }

    /** Lets the background work of the start-up (the list refresh, which finds no host) come back to the main thread. */
    private fun settle() {
        repeat(10) {
            Thread.sleep(20)
            idle()
        }
    }

    /** The flag is set before the Activity is built: it is read in MainActivity.initViews(). */
    private fun launch(compose: Boolean): MainActivity {
        ComposeMigrationFlags.mainActivityCompose.set(compose)
        val c = Robolectric.buildActivity(MainActivity::class.java)
        controller = c
        val activity = c.setup().get()
        settle()
        assertFalse("the application starts without a host", AppViewModel.instance.settings.isValid)
        assertFalse("the application starts online", AppViewModel.instance.offlineMode)
        return activity
    }

    /** Real domain data: the list the ViewModel exposes to both implementations. */
    private fun seedVideoList(): VideoListSource {
        val items = VIDEO_NAMES.mapIndexed { index, name ->
            VideoItem(JSONObject().put("id", "host-video-$index").put("name", name), emptyList())
        }
        val source = VideoListSource(items, 0L)
        AppViewModel.instance.videoListSource = source
        settle()
        assertSame("the list was not replaced by the start-up refresh", source, AppViewModel.instance.videoListSource)
        return source
    }

    private fun setWindowMode(mode: WindowMode) {
        val source = AppViewModel.instance.controlPanelModelSource
        val model = source.fetch()
        try {
            model.setWindowMode(mode)
        } finally {
            source.release(model)
        }
        settle()
        val check = source.fetch()
        try {
            assertEquals(mode, check.windowMode.value)
        } finally {
            source.release(check)
        }
    }

    private fun contentChildren(activity: MainActivity): List<View> {
        val content = activity.findViewById<ViewGroup>(android.R.id.content)
        return (0 until content.childCount).map { content.getChildAt(it) }
    }

    private fun descendants(view: View): List<View> =
        if (view is ViewGroup) (0 until view.childCount).flatMap { listOf(view.getChildAt(it)) + descendants(view.getChildAt(it)) } else emptyList()

    private fun allViews(activity: MainActivity): List<View> =
        descendants(activity.window.decorView)

    private fun assertNoNetwork() {
        // the guard is really in the path of the application's HTTP client (also used by the player)
        assertSame("the HTTP client of the application uses the guard", NetworkGuard, NetClient.client.proxySelector)
        assertEquals("connection attempts", emptyList<String>(), NetworkGuard.attempts.toList())
    }

    private fun legacyRowTexts(list: VideoListView): List<String> =
        (0 until list.childCount).map { list.getChildAt(it).findViewById<TextView>(R.id.video_item_text).text.toString() }

    /** flag off: activity_main.xml is attached, and nothing of Compose. */
    private fun assertLegacyContent(activity: MainActivity): View {
        assertEquals("no ComposeView anywhere in the window", emptyList<View>(), allViews(activity).filterIsInstance<ComposeView>())
        val root = activity.findViewById<View>(R.id.main)
        assertNotNull("activity_main.xml root", root)
        assertTrue("the legacy root is the content view", contentChildren(activity).contains(root))
        val panel = activity.findViewById<View>(R.id.video_list_panel)
        assertNotNull("video_list_panel", panel)
        assertTrue("video_list_panel is attached", panel.isAttachedToWindow)
        val list = activity.findViewById<View>(R.id.video_list)
        assertTrue("video_list is the legacy VideoListView", list is VideoListView)
        assertTrue("video_list is attached", list.isAttachedToWindow)
        val viewer = activity.findViewById<View>(R.id.video_viewer)
        assertTrue("video_viewer is the player", viewer is VideoPlayerView)
        assertTrue("video_viewer is attached", viewer.isAttachedToWindow)
        assertNotNull("legacy toolbar", activity.findViewById<View>(R.id.toolbar))
        return panel
    }

    /** flag on: a ComposeView with the MainScreen tree is attached, and nothing of activity_main.xml. */
    private fun assertComposeContent(activity: MainActivity): ComposeView {
        val composeViews = contentChildren(activity).filterIsInstance<ComposeView>()
        assertEquals("one ComposeView is the content view", 1, composeViews.size)
        val composeView = composeViews[0]
        assertTrue("ComposeView is attached", composeView.isAttachedToWindow)
        assertTrue("ComposeView is shown", composeView.isShown)
        assertTrue("ComposeView is laid out", composeView.width > 0 && composeView.height > 0)
        assertNull("no activity_main.xml root", activity.findViewById<View>(R.id.main))
        assertNull("no legacy video_list_panel", activity.findViewById<View>(R.id.video_list_panel))
        assertNull("no legacy video_list", activity.findViewById<View>(R.id.video_list))
        assertNull("no legacy toolbar", activity.findViewById<View>(R.id.toolbar))
        assertNull("no legacy title_text", activity.findViewById<View>(R.id.title_text))
        assertNull("no legacy privacy_guard", activity.findViewById<View>(R.id.privacy_guard))
        assertEquals("no legacy VideoListView", emptyList<View>(), allViews(activity).filterIsInstance<VideoListView>())
        // the player stays a View, created by MainActivity.createPlayerView() inside the Compose tree
        val players = descendants(composeView).filterIsInstance<VideoPlayerView>()
        assertEquals("one VideoPlayerView inside the ComposeView", 1, players.size)
        assertTrue("the player is attached", players[0].isAttachedToWindow)
        return composeView
    }

    private fun assertVisible(activity: MainActivity, id: Int, visible: Boolean) {
        val view = activity.findViewById<View>(id)
        assertNotNull(view)
        assertEquals(
            "visibility of ${activity.resources.getResourceEntryName(id)}",
            if (visible) View.VISIBLE else View.GONE,
            view.visibility
        )
    }

    private fun assertTag(tag: String, exists: Boolean) {
        if (exists) composeRule.onNodeWithTag(tag).assertIsDisplayed() else composeRule.onNodeWithTag(tag).assertDoesNotExist()
    }

    // endregion

    @Test
    fun flagOff_legacyLayoutIsTheContent_withDomainData() {
        val activity = launch(compose = false)

        val panel = assertLegacyContent(activity)
        assertEquals(View.VISIBLE, panel.visibility)
        assertEquals(activity.getString(R.string.app_name), activity.findViewById<TextView>(R.id.boo_title_button).text.toString())
        // online, server without authentication
        assertVisible(activity, R.id.refresh_button, true)
        assertVisible(activity, R.id.offline_button, true)
        assertVisible(activity, R.id.online_button, false)
        assertVisible(activity, R.id.select_button, false)
        assertVisible(activity, R.id.host_button, true)
        assertVisible(activity, R.id.setting_button, true)
        assertVisible(activity, R.id.privacy_guard, false)

        // the list of the ViewModel reaches the legacy list
        val list = activity.findViewById<VideoListView>(R.id.video_list)
        assertEquals(0, list.adapter?.itemCount ?: 0)
        seedVideoList()
        assertEquals(VIDEO_NAMES.size, list.adapter?.itemCount)
        assertEquals(VIDEO_NAMES, legacyRowTexts(list))

        // the offline mode of the ViewModel reaches the legacy toolbar
        AppViewModel.instance.offlineModeFlow.value = true
        settle()
        assertVisible(activity, R.id.refresh_button, false)
        assertVisible(activity, R.id.offline_button, false)
        assertVisible(activity, R.id.online_button, true)
        assertVisible(activity, R.id.select_button, true)

        assertLegacyContent(activity)
        assertNoNetwork()
    }

    @Test
    fun flagOn_composeTreeIsTheContent_withDomainData() {
        val activity = launch(compose = true)

        assertComposeContent(activity)
        assertTag(MainScreenTestTags.LIST_PANEL, true)
        assertTag(MainScreenTestTags.TOOLBAR, true)
        assertTag(MainScreenTestTags.VIDEO_LIST, true)
        assertTag(MainScreenTestTags.PLAYER_AREA, true)
        composeRule.onNodeWithText(activity.getString(R.string.app_name)).assertIsDisplayed()
        // online, server without authentication
        assertTag(MainScreenTestTags.REFRESH_BUTTON, true)
        assertTag(MainScreenTestTags.OFFLINE_BUTTON, true)
        assertTag(MainScreenTestTags.ONLINE_BUTTON, false)
        assertTag(MainScreenTestTags.SELECT_BUTTON, false)
        assertTag(MainScreenTestTags.HOST_BUTTON, true)
        assertTag(MainScreenTestTags.SETTING_BUTTON, true)
        assertTag(MainScreenTestTags.PRIVACY_GUARD, false)

        // the list of the ViewModel reaches the Compose list
        assertEquals(0, composeRule.onAllNodesWithTag(MainScreenTestTags.VIDEO_ITEM).fetchSemanticsNodes().size)
        seedVideoList()
        val rows = composeRule.onAllNodesWithTag(MainScreenTestTags.VIDEO_ITEM)
        assertEquals(VIDEO_NAMES.size, rows.fetchSemanticsNodes().size)
        VIDEO_NAMES.forEachIndexed { index, name -> rows[index].assertIsDisplayed().assertTextEquals(name) }

        // the offline mode of the ViewModel reaches the Compose toolbar
        AppViewModel.instance.offlineModeFlow.value = true
        settle()
        assertTag(MainScreenTestTags.REFRESH_BUTTON, false)
        assertTag(MainScreenTestTags.OFFLINE_BUTTON, false)
        assertTag(MainScreenTestTags.ONLINE_BUTTON, true)
        assertTag(MainScreenTestTags.SELECT_BUTTON, true)

        assertComposeContent(activity)
        assertNoNetwork()
    }

    @Test
    fun flagOff_fullscreenHidesTheLegacyPanel_normalShowsItAgain() {
        val activity = launch(compose = false)
        val panel = assertLegacyContent(activity)
        assertEquals(View.VISIBLE, panel.visibility)

        setWindowMode(WindowMode.FULLSCREEN)
        assertSame("the same legacy layout", panel, activity.findViewById(R.id.video_list_panel))
        assertEquals("panel is gone in fullscreen", View.GONE, panel.visibility)
        assertTrue("the player stays", activity.findViewById<View>(R.id.video_viewer).isShown)

        setWindowMode(WindowMode.NORMAL)
        assertEquals("panel is back in normal mode", View.VISIBLE, panel.visibility)
        assertLegacyContent(activity)
        assertNoNetwork()
    }

    @Test
    fun flagOn_fullscreenHidesTheComposePanel_normalShowsItAgain() {
        val activity = launch(compose = true)
        val composeView = assertComposeContent(activity)
        assertTag(MainScreenTestTags.LIST_PANEL, true)
        assertTag(MainScreenTestTags.PLAYER_AREA, true)

        setWindowMode(WindowMode.FULLSCREEN)
        assertTag(MainScreenTestTags.LIST_PANEL, false)
        assertTag(MainScreenTestTags.TOOLBAR, false)
        assertTag(MainScreenTestTags.PLAYER_AREA, true)

        setWindowMode(WindowMode.NORMAL)
        assertTag(MainScreenTestTags.LIST_PANEL, true)
        assertTag(MainScreenTestTags.TOOLBAR, true)
        assertTag(MainScreenTestTags.PLAYER_AREA, true)
        assertSame("the same ComposeView", composeView, assertComposeContent(activity))
        assertNoNetwork()
    }

    companion object {
        val VIDEO_NAMES = listOf("Host Video 01", "Host Video 02", "Host Video 03")
    }
}

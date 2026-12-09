package io.github.toyota32k.boodroid.compose.main

import android.app.Application
import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.toyota32k.boodroid.R
import io.github.toyota32k.boodroid.compose.theme.BooTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * Functional tests of the Compose main screen ([MainScreen] = activity_main.xml + panel_video_list.xml +
 * list_item_video.xml): toolbar visibility rules, the action each control invokes, list selection / tapping /
 * scrolling, the player overlays and the landscape / portrait arrangement.
 *
 * The real composables are composed inside [BooTheme] in a plain AppCompatActivity with BaseTheme. Only the player
 * slot is a stand-in (a clickable box that counts the clicks reaching it): the VideoPlayerView is hosted by
 * MainActivity, which cannot be launched in a local test.
 *
 * There was no functional test of the legacy screen, so there are no View test methods to pair with
 * `<method>_compose` counterparts; the legacy / Compose pairs live in VisualBaselineTest.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = Application::class, qualifiers = MainScreenTest.PORTRAIT)
class MainScreenTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    /** Host of the Compose content. BaseTheme is pinned: BooTheme reads its colors from the Activity theme. */
    class HostActivity : AppCompatActivity() {
        override fun onCreate(savedInstanceState: Bundle?) {
            setTheme(R.style.BaseTheme)
            super.onCreate(savedInstanceState)
        }
    }

    /** Records every callback of [MainActions] and the clicks that reach the player slot. */
    private class Recorder {
        var selectOfflineVideo = 0
        var setupOfflineMode = 0
        var refresh = 0
        var hostSettings = 0
        var preferences = 0
        val videoClicks = mutableListOf<Int>()
        var playerClicks = 0

        val actions = MainActions(
            onSelectOfflineVideo = { selectOfflineVideo++ },
            onSetupOfflineMode = { setupOfflineMode++ },
            onRefresh = { refresh++ },
            onHostSettings = { hostSettings++ },
            onPreferences = { preferences++ },
            onVideoClick = { index -> videoClicks += index },
        )

        /** Exactly the given calls were made, and no other. */
        fun assertCalls(
            selectOfflineVideo: Int = 0,
            setupOfflineMode: Int = 0,
            refresh: Int = 0,
            hostSettings: Int = 0,
            preferences: Int = 0,
            videoClicks: List<Int> = emptyList(),
            playerClicks: Int = 0,
        ) {
            assertEquals("onSelectOfflineVideo", selectOfflineVideo, this.selectOfflineVideo)
            assertEquals("onSetupOfflineMode", setupOfflineMode, this.setupOfflineMode)
            assertEquals("onRefresh", refresh, this.refresh)
            assertEquals("onHostSettings", hostSettings, this.hostSettings)
            assertEquals("onPreferences", preferences, this.preferences)
            assertEquals("onVideoClick", videoClicks, this.videoClicks)
            assertEquals("clicks on the player", playerClicks, this.playerClicks)
        }
    }

    private val recorder = Recorder()
    private lateinit var activity: HostActivity

    /** Composes the real MainScreen; the returned state can be changed to drive recompositions. */
    private fun setScreen(initial: MainUiState): MutableState<MainUiState> {
        val state = mutableStateOf(initial)
        activity = Robolectric.buildActivity(HostActivity::class.java).setup().get()
        val composeView = ComposeView(activity).apply {
            setContent {
                BooTheme {
                    MainScreen(state = state.value, actions = recorder.actions, modifier = Modifier.fillMaxSize()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag(TEST_PLAYER)
                                .clickable { recorder.playerClicks++ }
                        )
                    }
                }
            }
        }
        activity.setContentView(composeView)
        composeRule.waitForIdle()
        assertTrue("ComposeView is attached", composeView.isAttachedToWindow)
        assertTrue("ComposeView is laid out", composeView.width > 0 && composeView.height > 0)
        return state
    }

    private fun MutableState<MainUiState>.update(change: MainUiState.() -> MainUiState) {
        value = value.change()
        composeRule.waitForIdle()
    }

    private fun uiState(
        isLandscape: Boolean = false,
        showListPanel: Boolean = true,
        offlineMode: Boolean = false,
        offlineModeAvailable: Boolean = true,
        showTitle: Boolean = false,
        title: String = "",
        privacyGuard: Boolean = false,
        videos: List<VideoRowUiState> = rows(3),
        currentVideoId: String? = null,
    ) = MainUiState(
        isLandscape = isLandscape,
        showListPanel = showListPanel,
        offlineMode = offlineMode,
        offlineModeAvailable = offlineModeAvailable,
        showTitle = showTitle,
        title = title,
        privacyGuard = privacyGuard,
        videos = videos,
        currentVideoId = currentVideoId,
    )

    private fun tag(tag: String): SemanticsNodeInteraction = composeRule.onNodeWithTag(tag)

    private fun row(index: Int): SemanticsNodeInteraction =
        composeRule.onNode(hasTestTag(MainScreenTestTags.VIDEO_ITEM) and hasText(rowName(index)))

    private fun rowCount(index: Int): Int =
        composeRule.onAllNodes(hasTestTag(MainScreenTestTags.VIDEO_ITEM) and hasText(rowName(index))).fetchSemanticsNodes().size

    private fun assertShown(vararg tags: String) = tags.forEach { tag(it).assertIsDisplayed() }

    private fun assertAbsent(vararg tags: String) = tags.forEach { tag(it).assertDoesNotExist() }

    private fun bounds(tag: String): DpRect = tag(tag).getUnclippedBoundsInRoot()

    private fun assertDp(message: String, expected: Dp, actual: Dp) {
        assertTrue("$message: expected $expected but was $actual", abs(expected.value - actual.value) < 0.5f)
    }

    /** The tagged toolbar buttons are 40dp x 40dp buttons with a click action, laid out left to right in this order. */
    private fun assertToolbarButtonsInOrder(vararg tags: String) {
        var previousRight = bounds(MainScreenTestTags.TITLE_BUTTON).right
        for (t in tags) {
            tag(t)
                .assertIsDisplayed()
                .assertHasClickAction()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
                .assertWidthIsEqualTo(40.dp)
                .assertHeightIsEqualTo(40.dp)
            val b = bounds(t)
            assertTrue("$t starts at or after the previous control ($previousRight) but was ${b.left}", b.left.value >= previousRight.value - 0.5f)
            previousRight = b.right
        }
        // the last button ends at the end of the toolbar
        assertDp("last button is at the end of the toolbar", bounds(MainScreenTestTags.TOOLBAR).right, previousRight)
    }

    // region toolbar: visibility

    @Test
    fun toolbar_online_showsOfflineRefreshHostSetting_andNoOnlineOrSelect() {
        setScreen(uiState(offlineMode = false, offlineModeAvailable = true))

        assertToolbarButtonsInOrder(
            MainScreenTestTags.OFFLINE_BUTTON,
            MainScreenTestTags.REFRESH_BUTTON,
            MainScreenTestTags.HOST_BUTTON,
            MainScreenTestTags.SETTING_BUTTON,
        )
        assertAbsent(MainScreenTestTags.ONLINE_BUTTON, MainScreenTestTags.SELECT_BUTTON)
        assertShown(MainScreenTestTags.TITLE_BUTTON)
    }

    @Test
    fun toolbar_online_offlineModeUnavailable_hidesOfflineButton() {
        setScreen(uiState(offlineMode = false, offlineModeAvailable = false))

        assertToolbarButtonsInOrder(
            MainScreenTestTags.REFRESH_BUTTON,
            MainScreenTestTags.HOST_BUTTON,
            MainScreenTestTags.SETTING_BUTTON,
        )
        assertAbsent(MainScreenTestTags.OFFLINE_BUTTON, MainScreenTestTags.ONLINE_BUTTON, MainScreenTestTags.SELECT_BUTTON)
        assertShown(MainScreenTestTags.TITLE_BUTTON)
    }

    @Test
    fun toolbar_offline_showsOnlineSelectHostSetting_andNoRefreshOrOffline() {
        val state = setScreen(uiState(offlineMode = true, offlineModeAvailable = true))

        assertToolbarButtonsInOrder(
            MainScreenTestTags.ONLINE_BUTTON,
            MainScreenTestTags.SELECT_BUTTON,
            MainScreenTestTags.HOST_BUTTON,
            MainScreenTestTags.SETTING_BUTTON,
        )
        assertAbsent(MainScreenTestTags.REFRESH_BUTTON, MainScreenTestTags.OFFLINE_BUTTON)
        assertShown(MainScreenTestTags.TITLE_BUTTON)

        // offlineModeAvailable is irrelevant while offline
        state.update { copy(offlineModeAvailable = false) }
        assertToolbarButtonsInOrder(
            MainScreenTestTags.ONLINE_BUTTON,
            MainScreenTestTags.SELECT_BUTTON,
            MainScreenTestTags.HOST_BUTTON,
            MainScreenTestTags.SETTING_BUTTON,
        )
        assertAbsent(MainScreenTestTags.REFRESH_BUTTON, MainScreenTestTags.OFFLINE_BUTTON)
    }

    @Test
    fun toolbar_followsStateChanges() {
        val state = setScreen(uiState(offlineMode = false, offlineModeAvailable = true))
        assertShown(MainScreenTestTags.OFFLINE_BUTTON, MainScreenTestTags.REFRESH_BUTTON)
        assertAbsent(MainScreenTestTags.ONLINE_BUTTON, MainScreenTestTags.SELECT_BUTTON)

        state.update { copy(offlineMode = true) }
        assertShown(MainScreenTestTags.ONLINE_BUTTON, MainScreenTestTags.SELECT_BUTTON, MainScreenTestTags.HOST_BUTTON, MainScreenTestTags.SETTING_BUTTON)
        assertAbsent(MainScreenTestTags.OFFLINE_BUTTON, MainScreenTestTags.REFRESH_BUTTON)

        state.update { copy(offlineMode = false, offlineModeAvailable = false) }
        assertShown(MainScreenTestTags.REFRESH_BUTTON, MainScreenTestTags.HOST_BUTTON, MainScreenTestTags.SETTING_BUTTON)
        assertAbsent(MainScreenTestTags.OFFLINE_BUTTON, MainScreenTestTags.ONLINE_BUTTON, MainScreenTestTags.SELECT_BUTTON)

        state.update { copy(offlineModeAvailable = true) }
        assertShown(MainScreenTestTags.OFFLINE_BUTTON, MainScreenTestTags.REFRESH_BUTTON)
        recorder.assertCalls() // showing / hiding buttons invokes nothing
    }

    @Test
    fun toolbarTitle_showsAppName_andIsNotClickable() {
        setScreen(uiState())
        val appName = activity.getString(R.string.app_name)
        assertTrue("app name is not blank", appName.isNotBlank())

        tag(MainScreenTestTags.TITLE_BUTTON).assertIsDisplayed().assertHasNoClickAction()
        composeRule.onNodeWithText(appName).assertIsDisplayed().assertHasNoClickAction()
        val title = bounds(MainScreenTestTags.TITLE_BUTTON)
        val text = composeRule.onNodeWithText(appName).getUnclippedBoundsInRoot()
        assertTrue("the app name is inside the title", text.left.value >= title.left.value && text.right.value <= title.right.value)

        tag(MainScreenTestTags.TITLE_BUTTON).performTouchInput { click() }
        composeRule.waitForIdle()
        recorder.assertCalls()
    }

    // endregion

    // region toolbar: actions

    @Test
    fun refreshButton_invokesOnRefresh_oncePerClick() {
        setScreen(uiState(offlineMode = false))
        tag(MainScreenTestTags.REFRESH_BUTTON).performClick()
        composeRule.waitForIdle()
        recorder.assertCalls(refresh = 1)
        tag(MainScreenTestTags.REFRESH_BUTTON).performClick()
        composeRule.waitForIdle()
        recorder.assertCalls(refresh = 2)
    }

    @Test
    fun offlineButton_invokesOnSetupOfflineMode_oncePerClick() {
        setScreen(uiState(offlineMode = false, offlineModeAvailable = true))
        tag(MainScreenTestTags.OFFLINE_BUTTON).performClick()
        composeRule.waitForIdle()
        recorder.assertCalls(setupOfflineMode = 1)
        tag(MainScreenTestTags.OFFLINE_BUTTON).performClick()
        composeRule.waitForIdle()
        recorder.assertCalls(setupOfflineMode = 2)
    }

    @Test
    fun onlineButton_invokesOnSetupOfflineMode_oncePerClick() {
        setScreen(uiState(offlineMode = true))
        tag(MainScreenTestTags.ONLINE_BUTTON).performClick()
        composeRule.waitForIdle()
        recorder.assertCalls(setupOfflineMode = 1)
        tag(MainScreenTestTags.ONLINE_BUTTON).performClick()
        composeRule.waitForIdle()
        recorder.assertCalls(setupOfflineMode = 2)
    }

    @Test
    fun selectButton_invokesOnSelectOfflineVideo_oncePerClick() {
        setScreen(uiState(offlineMode = true))
        tag(MainScreenTestTags.SELECT_BUTTON).performClick()
        composeRule.waitForIdle()
        recorder.assertCalls(selectOfflineVideo = 1)
        tag(MainScreenTestTags.SELECT_BUTTON).performClick()
        composeRule.waitForIdle()
        recorder.assertCalls(selectOfflineVideo = 2)
    }

    @Test
    fun hostButton_invokesOnHostSettings_oncePerClick_inBothModes() {
        val state = setScreen(uiState(offlineMode = false))
        tag(MainScreenTestTags.HOST_BUTTON).performClick()
        composeRule.waitForIdle()
        recorder.assertCalls(hostSettings = 1)

        state.update { copy(offlineMode = true) }
        tag(MainScreenTestTags.HOST_BUTTON).performClick()
        composeRule.waitForIdle()
        recorder.assertCalls(hostSettings = 2)
    }

    @Test
    fun settingButton_invokesOnPreferences_oncePerClick_inBothModes() {
        val state = setScreen(uiState(offlineMode = false))
        tag(MainScreenTestTags.SETTING_BUTTON).performClick()
        composeRule.waitForIdle()
        recorder.assertCalls(preferences = 1)

        state.update { copy(offlineMode = true) }
        tag(MainScreenTestTags.SETTING_BUTTON).performClick()
        composeRule.waitForIdle()
        recorder.assertCalls(preferences = 2)
    }

    // endregion

    // region video list

    @Test
    fun videoList_showsEveryRowNameInOrder() {
        setScreen(uiState(videos = rows(3)))

        tag(MainScreenTestTags.VIDEO_LIST).assertIsDisplayed()
        val items = composeRule.onAllNodesWithTag(MainScreenTestTags.VIDEO_ITEM)
        assertEquals(3, items.fetchSemanticsNodes().size)
        for (i in 0 until 3) {
            items[i].assertIsDisplayed().assertTextEquals(rowName(i)).assertHasClickAction()
        }
        val tops = (0 until 3).map { row(it).getUnclippedBoundsInRoot().top.value }
        assertEquals("rows are stacked top to bottom", tops.sorted(), tops)
        assertTrue("rows do not overlap", tops.zipWithNext().all { it.second > it.first })
    }

    @Test
    fun videoList_emptyList_showsNoRows() {
        val state = setScreen(uiState(videos = emptyList()))
        tag(MainScreenTestTags.VIDEO_LIST).assertIsDisplayed()
        assertEquals(0, composeRule.onAllNodesWithTag(MainScreenTestTags.VIDEO_ITEM).fetchSemanticsNodes().size)

        // the list is refilled (refresh)
        state.update { copy(videos = rows(2)) }
        assertEquals(2, composeRule.onAllNodesWithTag(MainScreenTestTags.VIDEO_ITEM).fetchSemanticsNodes().size)
        row(0).assertIsDisplayed()
        row(1).assertIsDisplayed()
    }

    @Test
    fun videoList_selectsOnlyTheRowOfTheCurrentVideo() {
        val state = setScreen(uiState(videos = rows(3), currentVideoId = rowId(1)))
        row(0).assertIsNotSelected()
        row(1).assertIsSelected()
        row(2).assertIsNotSelected()

        state.update { copy(currentVideoId = rowId(2)) }
        row(0).assertIsNotSelected()
        row(1).assertIsNotSelected()
        row(2).assertIsSelected()

        state.update { copy(currentVideoId = null) }
        for (i in 0 until 3) row(i).assertIsNotSelected()

        state.update { copy(currentVideoId = "no-such-id") }
        for (i in 0 until 3) row(i).assertIsNotSelected()
        recorder.assertCalls()
    }

    @Test
    fun videoList_rowsSharingTheCurrentId_areAllSelected() {
        // Ids come from the server and are not guaranteed to be unique; the keys are index-qualified.
        val videos = listOf(
            VideoRowUiState(key = "0:dup", id = "dup", name = rowName(0)),
            VideoRowUiState(key = "1:other", id = "other", name = rowName(1)),
            VideoRowUiState(key = "2:dup", id = "dup", name = rowName(2)),
        )
        setScreen(uiState(videos = videos, currentVideoId = "dup"))

        row(0).assertIsDisplayed().assertIsSelected()
        row(1).assertIsDisplayed().assertIsNotSelected()
        row(2).assertIsDisplayed().assertIsSelected()

        row(2).performClick()
        composeRule.waitForIdle()
        recorder.assertCalls(videoClicks = listOf(2))
    }

    @Test
    fun videoRowClick_reportsTheIndexOfTheRow() {
        setScreen(uiState(videos = rows(3), currentVideoId = rowId(1)))

        row(2).performClick()
        composeRule.waitForIdle()
        recorder.assertCalls(videoClicks = listOf(2))

        row(0).performClick()
        composeRule.waitForIdle()
        recorder.assertCalls(videoClicks = listOf(2, 0))

        // the selected (current) row is reported like any other; the host decides what a tap on it means
        row(1).performClick()
        composeRule.waitForIdle()
        recorder.assertCalls(videoClicks = listOf(2, 0, 1))
    }

    @Test
    fun videoRowClick_afterScrolling_reportsTheIndexInTheList() {
        setScreen(uiState(videos = rows(MANY), currentVideoId = null))
        row(0).assertIsDisplayed()
        assertEquals("row 15 is not composed before scrolling", 0, rowCount(15))

        tag(MainScreenTestTags.VIDEO_LIST).performScrollToIndex(15)
        composeRule.waitForIdle()
        row(15).assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        recorder.assertCalls(videoClicks = listOf(15))
    }

    /** The row is selected and completely inside the viewport of the list. */
    private fun assertCurrentRowFullyVisible(index: Int) {
        printListDiagnostics("current=$index")
        row(index).assertIsDisplayed().assertIsSelected()
        val list = bounds(MainScreenTestTags.VIDEO_LIST)
        val shown = row(index).getUnclippedBoundsInRoot()
        assertTrue(
            "row $index ($shown) is fully inside the list ($list)",
            shown.top.value >= list.top.value - 0.5f && shown.bottom.value <= list.bottom.value + 0.5f
        )
    }

    /** Printed to the test output only; no assertion depends on it. */
    private fun printListDiagnostics(label: String) {
        val rows = composeRule.onAllNodesWithTag(MainScreenTestTags.VIDEO_ITEM).fetchSemanticsNodes()
            .joinToString { "${it.config.getOrNull(SemanticsProperties.Text)}@y=${it.positionInRoot.y}..${it.positionInRoot.y + it.size.height}" }
        println("LIST_INFO $label list=${tag(MainScreenTestTags.VIDEO_LIST).fetchSemanticsNode().boundsInRoot} composedRows(px)=$rows")
    }

    @Test
    fun videoList_currentRowBelowTheViewport_isScrolledToTheBottomEdge() {
        val state = setScreen(uiState(videos = rows(MANY), currentVideoId = null))
        row(0).assertIsDisplayed()
        assertEquals("row 10 is not composed before the change", 0, rowCount(10))

        // next / previous / a remote action changes the current video to a row in the middle of the list
        state.update { copy(currentVideoId = rowId(10)) }
        assertCurrentRowFullyVisible(10)
        assertEquals("the first row was scrolled out", 0, rowCount(0))
        // like RecyclerView.scrollToPosition: only as far as needed, so the row ends at the bottom edge
        // (the 1dp divider below the text belongs to the row)
        val list = bounds(MainScreenTestTags.VIDEO_LIST)
        val shown = row(10).getUnclippedBoundsInRoot()
        assertTrue("row 10 ($shown) ends at the bottom of the list ($list)", abs(list.bottom.value - shown.bottom.value) <= 1.5f)
        row(9).assertIsDisplayed().assertIsNotSelected()
        recorder.assertCalls()
    }

    @Test
    fun videoList_currentRowBelowTheViewport_isShownOnFirstComposition() {
        // the content is re-created with a current video (orientation change)
        setScreen(uiState(videos = rows(MANY), currentVideoId = rowId(10)))

        assertCurrentRowFullyVisible(10)
        assertEquals("the first row was scrolled out", 0, rowCount(0))
    }

    @Test
    fun videoList_currentRowNearTheEndOfTheList_isScrolledIntoView() {
        val state = setScreen(uiState(videos = rows(MANY), currentVideoId = null))
        row(0).assertIsDisplayed()

        // a row within the last screenful of the list
        state.update { copy(currentVideoId = rowId(17)) }
        assertCurrentRowFullyVisible(17)
        assertEquals("the first row was scrolled out", 0, rowCount(0))
    }

    @Test
    fun videoList_lastRowAsCurrent_isShownOnFirstComposition() {
        setScreen(uiState(videos = rows(MANY), currentVideoId = rowId(MANY - 1)))

        assertCurrentRowFullyVisible(MANY - 1)
        assertEquals("the first row was scrolled out", 0, rowCount(0))
    }

    @Test
    fun videoList_currentRowAboveTheViewport_isScrolledToTheTopEdge() {
        val state = setScreen(uiState(videos = rows(MANY), currentVideoId = null))
        tag(MainScreenTestTags.VIDEO_LIST).performScrollToIndex(12)
        composeRule.waitForIdle()
        assertEquals("row 3 was scrolled out", 0, rowCount(3))

        state.update { copy(currentVideoId = rowId(3)) }
        assertCurrentRowFullyVisible(3)
        assertDp("row 3 is at the top of the list", bounds(MainScreenTestTags.VIDEO_LIST).top, row(3).getUnclippedBoundsInRoot().top)
        row(4).assertIsDisplayed().assertIsNotSelected()
        recorder.assertCalls()
    }

    @Test
    fun videoList_currentRowAlreadyVisible_doesNotScroll() {
        val state = setScreen(uiState(videos = rows(MANY), currentVideoId = rowId(0)))
        assertCurrentRowFullyVisible(0)
        val before = row(0).getUnclippedBoundsInRoot().top
        assertDp("row 0 is at the top of the list", bounds(MainScreenTestTags.VIDEO_LIST).top, before)

        // the state right after tapping a visible row
        state.update { copy(currentVideoId = rowId(2)) }
        assertCurrentRowFullyVisible(2)
        row(0).assertIsDisplayed().assertIsNotSelected()
        assertDp("the list did not scroll", before, row(0).getUnclippedBoundsInRoot().top)
        recorder.assertCalls()
    }

    // endregion

    // region player overlays

    @Test
    fun titleOverlay_isShownOnlyWhenShowTitle_withTheTitleText() {
        val state = setScreen(uiState(showTitle = false, title = TITLE))
        assertAbsent(MainScreenTestTags.TITLE_TEXT)

        state.update { copy(showTitle = true) }
        tag(MainScreenTestTags.TITLE_TEXT).assertIsDisplayed().assertTextEquals(TITLE).assertHasNoClickAction()
        // top end corner of the player
        val player = bounds(MainScreenTestTags.PLAYER_AREA)
        val title = bounds(MainScreenTestTags.TITLE_TEXT)
        assertDp("title is at the top of the player", player.top, title.top)
        assertDp("title is at the end of the player", player.right, title.right)

        state.update { copy(title = "Another one") }
        tag(MainScreenTestTags.TITLE_TEXT).assertIsDisplayed().assertTextEquals("Another one")

        state.update { copy(showTitle = false) }
        assertAbsent(MainScreenTestTags.TITLE_TEXT)
    }

    @Test
    fun titleOverlay_isShownEvenWhenTheTitleIsEmpty() {
        setScreen(uiState(showTitle = true, title = ""))

        tag(MainScreenTestTags.TITLE_TEXT).assertIsDisplayed().assertTextEquals("")
        val title = bounds(MainScreenTestTags.TITLE_TEXT)
        // 4dp padding on each side keeps a small box
        assertTrue("the empty title keeps its padding box", (title.right - title.left).value >= 7.5f && (title.bottom - title.top).value >= 7.5f)
    }

    @Test
    fun titleOverlay_doesNotBlockThePlayer() {
        setScreen(uiState(showTitle = true, title = TITLE))

        tag(MainScreenTestTags.TITLE_TEXT).performTouchInput { click() }
        composeRule.waitForIdle()
        recorder.assertCalls(playerClicks = 1)
    }

    @Test
    fun privacyGuard_isShownOnlyWhenRequested_andCoversThePlayer() {
        val state = setScreen(uiState(privacyGuard = false))
        assertAbsent(MainScreenTestTags.PRIVACY_GUARD)
        assertShown(MainScreenTestTags.PLAYER_AREA, TEST_PLAYER)

        state.update { copy(privacyGuard = true) }
        tag(MainScreenTestTags.PRIVACY_GUARD).assertIsDisplayed().assertHasNoClickAction()
        val player = bounds(MainScreenTestTags.PLAYER_AREA)
        val guard = bounds(MainScreenTestTags.PRIVACY_GUARD)
        assertDp("guard left", player.left, guard.left)
        assertDp("guard top", player.top, guard.top)
        assertDp("guard right", player.right, guard.right)
        assertDp("guard bottom", player.bottom, guard.bottom)
        // the list panel is not affected
        assertShown(MainScreenTestTags.LIST_PANEL, MainScreenTestTags.TOOLBAR, MainScreenTestTags.VIDEO_LIST)

        state.update { copy(privacyGuard = false) }
        assertAbsent(MainScreenTestTags.PRIVACY_GUARD)
    }

    @Test
    fun privacyGuard_letsTouchesReachThePlayer() {
        val state = setScreen(uiState(privacyGuard = true))

        tag(MainScreenTestTags.PRIVACY_GUARD).assertIsDisplayed().performTouchInput { click() }
        composeRule.waitForIdle()
        recorder.assertCalls(playerClicks = 1)

        // same as without the guard
        state.update { copy(privacyGuard = false) }
        tag(TEST_PLAYER).performTouchInput { click() }
        composeRule.waitForIdle()
        recorder.assertCalls(playerClicks = 2)
    }

    // endregion

    // region list panel visibility (fullscreen / picture-in-picture)

    @Test
    fun listPanel_hidden_leavesOnlyThePlayer_portrait() {
        val state = setScreen(uiState(isLandscape = false, showListPanel = false, showTitle = true, title = TITLE, privacyGuard = true))
        assertPanelAbsentAndPlayerFillsTheScreen()
        // the overlays keep their own rules without the panel
        tag(MainScreenTestTags.TITLE_TEXT).assertTextEquals(TITLE)
        assertShown(MainScreenTestTags.PRIVACY_GUARD)

        state.update { copy(showListPanel = true, privacyGuard = false) }
        assertShown(MainScreenTestTags.LIST_PANEL, MainScreenTestTags.TOOLBAR, MainScreenTestTags.VIDEO_LIST, MainScreenTestTags.PLAYER_AREA)
        tag(MainScreenTestTags.LIST_PANEL).assertHeightIsEqualTo(240.dp)
        row(0).assertIsDisplayed()

        state.update { copy(showListPanel = false) }
        assertPanelAbsentAndPlayerFillsTheScreen()
        recorder.assertCalls()
    }

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun listPanel_hidden_leavesOnlyThePlayer_landscape() {
        val state = setScreen(uiState(isLandscape = true, showListPanel = false))
        assertPanelAbsentAndPlayerFillsTheScreen()

        state.update { copy(showListPanel = true) }
        assertShown(MainScreenTestTags.LIST_PANEL, MainScreenTestTags.PLAYER_AREA)
        tag(MainScreenTestTags.LIST_PANEL).assertWidthIsEqualTo(300.dp)

        state.update { copy(showListPanel = false) }
        assertPanelAbsentAndPlayerFillsTheScreen()
    }

    private fun assertPanelAbsentAndPlayerFillsTheScreen() {
        assertAbsent(
            MainScreenTestTags.LIST_PANEL,
            MainScreenTestTags.TOOLBAR,
            MainScreenTestTags.TITLE_BUTTON,
            MainScreenTestTags.ONLINE_BUTTON,
            MainScreenTestTags.OFFLINE_BUTTON,
            MainScreenTestTags.SELECT_BUTTON,
            MainScreenTestTags.REFRESH_BUTTON,
            MainScreenTestTags.HOST_BUTTON,
            MainScreenTestTags.SETTING_BUTTON,
            MainScreenTestTags.VIDEO_LIST,
            MainScreenTestTags.VIDEO_ITEM,
        )
        assertShown(MainScreenTestTags.PLAYER_AREA, TEST_PLAYER)
        val root = composeRule.onRoot().getUnclippedBoundsInRoot()
        val player = bounds(MainScreenTestTags.PLAYER_AREA)
        assertDp("player left", root.left, player.left)
        assertDp("player top", root.top, player.top)
        assertDp("player right", root.right, player.right)
        assertDp("player bottom", root.bottom, player.bottom)
    }

    // endregion

    // region arrangement

    @Test
    @Config(qualifiers = LANDSCAPE)
    fun landscape_panelIs300dpWideAtTheStart_playerTakesTheRest() {
        setScreen(uiState(isLandscape = true))

        val root = composeRule.onRoot().getUnclippedBoundsInRoot()
        val panel = bounds(MainScreenTestTags.LIST_PANEL)
        val player = bounds(MainScreenTestTags.PLAYER_AREA)
        assertTrue("the screen is wider than the panel", (root.right - root.left).value > 300f)

        tag(MainScreenTestTags.LIST_PANEL).assertIsDisplayed().assertWidthIsEqualTo(300.dp)
        assertDp("panel left", root.left, panel.left)
        assertDp("panel top", root.top, panel.top)
        assertDp("panel is as high as the screen", root.bottom, panel.bottom)

        tag(MainScreenTestTags.PLAYER_AREA).assertIsDisplayed()
        assertDp("player starts where the panel ends", panel.right, player.left)
        assertDp("player top", root.top, player.top)
        assertDp("player reaches the end", root.right, player.right)
        assertDp("player is as high as the screen", root.bottom, player.bottom)

        // the stand-in player fills the player area
        val slot = bounds(TEST_PLAYER)
        assertDp("slot left", player.left, slot.left)
        assertDp("slot top", player.top, slot.top)
        assertDp("slot right", player.right, slot.right)
        assertDp("slot bottom", player.bottom, slot.bottom)

        assertPanelContent(panel)
    }

    @Test
    fun portrait_panelIs240dpHighAtTheTop_playerTakesTheRest() {
        setScreen(uiState(isLandscape = false))

        val root = composeRule.onRoot().getUnclippedBoundsInRoot()
        val panel = bounds(MainScreenTestTags.LIST_PANEL)
        val player = bounds(MainScreenTestTags.PLAYER_AREA)
        assertTrue("the screen is higher than the panel", (root.bottom - root.top).value > 240f)

        tag(MainScreenTestTags.LIST_PANEL).assertIsDisplayed().assertHeightIsEqualTo(240.dp)
        assertDp("panel left", root.left, panel.left)
        assertDp("panel top", root.top, panel.top)
        assertDp("panel is as wide as the screen", root.right, panel.right)

        tag(MainScreenTestTags.PLAYER_AREA).assertIsDisplayed()
        assertDp("player starts below the panel", panel.bottom, player.top)
        assertDp("player left", root.left, player.left)
        assertDp("player is as wide as the screen", root.right, player.right)
        assertDp("player reaches the bottom", root.bottom, player.bottom)

        val slot = bounds(TEST_PLAYER)
        assertDp("slot left", player.left, slot.left)
        assertDp("slot top", player.top, slot.top)
        assertDp("slot right", player.right, slot.right)
        assertDp("slot bottom", player.bottom, slot.bottom)

        assertPanelContent(panel)
    }

    /** Toolbar across the top of the panel, the list below it with 1dp of the panel showing at start / end / bottom. */
    private fun assertPanelContent(panel: DpRect) {
        val toolbar = bounds(MainScreenTestTags.TOOLBAR)
        val list = bounds(MainScreenTestTags.VIDEO_LIST)
        assertDp("toolbar left", panel.left, toolbar.left)
        assertDp("toolbar top", panel.top, toolbar.top)
        assertDp("toolbar right", panel.right, toolbar.right)
        assertDp("list starts below the toolbar", toolbar.bottom, list.top)
        assertDp("list start margin", panel.left + 1.dp, list.left)
        assertDp("list end margin", panel.right - 1.dp, list.right)
        assertDp("list bottom margin", panel.bottom - 1.dp, list.bottom)
    }

    // endregion

    companion object {
        // Same device as VisualBaselineTest: 360 x 780 dp, xxhdpi.
        const val PORTRAIT = "w360dp-h780dp-port-notnight-xxhdpi"
        const val LANDSCAPE = "w780dp-h360dp-land-notnight-xxhdpi"

        /** Tag of the stand-in player in the player slot. */
        const val TEST_PLAYER = "test_player"
        const val TITLE = "Sample Video 03 - Second Chapter"

        /** More rows than fit into the panel in either orientation. */
        const val MANY = 20

        fun rowId(index: Int): String = "video-$index"

        // zero padded so that no name is a substring of another one (hasText matches exactly anyway)
        fun rowName(index: Int): String = "Sample Video %02d".format(index + 1)

        fun rows(count: Int): List<VideoRowUiState> =
            (0 until count).map { VideoRowUiState(key = "$it:${rowId(it)}", id = rowId(it), name = rowName(it)) }
    }
}

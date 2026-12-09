package io.github.toyota32k.boodroid.compose.main

import androidx.compose.runtime.Immutable

/**
 * State of the main screen (activity_main.xml + panel_video_list.xml).
 */
@Immutable
data class MainUiState(
    /** true: list panel (300dp wide) left of the player. false: list panel (240dp high) above the player. */
    val isLandscape: Boolean,
    /** false in fullscreen and picture-in-picture: only the player is shown. */
    val showListPanel: Boolean,
    val offlineMode: Boolean,
    /** The server allows offline mode (it does not require authentication). */
    val offlineModeAvailable: Boolean,
    /** Show the title overlay on the player; it is shown even when [title] is empty. */
    val showTitle: Boolean,
    val title: String,
    /** Cover the player (server requires authentication and the user is not authenticated). */
    val privacyGuard: Boolean,
    val videos: List<VideoRowUiState>,
    /** Id of the current media source; rows with this id are highlighted. */
    val currentVideoId: String?,
)

/**
 * One row of the video list.
 *
 * @param key  unique within the list (index-qualified: server ids are not guaranteed to be unique)
 * @param id   id of the media source
 * @param name displayed text
 */
@Immutable
data class VideoRowUiState(val key: String, val id: String, val name: String)

/**
 * User actions of the main screen.
 */
@Immutable
data class MainActions(
    /** select_button (offline mode only) */
    val onSelectOfflineVideo: () -> Unit,
    /** online_button and offline_button */
    val onSetupOfflineMode: () -> Unit,
    /** refresh_button (online mode only) */
    val onRefresh: () -> Unit,
    /** host_button */
    val onHostSettings: () -> Unit,
    /** setting_button */
    val onPreferences: () -> Unit,
    /** A row of the video list was tapped. */
    val onVideoClick: (index: Int) -> Unit,
)

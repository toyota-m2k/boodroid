package io.github.toyota32k.boodroid.compose.main

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Window-level state of the main screen that is owned by the host (MainActivity) rather than by a ViewModel.
 *
 * The host changes the list panel visibility imperatively from its window mode handling (normal / fullscreen /
 * picture-in-picture). It is plain snapshot state written by the host, so it does not depend on lifecycle-aware
 * collection (which is unreliable around picture-in-picture in MainActivity).
 */
@Stable
class MainScreenHostState {
    /** The list panel is shown (false in fullscreen and picture-in-picture). */
    var showListPanel: Boolean by mutableStateOf(true)

    /** true while the host content is the Compose tree; false while it is the legacy XML layout. */
    var composeActive: Boolean = false
}

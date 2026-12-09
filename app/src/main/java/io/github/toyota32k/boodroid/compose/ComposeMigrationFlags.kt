package io.github.toyota32k.boodroid.compose

import java.util.concurrent.atomic.AtomicBoolean

/**
 * Local feature flags for the XML -> Compose migration (the project has no flag framework).
 */
object ComposeMigrationFlags {
    /**
     * true: MainActivity renders its content with Compose (MainScreen).
     * false (default): MainActivity inflates the legacy activity_main.xml.
     *
     * Read once per MainActivity.initViews() call, i.e. on creation and on every orientation change.
     */
    val mainActivityCompose = AtomicBoolean(true)
}

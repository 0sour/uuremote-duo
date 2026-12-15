package com.sour.duoremote.ui

/**
 * Top-level page ownership for the home stage. Login and key setup are separate stages.
 *
 * A live session is not a route: [Home] with a non-null video track renders the streaming
 * surface. [Files] is opened from the in-stream local menu; its top pane becomes a read-only
 * transfer summary.
 */
sealed interface AppRoute {
    data object Home : AppRoute
    data object Settings : AppRoute
    data object Account : AppRoute
    data object Files : AppRoute

    /** Account-level device management: rename, reboot, or unbind. */
    data object Devices : AppRoute
}

// SPDX-License-Identifier: GPL-3.0-only
package com.sour.duoremote.ui.screens.keysetup

import androidx.compose.runtime.Composable

/**
 * Single-screen first-use path. It reuses the same controller, in-app APK browser and page
 * transitions as the dual-screen panes so no SAF picker or duplicate import logic remains.
 */
@Composable
fun KeySetupScreen(
    controller: KeySetupController,
) {
    KeySetupBottomPane(controller = controller)
}

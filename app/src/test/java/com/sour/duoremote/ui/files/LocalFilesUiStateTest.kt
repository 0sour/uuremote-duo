package com.sour.duoremote.ui.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalFilesUiStateTest {

    private fun location(label: String) = LocalLocation(
        volumeId = "vol:C:",
        label = label,
        path = "C:\\$label",
    )

    private fun entry(name: String, directory: Boolean = false) = LocalEntry(
        name = name,
        isDirectory = directory,
        size = if (directory) -1L else 42L,
        modifiedTime = 100L,
        path = "C:\\$name",
    )

    @Test
    fun openResetsNavigationAndMode() {
        val state = LocalFilesUiState()
        state.open(LocalPickerMode.UPLOAD)

        assertTrue(state.visible)
        assertEquals(LocalPickerMode.UPLOAD, state.mode)
        assertTrue(state.stack.isEmpty())
        assertFalse(state.permissionPrompt)
        assertEquals(0, state.index)
    }

    @Test
    fun pushPopAndSelectionUseOneStack() {
        val state = LocalFilesUiState()
        state.open(LocalPickerMode.UPLOAD)
        val root = location("root")
        val child = location("child")
        state.beginAt(root)
        val rootToken = state.loadToken
        state.loaded(rootToken, root, listOf(entry("a.txt"), entry("folder", true)))

        state.select(1)
        assertEquals("folder", state.selected?.name)

        state.push(child)
        assertTrue(state.loading)
        assertEquals(2, state.stack.size)
        assertEquals(child, state.current)

        val back = state.pop()
        assertEquals(root, back)
        assertEquals(1, state.stack.size)
        assertEquals(root, state.current)
        assertTrue(state.loading)
    }

    @Test
    fun popSelectsTheFolderWeLeftOnceParentLoads() {
        val state = LocalFilesUiState()
        state.open(LocalPickerMode.UPLOAD)
        val root = location("root")
        state.beginAt(root)
        state.loaded(state.loadToken, root, listOf(entry("root-folder", true)))
        val child = LocalLocation(
            volumeId = root.volumeId,
            label = "folder",
            path = "C:\\root\\folder",
        )
        state.push(child)
        state.loaded(state.loadToken, child, listOf(entry("inside.txt")))

        assertEquals(root, state.pop())
        state.loaded(
            state.loadToken,
            root,
            listOf(entry("a.txt"), entry("folder", true), entry("z.txt")),
        )
        assertEquals(1, state.index)
        assertEquals("folder", state.selected?.name)
    }

    @Test
    fun staleListingCannotReplaceNewerNavigation() {
        val state = LocalFilesUiState()
        state.open(LocalPickerMode.DOWNLOAD)
        val root = location("root")
        val child = location("child")
        state.beginAt(root)
        val rootToken = state.loadToken
        state.push(child)
        val childToken = state.loadToken

        state.loaded(rootToken, root, listOf(entry("old.txt")))
        assertTrue(state.entries.isEmpty())
        assertTrue(state.loading)

        state.loaded(childToken, child, listOf(entry("new.txt")))
        assertEquals(listOf("new.txt"), state.entries.map { it.name })
        assertFalse(state.loading)
    }

    @Test
    fun permissionPromptKeepsModeAndClearsStack() {
        val state = LocalFilesUiState()
        state.open(LocalPickerMode.DOWNLOAD)
        state.showPermissionPrompt("not granted")

        assertTrue(state.permissionPrompt)
        assertTrue(state.stack.isEmpty())
        assertEquals(LocalPickerMode.DOWNLOAD, state.mode)
        assertEquals("not granted", state.error)

        state.beginAt(location("storage"))
        assertFalse(state.permissionPrompt)
        assertEquals(LocalPickerMode.DOWNLOAD, state.mode)
    }

    @Test
    fun closeClearsPickerState() {
        val state = LocalFilesUiState()
        state.open(LocalPickerMode.UPLOAD)
        state.beginAt(location("root"))
        state.close()

        assertFalse(state.visible)
        assertTrue(state.stack.isEmpty())
        assertTrue(state.entries.isEmpty())
        assertNull(state.current)
    }
}

package com.sour.duoremote.ui.files

import com.sour.duoremote.protocol.file.FileEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FilesUiStateTest {

    private fun file(name: String, path: String = "C:\\$name") =
        FileEntry(4, name, 10, 0, path)

    private fun folder(name: String) = FileEntry(0, name, 0, 0, "C:\\$name")

    @Test
    fun remotePicksToggleByStablePathAndIncludeFolders() {
        val state = FilesUiState()
        val a = file("a.txt")
        state.toggleRemotePick(a, "C:\\")
        state.toggleRemotePick(folder("folder"), "C:\\")
        state.beginDownloadPending()
        assertEquals(setOf("a.txt", "folder"), state.pendingTransfer?.items?.map { it.name }?.toSet())
        assertEquals(false, state.pendingTransfer?.upload)

        state.toggleRemotePick(a, "C:\\")
        assertEquals(listOf("folder"), state.remotePicks.map { it.name })
    }

    @Test
    fun localPicksToggleAndBuildUploadTransfer() {
        val state = FilesUiState()
        val entry = LocalEntry("a.txt", false, 4, 0, "/sdcard/a.txt")
        state.toggleLocalPick(entry)
        state.beginUploadPending()
        assertEquals(true, state.pendingTransfer?.upload)
        assertEquals(listOf("a.txt"), state.pendingTransfer?.items?.map { it.name })
    }

    @Test
    fun resetClearsFlowState() {
        val state = FilesUiState()
        state.toggleRemotePick(file("a.txt"), "C:\\")
        state.screen = FilesScreenPage.QUEUE
        state.notice = "ok"
        state.reset()
        assertTrue(state.remotePicks.isEmpty())
        assertEquals(FilesScreenPage.HOME, state.screen)
        assertNull(state.notice)
    }

    @Test
    fun backSelectionWaitsForParentListAndSelectsChild() {
        val state = FilesUiState()
        state.rememberBackSelection("C:\\", "Beta")
        state.applyPendingBackSelection("C:\\", emptyList(), loading = true)
        assertEquals(0, state.index)

        val parentEntries = listOf(folder("Alpha"), folder("Beta"), file("c.txt"))
        state.applyPendingBackSelection("C:\\", parentEntries, loading = false)
        assertEquals(1, state.index)
        assertEquals(1, state.consumeRestoreFocus())

        // Pending selection is consumed once applied.
        state.applyPendingBackSelection("C:\\", parentEntries, loading = false)
        assertEquals(1, state.index)
    }

    @Test
    fun backSelectionFallsBackToFirstRowWhenChildIsMissing() {
        val state = FilesUiState()
        state.index = 3
        state.rememberBackSelection("C:\\", "Gone")
        state.applyPendingBackSelection("C:\\", listOf(folder("Alpha")), loading = false)
        assertEquals(3, state.index)

        state.index = 0
        state.rememberBackSelection("C:\\", "Gone")
        state.applyPendingBackSelection("C:\\", listOf(folder("Alpha")), loading = false)
        assertEquals(0, state.index)
    }

    @Test
    fun pathEditorTracksDraftAndCloses() {
        val state = FilesUiState()
        state.openPathEditor("C:\\Users")
        assertTrue(state.pathEditorOpen)
        assertEquals("C:\\Users", state.pathDraft.text)
        state.closePathEditor()
        assertEquals(false, state.pathEditorOpen)
    }
}

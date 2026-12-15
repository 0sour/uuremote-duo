package com.sour.duoremote.session

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TransferQueueTest {

    @Test
    fun targetPathsJoinLocalAndRemoteDirectories() {
        val download = TransferTask(
            direction = TransferDirection.DOWNLOAD,
            itemType = TransferItemType.FILE,
            name = "report.pdf",
            sourcePath = "C:\\Users\\Public\\report.pdf",
            destinationDir = "/storage/emulated/0/Download",
        )
        assertEquals("/storage/emulated/0/Download/report.pdf", download.targetPath)
        assertEquals("/report.pdf", joinLocalTransferPath("", "report.pdf"))
        assertEquals("/a/b.txt", joinLocalTransferPath("/a/", "b.txt"))

        val upload = TransferTask(
            direction = TransferDirection.UPLOAD,
            itemType = TransferItemType.FOLDER,
            name = "spec",
            sourcePath = "/storage/emulated/0/Documents/spec",
            destinationDir = "C:\\Users\\Public",
        )
        assertEquals("C:\\Users\\Public\\spec", upload.targetPath)
        assertEquals("C:\\spec", joinRemoteTransferPath("C:\\", "spec"))
        assertEquals("/srv/share/spec", joinRemoteTransferPath("/srv/share/", "spec"))
        assertEquals("spec", joinRemoteTransferPath("", "spec"))
        assertEquals("C:\\Users\\Public\\spec\\sub\\deep", joinRemoteTransferPath("C:\\Users\\Public\\spec", "sub/deep"))
        assertEquals("/srv/share/sub/deep", joinRemoteTransferPath("/srv/share", "sub\\deep"))
    }

    @Test
    fun historyItemRoundTripsThroughJson() {
        val item = TransferHistoryItem(
            id = 42L,
            direction = TransferDirection.DOWNLOAD,
            itemType = TransferItemType.FILE,
            name = "report.pdf",
            sourcePath = "C:\\Users\\Public\\report.pdf",
            destinationDir = "/storage/emulated/0/Download",
            size = 4_800_000L,
            status = TransferHistoryStatus.COMPLETED,
            message = null,
            timestamp = 1_700_000_000_000L,
            openUri = "content://com.sour.duoremote.files/storage/emulated/0/Download/report.pdf",
            mime = "application/pdf",
        )
        val gson = Gson()
        val json = gson.toJson(listOf(item))
        val restored = gson.fromJson(json, Array<TransferHistoryItem>::class.java).toList()
        assertEquals(1, restored.size)
        val copy = restored.single()
        assertEquals(item, copy)
        assertEquals(item.targetPath, copy.targetPath)
        assertNull(copy.message)
    }

    @Test
    fun retrySourceNameUsesPathBasename() {
        assertEquals("report.pdf", transferSourceName("C:\\Users\\Public\\report.pdf", "fallback"))
        assertEquals("spec", transferSourceName("/storage/emulated/0/Documents/spec/", "fallback"))
        assertEquals("fallback", transferSourceName("", "fallback"))
    }
}

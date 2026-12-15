package com.sour.duoremote.ui.files

import org.junit.Assert.assertEquals
import org.junit.Test

class LocalFileAccessTest {

    @Test
    fun uniqueNameAvoidsCaseInsensitiveCollision() {
        assertEquals(
            "file (1).txt",
            LocalFileAccess.uniqueName(setOf("FILE.TXT"), "file.txt"),
        )
        assertEquals(
            "photo (2).JPG",
            LocalFileAccess.uniqueName(setOf("Photo.JPG", "PHOTO (1).jpg"), "photo.JPG"),
        )
    }

    @Test
    fun uniqueNameKeepsFreeName() {
        assertEquals("notes.txt", LocalFileAccess.uniqueName(setOf("other.txt"), "notes.txt"))
    }
}

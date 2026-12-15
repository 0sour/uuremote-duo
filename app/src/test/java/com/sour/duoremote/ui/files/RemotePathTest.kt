package com.sour.duoremote.ui.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RemotePathTest {
    @Test
    fun windowsAbsolutePathConvertsSeparators() {
        assertEquals("C:\\Windows\\System32", normalizeRemotePath("C:/Windows/System32", "C:\\"))
    }

    @Test
    fun bareDriveMeansRoot() {
        assertEquals("C:\\", normalizeRemotePath("C:", "C:\\Users"))
    }

    @Test
    fun trailingSeparatorIsDropped() {
        assertEquals("D:\\Games", normalizeRemotePath("D:\\Games\\", "D:\\"))
    }

    @Test
    fun duplicateSeparatorsAreCollapsed() {
        assertEquals("C:\\Windows", normalizeRemotePath("C:\\\\Windows\\\\", "C:\\"))
    }

    @Test
    fun uncPathIsKept() {
        assertEquals("\\\\nas\\share\\media", normalizeRemotePath("\\\\nas\\share\\media", "C:\\"))
    }

    @Test
    fun posixAbsolutePathIsKept() {
        assertEquals("/Users/me/docs", normalizeRemotePath("/Users/me/docs/", "/"))
    }

    @Test
    fun posixRootStaysRoot() {
        assertEquals("/", normalizeRemotePath("/", "/Users/me"))
    }

    @Test
    fun relativePathJoinsCurrentWindowsDirectory() {
        assertEquals("C:\\Users\\Public\\Downloads", normalizeRemotePath("Downloads", "C:\\Users\\Public"))
    }

    @Test
    fun relativePathJoinsCurrentPosixDirectory() {
        assertEquals("/home/me/docs", normalizeRemotePath("docs", "/home/me"))
    }

    @Test
    fun blankInputIsRejected() {
        assertNull(normalizeRemotePath("   ", "C:\\"))
    }

    @Test
    fun relativePathWithoutCurrentDirectoryIsRejected() {
        assertNull(normalizeRemotePath("docs", ""))
    }

    @Test
    fun relativePathJoinsPosixRoot() {
        assertEquals("/docs", normalizeRemotePath("docs", "/"))
    }

    @Test
    fun leadingBackslashRelativePathDoesNotDoubleSeparator() {
        assertEquals("C:\\Users\\docs", normalizeRemotePath("\\docs", "C:\\Users"))
    }
}

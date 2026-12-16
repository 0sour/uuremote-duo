package com.sour.duoremote.data.update

import androidx.core.content.FileProvider

/**
 * Separate FileProvider subclass for update APKs so it can coexist with the clipboard
 * FileProvider authority; declaring androidx.core.content.FileProvider twice makes Android
 * skip publishing the second provider.
 */
class UpdateFileProvider : FileProvider()

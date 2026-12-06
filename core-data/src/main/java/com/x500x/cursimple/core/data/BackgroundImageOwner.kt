package com.x500x.cursimple.core.data

import android.content.Context
import android.net.Uri
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

enum class BackgroundImageOwner(private val directoryName: String) {
    Schedule("schedule-backgrounds"),
    Widget("widget-backgrounds");

    fun directory(context: Context): File = File(context.filesDir, directoryName)

    internal suspend fun deleteReplacedImage(context: Context, uriString: String?) {
        val uri = uriString?.let(Uri::parse) ?: return
        // Older settings can reference the same document grant or shared crop.
        if (uri.scheme != "file" || !uri.authority.isNullOrEmpty()) return
        val path = uri.path ?: return
        withContext(Dispatchers.IO) {
            runCatching {
                val file = File(path).canonicalFile
                if (file.parentFile == directory(context).canonicalFile) file.delete()
            }
        }
    }
}

package de.systemglitch.app

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract

data class MediaItem(val uri: Uri, val name: String, val isVideo: Boolean)

data class ScanResult(val images: List<MediaItem>, val videos: List<MediaItem>)

/**
 * Durchsucht den per Storage Access Framework gewählten Ordner (inkl. Unterordner)
 * ausschließlich lesend nach Bildern und Videos.
 */
object MediaScanner {
    private val IMAGE_EXT = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif")
    private val VIDEO_EXT = setOf("mp4", "m4v", "3gp", "3gpp", "mkv", "webm", "mov")
    private const val MAX_DEPTH = 8
    private const val MAX_FILES = 20000

    fun scan(context: Context, tree: Uri): ScanResult {
        val images = ArrayList<MediaItem>()
        val videos = ArrayList<MediaItem>()
        val resolver = context.contentResolver

        val rootId = try {
            DocumentsContract.getTreeDocumentId(tree)
        } catch (e: Exception) {
            return ScanResult(emptyList(), emptyList())
        }

        val stack = ArrayList<Pair<String, Int>>()
        stack.add(rootId to 0)
        var visited = 0

        while (stack.isNotEmpty() && visited < MAX_FILES) {
            val (dirId, depth) = stack.removeAt(stack.lastIndex)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, dirId)
            try {
                resolver.query(
                    childrenUri,
                    arrayOf(
                        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                        DocumentsContract.Document.COLUMN_MIME_TYPE
                    ),
                    null, null, null
                )?.use { c ->
                    while (c.moveToNext()) {
                        val id = c.getString(0) ?: continue
                        val name = c.getString(1) ?: id
                        val mime = c.getString(2) ?: ""
                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            if (depth < MAX_DEPTH) stack.add(id to depth + 1)
                            continue
                        }
                        visited++
                        val ext = name.substringAfterLast('.', "").lowercase()
                        val isVideo = mime.startsWith("video/") || ext in VIDEO_EXT
                        val isImage = !isVideo && mime != "image/svg+xml" &&
                            (mime.startsWith("image/") || ext in IMAGE_EXT)
                        if (!isVideo && !isImage) continue
                        val uri = DocumentsContract.buildDocumentUriUsingTree(tree, id)
                        if (isVideo) videos.add(MediaItem(uri, name, true))
                        else images.add(MediaItem(uri, name, false))
                    }
                }
            } catch (e: Exception) {
                // Unterordner nicht lesbar -> überspringen
            }
        }
        return ScanResult(images, videos)
    }
}

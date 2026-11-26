package com.cyron.FileManagementEngine

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.cyron.LoggingEngine.LogCategory
import com.cyron.LoggingEngine.LoggingEngine
import java.io.File
import java.util.Locale

data class FileItem(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val sizeBytes: Long,
    val lastModified: Long,
) {
    val sizeLabel: String
        get() = when {
            isDirectory -> "Folder"
            sizeBytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", sizeBytes / (1024f * 1024f))
            sizeBytes >= 1024L -> String.format(Locale.US, "%.1f KB", sizeBytes / 1024f)
            else -> "$sizeBytes B"
        }
}

data class FileRoot(val label: String, val path: String)

/**
 * On-device file browsing and management. Every mutating call is confined to
 * the owner-visible roots, and deletion additionally requires an explicit
 * BiometricPrompt confirmation flag from the UI.
 */
class FileManagerEngine(
    context: Context,
    private val loggingEngine: LoggingEngine,
) {

    private val appContext = context.applicationContext

    fun roots(): List<FileRoot> {
        val candidates = listOf(
            "Internal storage" to Environment.getExternalStorageDirectory(),
            "Downloads" to Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "Documents" to Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS),
            "Pictures" to Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
            "Music" to Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC),
            "CYRON private" to appContext.filesDir,
        )
        return candidates.mapNotNull { (label, file) ->
            file?.let { FileRoot(label, it.absolutePath) }
        }.distinctBy { it.path }
    }

    fun list(directoryPath: String): List<FileItem> {
        val directory = File(directoryPath)
        if (!isAllowed(directory) || !directory.isDirectory) return emptyList()
        val children = runCatching { directory.listFiles() }.getOrNull() ?: return emptyList()
        return children
            .filter { it.exists() }
            .map { it.toItem() }
            .sortedWith(compareByDescending<FileItem> { it.isDirectory }.thenBy { it.name.lowercase(Locale.US) })
    }

    fun search(query: String, withinPath: String? = null, limit: Int = 80): List<FileItem> {
        val needle = query.trim().lowercase(Locale.US)
        if (needle.isEmpty()) return emptyList()
        val base = File(withinPath ?: Environment.getExternalStorageDirectory().absolutePath)
        if (!isAllowed(base)) return emptyList()

        val results = mutableListOf<FileItem>()
        runCatching {
            base.walkTopDown()
                .onEnter { it.name !in HIDDEN_SKIP }
                .maxDepth(6)
                .forEach { file ->
                    if (results.size >= limit) return@runCatching
                    if (file != base && file.name.lowercase(Locale.US).contains(needle)) {
                        results += file.toItem()
                    }
                }
        }
        return results
    }

    fun parentOf(path: String): String? {
        val parent = File(path).parentFile ?: return null
        return if (isAllowed(parent)) parent.absolutePath else null
    }

    fun createFolder(parentPath: String, name: String): FileItem? {
        val parent = File(parentPath)
        if (!isAllowed(parent) || !parent.isDirectory) return null
        val safeName = name.trim().ifBlank { return null }
        if (safeName.contains('/')) return null
        val target = File(parent, safeName)
        if (target.exists()) return null
        val created = runCatching { target.mkdirs() }.getOrDefault(false)
        if (!created) return null
        loggingEngine.log(LogCategory.SYSTEM, "Created folder $safeName in ${parent.name}")
        return target.toItem()
    }

    fun copy(sourcePath: String, destinationDirectory: String): Boolean =
        transfer(sourcePath, destinationDirectory, move = false)

    fun move(sourcePath: String, destinationDirectory: String): Boolean =
        transfer(sourcePath, destinationDirectory, move = true)

    fun rename(path: String, newName: String): FileItem? {
        val source = File(path)
        if (!isAllowed(source) || !source.exists()) return null
        val safeName = newName.trim().ifBlank { return null }
        if (safeName.contains('/')) return null
        val target = File(source.parentFile ?: return null, safeName)
        if (target.exists()) return null
        val renamed = runCatching { source.renameTo(target) }.getOrDefault(false)
        if (!renamed) return null
        loggingEngine.log(LogCategory.SYSTEM, "Renamed ${source.name} to $safeName")
        return target.toItem()
    }

    /**
     * Deletes a file or folder. The caller must have completed BiometricPrompt
     * confirmation; without it this refuses and logs the refusal.
     */
    fun delete(path: String, biometricConfirmed: Boolean): Boolean {
        if (!biometricConfirmed) {
            loggingEngine.log(LogCategory.SECURITY, "File deletion refused: biometric confirmation missing")
            return false
        }
        val target = File(path)
        if (!isAllowed(target) || !target.exists()) return false
        val deleted = runCatching { target.deleteRecursively() }.getOrDefault(false)
        if (deleted) {
            loggingEngine.log(LogCategory.SECURITY, "Owner-confirmed deletion of ${target.name}")
        }
        return deleted
    }

    fun openIntent(path: String): Intent? {
        val file = File(path)
        if (!isAllowed(file) || !file.isFile) return null
        val uri = runCatching {
            FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", file)
        }.getOrNull() ?: return null

        val mime = MimeTypeMap.getSingleton()
            .getMimeTypeFromExtension(file.extension.lowercase(Locale.US))
            ?: "*/*"
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun shareIntent(path: String): Intent? = openIntent(path)?.let { view ->
        Intent(Intent.ACTION_SEND).apply {
            type = view.type ?: "*/*"
            putExtra(Intent.EXTRA_STREAM, view.data as Uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun isAllowed(file: File): Boolean {
        val canonical = runCatching { file.canonicalPath }.getOrNull() ?: return false
        return allowedRoots().any { root ->
            val rootPath = runCatching { root.canonicalPath }.getOrNull() ?: return@any false
            canonical == rootPath || canonical.startsWith("$rootPath/")
        }
    }

    private fun allowedRoots(): List<File> = listOfNotNull(
        Environment.getExternalStorageDirectory(),
        appContext.filesDir,
        appContext.cacheDir,
        appContext.getExternalFilesDir(null),
    )

    private fun transfer(sourcePath: String, destinationDirectory: String, move: Boolean): Boolean {
        val source = File(sourcePath)
        val destinationDir = File(destinationDirectory)
        if (!isAllowed(source) || !isAllowed(destinationDir)) return false
        if (!source.exists() || !destinationDir.isDirectory) return false

        var finalName = source.name
        var target = File(destinationDir, finalName)
        var counter = 1
        while (target.exists()) {
            val base = source.name.substringBeforeLast('.', source.name)
            val extension = source.extension.takeIf { it.isNotEmpty() }?.let { ".$it" } ?: ""
            finalName = "$base (${counter++})$extension"
            target = File(destinationDir, finalName)
        }

        val succeeded = runCatching {
            if (move) {
                if (source.renameTo(target)) true
                else {
                    source.copyRecursively(target, overwrite = false)
                    source.deleteRecursively()
                }
            } else {
                source.copyRecursively(target, overwrite = false)
            }
        }.getOrDefault(false)

        if (succeeded) {
            loggingEngine.log(
                LogCategory.SYSTEM,
                "${if (move) "Moved" else "Copied"} ${source.name} to ${destinationDir.name}",
            )
        }
        return succeeded
    }

    private fun File.toItem() = FileItem(
        name = name,
        path = absolutePath,
        isDirectory = isDirectory,
        sizeBytes = if (isDirectory) 0L else length(),
        lastModified = lastModified(),
    )

    private companion object {
        val HIDDEN_SKIP = setOf("Android", "data", "obb", ".thumbnails")
    }
}

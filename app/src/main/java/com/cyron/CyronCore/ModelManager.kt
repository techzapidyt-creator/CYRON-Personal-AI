package com.cyron.CyronCore

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import androidx.documentfile.provider.DocumentFile
import com.cyron.LoggingEngine.LogCategory
import com.cyron.LoggingEngine.LoggingEngine
import java.io.File
import java.io.IOException
import java.util.Locale

/**
 * Owns the offline model lifecycle: discovering owner-supplied models in
 * `/Download/CYRON_Models/`, copying them into private app storage, and telling
 * the engines which model to load.
 *
 * No model binaries are bundled in the APK or its assets.
 */
class ModelManager(
    context: Context,
    private val settingsRepository: SettingsRepository,
    private val loggingEngine: LoggingEngine,
) {

    private val appContext = context.applicationContext
    private val modelsRoot = File(appContext.filesDir, "models")

    /** Public staging folder the owner copies models into. */
    fun publicStagingFolder(): File = File(
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
        STAGING_FOLDER,
    )

    /**
     * Android 11+ scopes `/Download`, so reading the staging folder directly
     * needs "All files access". Without it the Model Manager uses the SAF
     * folder picker instead.
     */
    fun hasStagingAccess(): Boolean {
        val folder = runCatching { publicStagingFolder() }.getOrNull() ?: return false
        val allFiles = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching { Environment.isExternalStorageManager() }.getOrDefault(false)
        } else {
            true
        }
        return allFiles && (folder.exists() || folder.parentFile?.canRead() == true)
    }

    fun stagingCandidates(): List<File> {
        val folder = runCatching { publicStagingFolder() }.getOrNull() ?: return emptyList()
        val children = folder.listFiles() ?: return emptyList()
        return children.filter { it.isDirectory && ModelKind.infer(it.name) != null }
            .sortedBy { it.name.lowercase(Locale.US) }
    }

    /** Copies every recognised model folder from the staging directory. */
    fun importFromStagingFolder(): ModelImportResult {
        val candidates = stagingCandidates()
        if (candidates.isEmpty() && stagingGgufFiles().isEmpty()) {
            return ModelImportResult(
                message = "No model folders found in ${publicStagingFolder().absolutePath}",
            )
        }
        val imported = mutableListOf<String>()
        val rejected = mutableListOf<String>()
        candidates.forEach { dir ->
            val result = importDirectory(dir)
            if (result != null) imported += result else rejected += dir.name
        }
        val ggufResult = importLooseGgufFromStaging()
        imported += ggufResult.imported
        rejected += ggufResult.rejected
        return finish(imported, rejected)
    }

    /** Copies model folders chosen through the SAF folder picker. */
    fun importFromTreeUri(uri: Uri): ModelImportResult {
        val tree = DocumentFile.fromTreeUri(appContext, uri)
            ?: return ModelImportResult(message = "That folder could not be opened")
        val imported = mutableListOf<String>()
        val rejected = mutableListOf<String>()

        tree.listFiles().filter { it.isDirectory }.forEach { child ->
            val name = child.name ?: return@forEach
            if (ModelKind.infer(name) == null) {
                rejected += name
                return@forEach
            }
            val kind = ModelKind.infer(name)!!
            val target = File(modelsRoot, kind.folderName + "/" + sanitize(name))
            if (copyDocumentTree(child, target)) {
                imported += writeMetadata(target, kind, name).displayName
            } else {
                rejected += name
                target.deleteRecursively()
            }
        }

        // Also allow picking a single model folder that is itself the model.
        if (imported.isEmpty() && rejected.isEmpty()) {
            val name = tree.name ?: ""
            val kind = ModelKind.infer(name)
            if (kind != null) {
                val target = File(modelsRoot, kind.folderName + "/" + sanitize(name))
                if (copyDocumentTree(tree, target)) {
                    imported += writeMetadata(target, kind, name).displayName
                } else {
                    rejected += name
                }
            }
        }

        return finish(imported, rejected)
    }

    fun installed(): List<ImportedModel> {
        val kinds = ModelKind.entries
        return kinds.flatMap { kind ->
            File(modelsRoot, kind.folderName).listFiles()
                ?.filter { it.isDirectory }
                ?.map { readMetadata(it, kind) }
                .orEmpty()
        }.sortedWith(compareBy({ it.kind.ordinal }, { it.displayName }))
    }

    fun installed(kind: ModelKind): List<ImportedModel> = installed().filter { it.kind == kind }

    fun firstUsable(kind: ModelKind): ImportedModel? = installed(kind).firstOrNull { it.isUsable }

    fun find(id: String): ImportedModel? = installed().firstOrNull { it.id == id }

    fun fileSet(id: String): ModelFileSet? {
        val model = find(id) ?: return null
        val dir = File(model.path)
        if (!dir.isDirectory) return null
        return ModelFileSet.scan(dir)
    }

    fun delete(id: String): Boolean {
        val model = find(id) ?: return false
        val removed = runCatching { File(model.path).deleteRecursively() }.getOrDefault(false)
        if (removed) {
            loggingEngine.log(LogCategory.SYSTEM, "Deleted offline model ${model.displayName}")
        }
        return removed
    }

    /** Resolves the owner-assigned model, falling back to any usable model. */
    fun resolvedModel(kind: ModelKind, assignedId: String): ImportedModel? =
        assignedId.takeIf { it.isNotBlank() }?.let { find(it) }?.takeIf { it.isUsable }
            ?: firstUsable(kind)

    suspend fun assign(kind: ModelKind, id: String) {
        when (kind) {
            ModelKind.ASR -> settingsRepository.setAsrModelId(id)
            ModelKind.KEYWORD_SPOTTER -> settingsRepository.setKwsModelId(id)
            ModelKind.SPEAKER -> settingsRepository.setSpeakerModelId(id)
            ModelKind.TTS -> settingsRepository.setTtsModelId(id)
            ModelKind.VAD -> Unit
            ModelKind.LLM -> settingsRepository.setLlmModelId(id)
        }
    }

    // ------------------------------------------------------------ Step 4: GGUF

    /** The .gguf weight file inside an imported local-AI model folder. */
    fun ggufFile(id: String): File? {
        val model = find(id) ?: return null
        val directory = File(model.path)
        if (!directory.isDirectory) return null
        return directory.walkTopDown()
            .filter { it.isFile && it.extension.equals("gguf", ignoreCase = true) }
            .maxByOrNull { it.length() }
    }

    fun ggufModels(): List<ImportedModel> = installed(ModelKind.LLM).filter { it.hasGguf }

    /** Imports one .gguf file chosen through the SAF picker. */
    fun importGgufFile(uri: Uri, displayName: String? = null): ModelImportResult {
        val name = displayName?.takeIf { it.isNotBlank() } ?: queryDisplayName(uri) ?: "model.gguf"
        if (!name.endsWith(".gguf", ignoreCase = true)) {
            return ModelImportResult(message = "Choose a .gguf model file")
        }
        val folder = File(modelsRoot, ModelKind.LLM.folderName + "/" + sanitize(name.removeSuffix(".gguf")))
        if (!folder.exists() && !folder.mkdirs()) {
            return ModelImportResult(message = "Could not create ${folder.absolutePath}")
        }
        val target = File(folder, sanitize(name))
        val copied = runCatching {
            appContext.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: error("Unable to read $name")
        }.isSuccess
        if (!copied) {
            folder.deleteRecursively()
            return ModelImportResult(rejected = listOf(name), message = "Could not copy $name")
        }
        val model = writeMetadata(folder, ModelKind.LLM, name.removeSuffix(".gguf"))
        return ModelImportResult(
            imported = listOf(model.displayName),
            message = "Imported ${model.displayName} (${model.sizeLabel})",
        )
    }

    /** Loose *.gguf files dropped straight into /Download/CYRON_Models/. */
    fun stagingGgufFiles(): List<File> {
        val folder = runCatching { publicStagingFolder() }.getOrNull() ?: return emptyList()
        return folder.listFiles()
            ?.filter { it.isFile && it.extension.equals("gguf", ignoreCase = true) }
            .orEmpty()
            .sortedBy { it.name.lowercase(Locale.US) }
    }

    fun importLooseGgufFromStaging(): ModelImportResult {
        val files = stagingGgufFiles()
        if (files.isEmpty()) return ModelImportResult(message = "No .gguf files in the staging folder")
        val imported = mutableListOf<String>()
        val rejected = mutableListOf<String>()
        files.forEach { source ->
            val folder = File(modelsRoot, ModelKind.LLM.folderName + "/" + sanitize(source.name.removeSuffix(".gguf")))
            if (!folder.exists() && !folder.mkdirs()) {
                rejected += source.name
                return@forEach
            }
            val target = File(folder, sanitize(source.name))
            val copied = runCatching {
                source.inputStream().use { input -> target.outputStream().use { output -> input.copyTo(output) } }
            }.isSuccess
            if (copied) {
                imported += writeMetadata(folder, ModelKind.LLM, source.name.removeSuffix(".gguf")).displayName
            } else {
                folder.deleteRecursively()
                rejected += source.name
            }
        }
        return finish(imported, rejected)
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        appContext.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val index = cursor.getColumnIndex("display_name")
            if (index >= 0) cursor.getString(index) else null
        }
    }.getOrNull() ?: uri.lastPathSegment

    fun requiredFilesHint(kind: ModelKind): String = kind.requirements

    // ---------------------------------------------------------------- internals

    private fun importDirectory(source: File): String? {
        val kind = ModelKind.infer(source.name) ?: return null
        val target = File(modelsRoot, kind.folderName + "/" + sanitize(source.name))
        if (target.exists()) target.deleteRecursively()
        if (!copyFileTree(source, target)) {
            target.deleteRecursively()
            return null
        }
        return writeMetadata(target, kind, source.name).displayName
    }

    private fun copyFileTree(source: File, target: File): Boolean {
        if (!target.exists() && !target.mkdirs()) return false
        var ok = true
        source.listFiles()?.forEach { child ->
            val destination = File(target, child.name)
            if (child.isDirectory) {
                ok = copyFileTree(child, destination) && ok
            } else {
                val copied = runCatching {
                    child.inputStream().use { input ->
                        destination.outputStream().use { output -> input.copyTo(output) }
                    }
                }.isSuccess
                ok = ok && copied
            }
        }
        return ok
    }

    private fun copyDocumentTree(source: DocumentFile, target: File): Boolean {
        if (!target.exists() && !target.mkdirs()) return false
        var ok = true
        source.listFiles().forEach { child ->
            val name = child.name ?: return@forEach
            val destination = File(target, name)
            if (child.isDirectory) {
                ok = copyDocumentTree(child, destination) && ok
            } else {
                val copied = runCatching {
                    appContext.contentResolver.openInputStream(child.uri)?.use { input ->
                        destination.outputStream().use { output -> input.copyTo(output) }
                    } ?: throw IOException("Unable to read $name")
                }.isSuccess
                ok = ok && copied
            }
        }
        return ok
    }

    private fun writeMetadata(directory: File, kind: ModelKind, originalName: String): ImportedModel {
        val files = directory.walkTopDown().filter { it.isFile }.toList()
        val model = ImportedModel(
            id = directory.name,
            kind = kind,
            displayName = originalName,
            path = directory.absolutePath,
            sizeBytes = files.sumOf { it.length() },
            fileCount = files.size,
            importedAt = System.currentTimeMillis(),
            hasTokens = files.any { it.name.equals("tokens.txt", true) },
            hasLexicon = files.any { it.name.equals("lexicon.txt", true) },
            hasKeywords = files.any { it.name.equals("keywords.txt", true) },
            hasOnnx = files.any { it.extension.equals("onnx", true) },
            hasGguf = files.any { it.extension.equals("gguf", true) },
        )
        runCatching {
            File(directory, METADATA_FILE).writeText(
                listOf(
                    "name=${model.displayName}",
                    "kind=${kind.name}",
                    "importedAt=${model.importedAt}",
                ).joinToString("\n"),
            )
        }
        loggingEngine.log(
            LogCategory.SYSTEM,
            "Imported ${kind.label.lowercase()} model ${model.displayName} (${model.sizeLabel})",
        )
        return model
    }

    private fun readMetadata(directory: File, kind: ModelKind): ImportedModel {
        val metadata = runCatching {
            val file = File(directory, METADATA_FILE)
            if (!file.exists()) emptyMap()
            else file.readLines()
                .mapNotNull { line ->
                    val idx = line.indexOf('=')
                    if (idx <= 0) null else line.substring(0, idx) to line.substring(idx + 1)
                }
                .toMap()
        }.getOrDefault(emptyMap())

        val files = directory.walkTopDown().filter { it.isFile }.toList()
        return ImportedModel(
            id = directory.name,
            kind = kind,
            displayName = metadata["name"] ?: directory.name,
            path = directory.absolutePath,
            sizeBytes = files.sumOf { it.length() },
            fileCount = files.size,
            importedAt = metadata["importedAt"]?.toLongOrNull() ?: directory.lastModified(),
            hasTokens = files.any { it.name.equals("tokens.txt", true) },
            hasLexicon = files.any { it.name.equals("lexicon.txt", true) },
            hasKeywords = files.any { it.name.equals("keywords.txt", true) },
            hasOnnx = files.any { it.extension.equals("onnx", true) },
            hasGguf = files.any { it.extension.equals("gguf", true) },
        )
    }

    private fun finish(imported: List<String>, rejected: List<String>): ModelImportResult {
        val message = when {
            imported.isEmpty() && rejected.isEmpty() -> "Nothing to import"
            imported.isEmpty() -> "No importable models found"
            else -> "Imported ${imported.size} model(s)"
        }
        if (imported.isNotEmpty()) {
            loggingEngine.log(LogCategory.SYSTEM, "Model import: $message")
        }
        return ModelImportResult(imported = imported, rejected = rejected, message = message)
    }

    private fun sanitize(name: String): String =
        name.trim().replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "model" }

    companion object {
        const val STAGING_FOLDER = "CYRON_Models"
        private const val METADATA_FILE = "cyron_model.txt"
    }
}

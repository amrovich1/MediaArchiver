package com.mediaarchiver.domain

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.mediaarchiver.data.db.DownloadTaskDao
import com.mediaarchiver.data.db.DownloadTaskEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

sealed interface BulkRenameRule {
    data class FindReplace(val find: String, val replace: String, val ignoreCase: Boolean = true) : BulkRenameRule
    data class AddPrefix(val prefix: String) : BulkRenameRule
    data class AddSuffix(val suffix: String) : BulkRenameRule
    data class Sequential(val baseTitle: String, val startAt: Int = 1) : BulkRenameRule
}

data class RenamePreviewItem(
    val taskId: Long,
    val oldTitle: String,
    val newBaseName: String
)

data class SingleRenameOutcome(
    val taskId: Long,
    val previousTitle: String,
    val previousDisplayPath: String,
    val previousUri: String?,
    val newTitle: String,
    val newDisplayPath: String,
    val newUri: String
)

object SmartRenameEngine {

    /**
     * Renames an already-completed MediaStore file in place via ContentResolver.update(DISPLAY_NAME)
     * with collision auto-renaming, then updates the Room task record. Preserves previous values for Undo.
     */
    suspend fun renameTaskFile(
        context: Context,
        taskDao: DownloadTaskDao,
        task: DownloadTaskEntity,
        requestedBaseName: String
    ): Result<SingleRenameOutcome> = withContext(Dispatchers.IO) {
        runCatching {
            val uriStr = task.outputUri?.takeIf { it.isNotBlank() }
                ?: throw IllegalStateException("File URI unavailable")
            val uri = Uri.parse(uriStr)
            val resolver = context.contentResolver

            val cleanBase = FilenameTemplateFormatter.sanitizeSegment(
                requestedBaseName.substringBeforeLast('.')
            ).ifBlank { throw IllegalArgumentException("Empty filename") }

            // Inspect current filename & extension from MediaStore
            var currentDisplayName = ""
            var relativePath = ""
            resolver.query(
                uri,
                arrayOf(
                    OpenableColumns.DISPLAY_NAME,
                    MediaStore.MediaColumns.RELATIVE_PATH
                ),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val pathIdx = cursor.getColumnIndex(MediaStore.MediaColumns.RELATIVE_PATH)
                    if (nameIdx >= 0) currentDisplayName = cursor.getString(nameIdx).orEmpty()
                    if (pathIdx >= 0) relativePath = cursor.getString(pathIdx).orEmpty()
                }
            }

            val ext = currentDisplayName.substringAfterLast('.', "")
                .takeIf { it.isNotBlank() && it.length <= 6 }
                ?: task.displayPath.substringAfterLast('.', "").takeIf { it.isNotBlank() && it.length <= 6 }
                ?: task.targetFormat.takeIf { it.isNotBlank() && it.length <= 6 }
                ?: ""

            var finalDisplayName = if (ext.isNotBlank()) "$cleanBase.$ext" else cleanBase

            // Check collisions in the same MediaStore collection folder
            val collectionUri = resolveCollectionForUri(uri)
            if (collectionUri != null && relativePath.isNotBlank()) {
                val existing = HashSet<String>()
                runCatching {
                    resolver.query(
                        collectionUri,
                        arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME),
                        "${MediaStore.MediaColumns.RELATIVE_PATH} = ?",
                        arrayOf(relativePath),
                        null
                    )?.use { c ->
                        val idIdx = c.getColumnIndex(MediaStore.MediaColumns._ID)
                        val nameIdx = c.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                        val selfId = uri.lastPathSegment?.toLongOrNull()
                        while (c.moveToNext() && nameIdx >= 0) {
                            val rowId = if (idIdx >= 0) c.getLong(idIdx) else -1L
                            if (selfId != null && rowId == selfId) continue
                            c.getString(nameIdx)?.let { existing.add(it.lowercase(Locale.US)) }
                        }
                    }
                }
                if (finalDisplayName.lowercase(Locale.US) in existing) {
                    var counter = 1
                    while (counter <= 999) {
                        val candidate = if (ext.isNotBlank()) {
                            "${cleanBase} ($counter).$ext"
                        } else {
                            "$cleanBase ($counter)"
                        }
                        if (candidate.lowercase(Locale.US) !in existing) {
                            finalDisplayName = candidate
                            break
                        }
                        counter++
                    }
                }
            }

            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, finalDisplayName)
            }
            val updatedRows = resolver.update(uri, values, null, null)
            if (updatedRows <= 0) {
                throw IllegalStateException("MediaStore rejected rename")
            }

            val finalBaseTitle = finalDisplayName.substringBeforeLast('.')
            val newDisplayPath = if (task.displayPath.contains('/')) {
                task.displayPath.substringBeforeLast('/') + "/" + finalDisplayName
            } else {
                finalDisplayName
            }

            taskDao.markRenamed(
                id = task.id,
                title = finalBaseTitle,
                outputUri = uri.toString(),
                displayPath = newDisplayPath
            )

            SingleRenameOutcome(
                taskId = task.id,
                previousTitle = task.title,
                previousDisplayPath = task.displayPath,
                previousUri = task.outputUri,
                newTitle = finalBaseTitle,
                newDisplayPath = newDisplayPath,
                newUri = uri.toString()
            )
        }
    }

    fun previewBulkRename(
        tasks: List<DownloadTaskEntity>,
        rule: BulkRenameRule
    ): List<RenamePreviewItem> {
        return tasks.mapIndexed { idx, task ->
            val currentBase = task.title.substringBeforeLast('.').ifBlank { task.title }
            val rawNew = when (rule) {
                is BulkRenameRule.FindReplace -> {
                    if (rule.find.isEmpty()) currentBase
                    else currentBase.replace(rule.find, rule.replace, ignoreCase = rule.ignoreCase)
                }
                is BulkRenameRule.AddPrefix -> "${rule.prefix}$currentBase"
                is BulkRenameRule.AddSuffix -> "$currentBase${rule.suffix}"
                is BulkRenameRule.Sequential -> {
                    val seqNum = rule.startAt.coerceAtLeast(1) + idx
                    val clean = FilenameTemplateFormatter.sanitizeSegment(rule.baseTitle).ifBlank { "File" }
                    "$clean ${String.format(Locale.US, "%02d", seqNum)}"
                }
            }
            val sanitized = FilenameTemplateFormatter.sanitizeSegment(rawNew).ifBlank { currentBase }
            RenamePreviewItem(
                taskId = task.id,
                oldTitle = task.title,
                newBaseName = sanitized
            )
        }
    }

    suspend fun applyBulkRename(
        context: Context,
        taskDao: DownloadTaskDao,
        tasks: List<DownloadTaskEntity>,
        rule: BulkRenameRule
    ): Int = withContext(Dispatchers.IO) {
        val previews = previewBulkRename(tasks, rule).associateBy { it.taskId }
        var renamedCount = 0
        for (task in tasks) {
            val targetBase = previews[task.id]?.newBaseName ?: continue
            if (targetBase == task.title.substringBeforeLast('.')) continue
            val res = renameTaskFile(context, taskDao, task, targetBase)
            if (res.isSuccess) renamedCount++
        }
        renamedCount
    }

    private fun resolveCollectionForUri(uri: Uri): Uri? {
        val text = uri.toString().lowercase(Locale.US)
        val volume = MediaStore.VOLUME_EXTERNAL_PRIMARY
        return when {
            text.contains("/video/") -> MediaStore.Video.Media.getContentUri(volume)
            text.contains("/audio/") -> MediaStore.Audio.Media.getContentUri(volume)
            text.contains("/images/") -> MediaStore.Images.Media.getContentUri(volume)
            text.contains("/downloads/") -> MediaStore.Downloads.getContentUri(volume)
            else -> null
        }
    }
}

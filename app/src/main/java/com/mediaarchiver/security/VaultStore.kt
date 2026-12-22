package com.mediaarchiver.security

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.mediaarchiver.data.db.DownloadTaskEntity
import com.mediaarchiver.data.db.VeloDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.UUID

/**
 * Encrypted storage for Vault items. outputUri = "vault:<blob>", displayPath = original file name.
 * The original is removed only after the encrypted copy has been decrypted and hash-checked.
 */
object VaultStore {
    private const val SCHEME = "vault:"
    private val mutex = Mutex()

    fun isEncrypted(task: DownloadTaskEntity) = task.outputUri?.startsWith(SCHEME) == true

    private fun dir(ctx: Context) = File(ctx.filesDir, "vault").apply { mkdirs() }
    private fun blob(ctx: Context, stored: String) = File(dir(ctx), stored.removePrefix(SCHEME))
    private fun aad(f: File) = f.name.removeSuffix(".tmp").toByteArray()
    private fun playDir(ctx: Context) = File(ctx.cacheDir, "vault_play")

    fun wipePlayCache(ctx: Context) {
        playDir(ctx).deleteRecursively()
    }

    suspend fun moveIn(ctx: Context, taskId: Long): Boolean = locked {
        val dao = VeloDatabase.getInstance(ctx).downloadTaskDao()
        val task = dao.getById(taskId) ?: return@locked false
        if (isEncrypted(task)) return@locked true
        val source = task.outputUri?.takeIf { it.isNotBlank() }?.let(Uri::parse) ?: return@locked false
        val name = displayName(ctx, source)
        val target = File(dir(ctx), UUID.randomUUID().toString())
        val tmp = File(target.path + ".tmp")
        try {
            val out = VeloTinkCrypto.openEncryptingStream(ctx, tmp, aad(target)) ?: return@locked false
            val plainHash = out.use { sink ->
                val digest = MessageDigest.getInstance("SHA-256")
                (ctx.contentResolver.openInputStream(source) ?: error("unreadable")).use { input ->
                    pump(input, digest) { buf, n -> sink.write(buf, 0, n) }
                }
                digest.digest()
            }
            val check = MessageDigest.getInstance("SHA-256")
            (VeloTinkCrypto.openDecryptingStream(ctx, tmp, aad(target)) ?: error("undecryptable")).use {
                pump(it, check) { _, _ -> }
            }
            if (!plainHash.contentEquals(check.digest()) || !tmp.renameTo(target)) error("verify failed")

            // Record the encrypted copy first, so a crash can never leave the only copy untracked.
            dao.setVaultLocation(taskId, true, SCHEME + target.name, name)
            if (!deleteOriginal(ctx, source)) {
                dao.setVaultLocation(taskId, task.isPrivateVault, source.toString(), task.displayPath)
                target.delete()
                return@locked false
            }
            true
        } finally {
            tmp.delete()
        }
    }

    /** Restores to Download/Velo and removes the encrypted copy. */
    suspend fun moveOut(ctx: Context, taskId: Long): Boolean = locked {
        val dao = VeloDatabase.getInstance(ctx).downloadTaskDao()
        val task = dao.getById(taskId) ?: return@locked false
        if (!isEncrypted(task)) {
            dao.setPrivateVault(taskId, false)
            return@locked true
        }
        val source = blob(ctx, task.outputUri!!)
        val name = task.displayPath.ifBlank { "velo_$taskId.${task.targetFormat}" }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Velo")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val resolver = ctx.contentResolver
        val dest = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: return@locked false
        var done = false
        try {
            (resolver.openOutputStream(dest) ?: error("unwritable")).use { out ->
                (VeloTinkCrypto.openDecryptingStream(ctx, source, aad(source)) ?: error("undecryptable"))
                    .use { it.copyTo(out) }
            }
            resolver.update(dest, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            dao.setVaultLocation(taskId, false, dest.toString(), "Download/Velo/$name")
            done = true
            source.delete()
            true
        } finally {
            if (!done) resolver.delete(dest, null, null)
        }
    }

    /** Temporary readable copy in private cache; wiped on lock. */
    suspend fun openForPlayback(ctx: Context, task: DownloadTaskEntity): Uri? {
        var result: Uri? = null
        locked {
            val source = blob(ctx, task.outputUri!!)
            wipePlayCache(ctx)
            val plain = File(playDir(ctx).apply { mkdirs() }, source.name)
            (VeloTinkCrypto.openDecryptingStream(ctx, source, aad(source)) ?: error("undecryptable"))
                .use { input -> plain.outputStream().use { input.copyTo(it) } }
            result = Uri.fromFile(plain)
            true
        }
        return result
    }

    private suspend fun locked(block: suspend () -> Boolean): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock { runCatching { block() }.getOrDefault(false) }
    }

    private inline fun pump(input: InputStream, digest: MessageDigest, sink: (ByteArray, Int) -> Unit) {
        val buf = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            digest.update(buf, 0, n)
            sink(buf, n)
        }
    }

    private fun displayName(ctx: Context, uri: Uri): String {
        if (uri.scheme == "file") return File(uri.path.orEmpty()).name
        return ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "velo_file"
    }

    private fun deleteOriginal(ctx: Context, uri: Uri): Boolean = runCatching {
        when {
            uri.scheme == "file" -> File(uri.path.orEmpty()).delete()
            DocumentsContract.isDocumentUri(ctx, uri) -> DocumentsContract.deleteDocument(ctx.contentResolver, uri)
            else -> ctx.contentResolver.delete(uri, null, null) > 0
        }
    }.getOrDefault(false)
}

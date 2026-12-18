package com.mediaarchiver.security

import android.content.Context
import android.util.Log
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.KeysetHandle
import com.google.crypto.tink.RegistryConfiguration
import com.google.crypto.tink.StreamingAead
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import com.google.crypto.tink.streamingaead.StreamingAeadConfig
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.GeneralSecurityException

/**
 * Hardware-backed Google Tink cryptography helper for encrypting sensitive vault assets,
 * backup payloads, and local secret blobs using Android Keystore master keys.
 */
object VeloTinkCrypto {

    private const val MASTER_KEY_URI = "android-keystore://velo_tink_master_key"
    private const val AEAD_KEYSET_NAME = "velo_aead_keyset"
    private const val STREAM_KEYSET_NAME = "velo_stream_keyset"
    private const val PREF_NAME = "velo_tink_keysets"

    @Volatile
    private var initialized = false

    @Volatile
    private var aeadInstance: Aead? = null

    @Volatile
    private var streamingAeadInstance: StreamingAead? = null

    @Synchronized
    private fun ensureRegistered() {
        if (initialized) return
        try {
            AeadConfig.register()
            StreamingAeadConfig.register()
            initialized = true
        } catch (t: Throwable) {
            Log.e("VeloTinkCrypto", "Failed to register Tink configs", t)
        }
    }

    @Synchronized
    fun getAead(context: Context): Aead? {
        aeadInstance?.let { return it }
        ensureRegistered()
        return runCatching {
            val handle: KeysetHandle = AndroidKeysetManager.Builder()
                .withSharedPref(context.applicationContext, AEAD_KEYSET_NAME, PREF_NAME)
                .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
                .withMasterKeyUri(MASTER_KEY_URI)
                .build()
                .keysetHandle
            val primitive = handle.getPrimitive(RegistryConfiguration.get(), Aead::class.java)
            aeadInstance = primitive
            primitive
        }.onFailure {
            Log.e("VeloTinkCrypto", "Failed creating AEAD keyset", it)
        }.getOrNull()
    }

    @Synchronized
    fun getStreamingAead(context: Context): StreamingAead? {
        streamingAeadInstance?.let { return it }
        ensureRegistered()
        return runCatching {
            val handle: KeysetHandle = AndroidKeysetManager.Builder()
                .withSharedPref(context.applicationContext, STREAM_KEYSET_NAME, PREF_NAME)
                .withKeyTemplate(KeyTemplates.get("AES256_GCM_HKDF_4KB"))
                .withMasterKeyUri(MASTER_KEY_URI)
                .build()
                .keysetHandle
            val primitive = handle.getPrimitive(RegistryConfiguration.get(), StreamingAead::class.java)
            streamingAeadInstance = primitive
            primitive
        }.onFailure {
            Log.e("VeloTinkCrypto", "Failed creating StreamingAead keyset", it)
        }.getOrNull()
    }

    fun encryptBytes(context: Context, plaintext: ByteArray, associatedData: ByteArray = ByteArray(0)): ByteArray? {
        val aead = getAead(context) ?: return null
        return runCatching { aead.encrypt(plaintext, associatedData) }.getOrNull()
    }

    fun decryptBytes(context: Context, ciphertext: ByteArray, associatedData: ByteArray = ByteArray(0)): ByteArray? {
        val aead = getAead(context) ?: return null
        return try {
            aead.decrypt(ciphertext, associatedData)
        } catch (_: GeneralSecurityException) {
            null
        }
    }

    fun openEncryptingStream(
        context: Context,
        destFile: File,
        associatedData: ByteArray = destFile.name.toByteArray(Charsets.UTF_8)
    ): OutputStream? {
        val sa = getStreamingAead(context) ?: return null
        return runCatching {
            sa.newEncryptingStream(destFile.outputStream(), associatedData)
        }.getOrNull()
    }

    fun openDecryptingStream(
        context: Context,
        sourceFile: File,
        associatedData: ByteArray = sourceFile.name.toByteArray(Charsets.UTF_8)
    ): InputStream? {
        val sa = getStreamingAead(context) ?: return null
        return runCatching {
            sa.newDecryptingStream(sourceFile.inputStream(), associatedData)
        }.getOrNull()
    }
}

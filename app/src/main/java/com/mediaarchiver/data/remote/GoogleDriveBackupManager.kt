package com.mediaarchiver.data.remote

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.api.Scope
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.mediaarchiver.BuildConfig
import com.mediaarchiver.data.prefs.GoogleDriveRestoreMode
import com.mediaarchiver.data.prefs.SettingsDataStore
import com.mediaarchiver.domain.BackupOutcome
import com.mediaarchiver.domain.BackupRestoreUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class GoogleAccountProfile(
    val email: String,
    val displayName: String,
    val photoUrl: String
)

data class DriveBackupMetadata(
    val fileId: String,
    val sizeBytes: Long,
    val modifiedTimeIso: String
)

sealed interface DriveActionOutcome<out T> {
    data class Success<T>(val data: T) : DriveActionOutcome<T>
    data class NeedsResolution(val pendingIntent: PendingIntent) : DriveActionOutcome<Nothing>
    data class Error(val code: DriveErrorCode, val detail: String = "") : DriveActionOutcome<Nothing>
}

enum class DriveErrorCode {
    GMS_UNAVAILABLE,
    CLIENT_ID_MISSING,
    CANCELLED,
    NO_CREDENTIAL,
    NOT_SIGNED_IN,
    NO_BACKUP_FOUND,
    AUTH_REQUIRED,
    NETWORK_OR_API
}

class GoogleDriveBackupManager(
    private val context: Context,
    private val settingsStore: SettingsDataStore,
    private val backupRestoreUseCase: BackupRestoreUseCase
) {
    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    fun isPlayServicesAvailable(): Boolean {
        val status = runCatching {
            GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context)
        }.getOrDefault(ConnectionResult.SERVICE_MISSING)
        return status == ConnectionResult.SUCCESS
    }

    fun isConfigured(): Boolean = BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank()

    suspend fun signInWithGoogle(activity: Activity): DriveActionOutcome<GoogleAccountProfile> {
        if (!isPlayServicesAvailable()) {
            return DriveActionOutcome.Error(DriveErrorCode.GMS_UNAVAILABLE)
        }
        val webClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
        if (webClientId.isBlank()) {
            return DriveActionOutcome.Error(DriveErrorCode.CLIENT_ID_MISSING)
        }

        val credentialManager = CredentialManager.create(activity)
        val signInOption = GetSignInWithGoogleOption.Builder(webClientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        val result = try {
            credentialManager.getCredential(activity, request)
        } catch (_: GetCredentialCancellationException) {
            return DriveActionOutcome.Error(DriveErrorCode.CANCELLED)
        } catch (_: NoCredentialException) {
            // Fallback to GetGoogleIdOption if interactive sheet found nothing
            val fallbackOption = GetGoogleIdOption.Builder()
                .setServerClientId(webClientId)
                .setFilterByAuthorizedAccounts(false)
                .build()
            val fallbackReq = GetCredentialRequest.Builder()
                .addCredentialOption(fallbackOption)
                .build()
            try {
                credentialManager.getCredential(activity, fallbackReq)
            } catch (_: GetCredentialCancellationException) {
                return DriveActionOutcome.Error(DriveErrorCode.CANCELLED)
            } catch (t: Throwable) {
                return DriveActionOutcome.Error(DriveErrorCode.NO_CREDENTIAL, t.message.orEmpty())
            }
        } catch (t: Throwable) {
            return DriveActionOutcome.Error(DriveErrorCode.NETWORK_OR_API, t.message.orEmpty())
        }

        val cred = result.credential
        if (cred !is CustomCredential || cred.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            return DriveActionOutcome.Error(DriveErrorCode.NETWORK_OR_API, "Unexpected credential type")
        }

        val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
        val profile = GoogleAccountProfile(
            email = googleCred.id,
            displayName = googleCred.displayName ?: googleCred.givenName ?: googleCred.id,
            photoUrl = googleCred.profilePictureUri?.toString().orEmpty()
        )
        settingsStore.setDriveAccount(
            email = profile.email,
            displayName = profile.displayName,
            avatarUrl = profile.photoUrl
        )
        return DriveActionOutcome.Success(profile)
    }

    suspend fun authorizeDriveScope(contextOrActivity: Context): DriveActionOutcome<String> {
        if (!isPlayServicesAvailable()) {
            return DriveActionOutcome.Error(DriveErrorCode.GMS_UNAVAILABLE)
        }
        val authRequest = AuthorizationRequest.Builder()
            .setRequestedScopes(listOf(Scope(DRIVE_APPDATA_SCOPE)))
            .build()

        return try {
            val result = Identity.getAuthorizationClient(contextOrActivity)
                .authorize(authRequest)
                .await()
            val pending = result.pendingIntent
            if (result.hasResolution() && pending != null) {
                DriveActionOutcome.NeedsResolution(pending)
            } else {
                val token = result.accessToken
                if (token.isNullOrBlank()) {
                    DriveActionOutcome.Error(DriveErrorCode.AUTH_REQUIRED)
                } else {
                    DriveActionOutcome.Success(token)
                }
            }
        } catch (t: Throwable) {
            DriveActionOutcome.Error(DriveErrorCode.NETWORK_OR_API, t.message.orEmpty())
        }
    }

    fun extractTokenFromConsentResult(contextOrActivity: Context, data: Intent?): String? {
        if (data == null) return null
        return runCatching {
            Identity.getAuthorizationClient(contextOrActivity)
                .getAuthorizationResultFromIntent(data)
                .accessToken
        }.getOrNull()
    }

    suspend fun signOut(contextOrActivity: Context) {
        runCatching {
            CredentialManager.create(contextOrActivity)
                .clearCredentialState(ClearCredentialStateRequest())
        }
        settingsStore.clearDriveAccount()
    }

    suspend fun uploadBackupNow(
        accessToken: String,
        includeCookies: Boolean,
        cookiePassphrase: String
    ): DriveActionOutcome<DriveBackupMetadata> = withContext(Dispatchers.IO) {
        val payloadPair = backupRestoreUseCase.exportToPayload(
            includeCookies = includeCookies,
            cookiePassphrase = cookiePassphrase
        ).getOrElse { err ->
            return@withContext DriveActionOutcome.Error(DriveErrorCode.NETWORK_OR_API, err.message.orEmpty())
        }
        val payload = payloadPair.first
        val payloadBytes = payload.toByteArray(Charsets.UTF_8)

        val existing = findBackupFile(accessToken)
        val fileId = existing?.fileId
        val uploadUrl = if (fileId != null) {
            "https://www.googleapis.com/upload/drive/v3/files/$fileId?uploadType=multipart&fields=id,size,modifiedTime"
        } else {
            "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,size,modifiedTime"
        }

        val metadataJson = JSONObject().apply {
            put("name", BACKUP_FILE_NAME)
            if (fileId == null) {
                put("parents", org.json.JSONArray(listOf("appDataFolder")))
            }
        }.toString()

        val multipart = MultipartBody.Builder()
            .setType("multipart/related".toMediaType())
            .addPart(metadataJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .addPart(payloadBytes.toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        val reqBuilder = Request.Builder()
            .url(uploadUrl)
            .header("Authorization", "Bearer $accessToken")
        val req = if (fileId != null) {
            reqBuilder.patch(multipart).build()
        } else {
            reqBuilder.post(multipart).build()
        }

        try {
            httpClient.newCall(req).execute().use { resp ->
                if (resp.code == 401 || resp.code == 403) {
                    return@withContext DriveActionOutcome.Error(DriveErrorCode.AUTH_REQUIRED, "HTTP ${resp.code}")
                }
                if (!resp.isSuccessful) {
                    return@withContext DriveActionOutcome.Error(DriveErrorCode.NETWORK_OR_API, "HTTP ${resp.code}")
                }
                val body = resp.body?.string().orEmpty()
                val obj = runCatching { JSONObject(body) }.getOrNull()
                val uploadedId = obj?.optString("id").orEmpty().ifBlank { fileId.orEmpty() }
                val sizeBytes = obj?.optString("size")?.toLongOrNull() ?: payloadBytes.size.toLong()
                val modTime = obj?.optString("modifiedTime").orEmpty()
                settingsStore.recordDriveBackupSuccess(System.currentTimeMillis(), sizeBytes)
                DriveActionOutcome.Success(
                    DriveBackupMetadata(
                        fileId = uploadedId,
                        sizeBytes = sizeBytes,
                        modifiedTimeIso = modTime
                    )
                )
            }
        } catch (t: Throwable) {
            DriveActionOutcome.Error(DriveErrorCode.NETWORK_OR_API, t.message.orEmpty())
        }
    }

    suspend fun fetchRemoteBackupInfo(accessToken: String): DriveActionOutcome<DriveBackupMetadata?> =
        withContext(Dispatchers.IO) {
            try {
                val found = findBackupFile(accessToken)
                DriveActionOutcome.Success(found)
            } catch (t: Throwable) {
                DriveActionOutcome.Error(DriveErrorCode.NETWORK_OR_API, t.message.orEmpty())
            }
        }

    suspend fun restoreBackupFromDrive(
        accessToken: String,
        mode: GoogleDriveRestoreMode,
        cookiePassphrase: String
    ): DriveActionOutcome<BackupOutcome> = withContext(Dispatchers.IO) {
        val existing = findBackupFile(accessToken)
            ?: return@withContext DriveActionOutcome.Error(DriveErrorCode.NO_BACKUP_FOUND)

        val req = Request.Builder()
            .url("https://www.googleapis.com/drive/v3/files/${existing.fileId}?alt=media")
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        val rawJson = try {
            httpClient.newCall(req).execute().use { resp ->
                if (resp.code == 401 || resp.code == 403) {
                    return@withContext DriveActionOutcome.Error(DriveErrorCode.AUTH_REQUIRED, "HTTP ${resp.code}")
                }
                if (!resp.isSuccessful) {
                    return@withContext DriveActionOutcome.Error(DriveErrorCode.NETWORK_OR_API, "HTTP ${resp.code}")
                }
                resp.body?.string().orEmpty()
            }
        } catch (t: Throwable) {
            return@withContext DriveActionOutcome.Error(DriveErrorCode.NETWORK_OR_API, t.message.orEmpty())
        }

        if (rawJson.isBlank()) {
            return@withContext DriveActionOutcome.Error(DriveErrorCode.NO_BACKUP_FOUND)
        }

        val outcome = backupRestoreUseCase.importFromPayload(
            raw = rawJson,
            mode = mode,
            cookiePassphrase = cookiePassphrase
        ).getOrElse { err ->
            return@withContext DriveActionOutcome.Error(DriveErrorCode.NETWORK_OR_API, err.message.orEmpty())
        }

        settingsStore.recordDriveBackupSuccess(System.currentTimeMillis(), existing.sizeBytes)
        DriveActionOutcome.Success(outcome)
    }

    suspend fun deleteBackupFromDrive(accessToken: String): DriveActionOutcome<Unit> =
        withContext(Dispatchers.IO) {
            val existing = findBackupFile(accessToken)
                ?: return@withContext DriveActionOutcome.Error(DriveErrorCode.NO_BACKUP_FOUND)

            val req = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/files/${existing.fileId}")
                .header("Authorization", "Bearer $accessToken")
                .delete()
                .build()

            try {
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.code == 401 || resp.code == 403) {
                        return@withContext DriveActionOutcome.Error(DriveErrorCode.AUTH_REQUIRED, "HTTP ${resp.code}")
                    }
                    if (!resp.isSuccessful && resp.code != 404) {
                        return@withContext DriveActionOutcome.Error(DriveErrorCode.NETWORK_OR_API, "HTTP ${resp.code}")
                    }
                    settingsStore.recordDriveBackupSuccess(0L, 0L)
                    DriveActionOutcome.Success(Unit)
                }
            } catch (t: Throwable) {
                DriveActionOutcome.Error(DriveErrorCode.NETWORK_OR_API, t.message.orEmpty())
            }
        }

    private fun findBackupFile(accessToken: String): DriveBackupMetadata? {
        val url = "https://www.googleapis.com/drive/v3/files" +
            "?spaces=appDataFolder" +
            "&q=name%3D%27${BACKUP_FILE_NAME}%27%20and%20trashed%3Dfalse" +
            "&fields=files(id,name,size,modifiedTime)"
        val req = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string().orEmpty()
                val files = JSONObject(body).optJSONArray("files") ?: return null
                if (files.length() == 0) return null
                val first = files.getJSONObject(0)
                DriveBackupMetadata(
                    fileId = first.optString("id"),
                    sizeBytes = first.optString("size").toLongOrNull() ?: 0L,
                    modifiedTimeIso = first.optString("modifiedTime")
                )
            }
        }.getOrNull()
    }

    companion object {
        const val DRIVE_APPDATA_SCOPE = "https://www.googleapis.com/auth/drive.appdata"
        const val BACKUP_FILE_NAME = "velo_backup.json"
    }
}

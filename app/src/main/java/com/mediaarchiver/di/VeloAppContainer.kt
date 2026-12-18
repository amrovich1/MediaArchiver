package com.mediaarchiver.di

import android.content.Context
import com.mediaarchiver.VeloApplication
import com.mediaarchiver.data.db.VeloDatabase
import com.mediaarchiver.data.prefs.SettingsDataStore
import com.mediaarchiver.data.repository.ArchiveRepository
import com.mediaarchiver.data.repository.DownloadRepository
import com.mediaarchiver.domain.BackupRestoreUseCase
import com.mediaarchiver.domain.EnqueueDownloadUseCase
import com.mediaarchiver.domain.InspectLinkUseCase
import com.mediaarchiver.domain.ManageQueueUseCase
import com.mediaarchiver.domain.SearchLibraryUseCase
import com.mediaarchiver.domain.SmartFormatUseCase
import com.mediaarchiver.domain.VaultMaintenanceUseCase

class VeloAppContainer(context: Context) {

    private val appContext = context.applicationContext

    val database: VeloDatabase by lazy {
        VeloDatabase.getInstance(appContext)
    }

    val settingsStore: SettingsDataStore by lazy {
        SettingsDataStore(appContext)
    }

    val downloadRepository: DownloadRepository by lazy {
        DownloadRepository(appContext, database.downloadTaskDao())
    }

    val archiveRepository: ArchiveRepository by lazy {
        ArchiveRepository(database.downloadTaskDao(), database.archiveOrganizationDao())
    }

    val inspectLinkUseCase: InspectLinkUseCase by lazy {
        InspectLinkUseCase(appContext, settingsStore)
    }

    val enqueueDownloadUseCase: EnqueueDownloadUseCase by lazy {
        EnqueueDownloadUseCase(downloadRepository, settingsStore)
    }

    val manageQueueUseCase: ManageQueueUseCase by lazy {
        ManageQueueUseCase(downloadRepository)
    }

    val searchLibraryUseCase: SearchLibraryUseCase by lazy {
        SearchLibraryUseCase()
    }

    val smartFormatUseCase: SmartFormatUseCase by lazy {
        SmartFormatUseCase(appContext)
    }

    val vaultMaintenanceUseCase: VaultMaintenanceUseCase by lazy {
        VaultMaintenanceUseCase(appContext, database.downloadTaskDao())
    }

    val backupRestoreUseCase: BackupRestoreUseCase by lazy {
        BackupRestoreUseCase(
            context = appContext,
            taskDao = database.downloadTaskDao(),
            orgDao = database.archiveOrganizationDao(),
            settingsStore = settingsStore
        )
    }

    val googleDriveBackupManager: com.mediaarchiver.data.remote.GoogleDriveBackupManager by lazy {
        com.mediaarchiver.data.remote.GoogleDriveBackupManager(
            context = appContext,
            settingsStore = settingsStore,
            backupRestoreUseCase = backupRestoreUseCase
        )
    }

    val downloadDoctorUseCase: com.mediaarchiver.domain.DownloadDoctorUseCase by lazy {
        com.mediaarchiver.domain.DownloadDoctorUseCase(
            context = appContext,
            taskDao = database.downloadTaskDao(),
            orgDao = database.archiveOrganizationDao(),
            settingsStore = settingsStore
        )
    }

    val entitlementManager: com.mediaarchiver.monetization.VeloEntitlementManager by lazy {
        com.mediaarchiver.monetization.VeloEntitlementManager(appContext)
    }

    companion object {
        @Volatile
        private var fallbackInstance: VeloAppContainer? = null

        fun from(context: Context): VeloAppContainer {
            val app = context.applicationContext
            if (app is VeloApplication) {
                return app.container
            }
            return fallbackInstance ?: synchronized(this) {
                fallbackInstance ?: VeloAppContainer(app).also { fallbackInstance = it }
            }
        }
    }
}

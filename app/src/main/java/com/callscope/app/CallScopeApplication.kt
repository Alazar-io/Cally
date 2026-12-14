package com.callscope.app

import android.app.Application
import com.callscope.app.core.permissions.PermissionDiagnostics
import com.callscope.app.data.local.database.CallScopeDatabase
import com.callscope.app.data.platform.backup.AndroidBackupFileStore
import com.callscope.app.data.platform.backup.BackupFileStore
import com.callscope.app.data.platform.calllog.AndroidCallLogDataSource
import com.callscope.app.data.platform.contacts.SystemContactsDataSource
import com.callscope.app.data.platform.sim.AndroidSimAccountDataSource
import com.callscope.app.data.platform.sim.SimAccountDataSource
import com.callscope.app.data.repository.RoomCallArchiveRepository
import com.callscope.app.data.repository.RoomContactsRepository
import com.callscope.app.data.sync.CallArchiveRepositoryProvider
import com.callscope.app.data.sync.SyncScheduler
import com.callscope.app.data.sync.WorkManagerSyncScheduler
import com.callscope.app.domain.repository.CallArchiveRepository
import com.callscope.app.domain.repository.ContactsRepository
import com.callscope.app.presentation.theme.SharedPrefsThemePreferences
import com.callscope.app.presentation.theme.ThemePreferences

class CallScopeApplication : Application(), CallArchiveRepositoryProvider {

    val database: CallScopeDatabase by lazy {
        CallScopeDatabase.create(this)
    }

    val callArchiveRepository: CallArchiveRepository by lazy {
        RoomCallArchiveRepository(
            database = database,
            providerSource = AndroidCallLogDataSource(this),
        )
    }

    val contactsRepository: ContactsRepository by lazy {
        RoomContactsRepository(
            database = database,
            dataSource = SystemContactsDataSource(this),
        )
    }

    val syncScheduler: SyncScheduler by lazy {
        WorkManagerSyncScheduler(this)
    }

    val themePreferences: ThemePreferences by lazy {
        SharedPrefsThemePreferences(this)
    }

    val simAccountDataSource: SimAccountDataSource by lazy {
        AndroidSimAccountDataSource(this)
    }

    val backupFileStore: BackupFileStore by lazy {
        AndroidBackupFileStore(this)
    }

    override fun onCreate() {
        super.onCreate()
        if (PermissionDiagnostics.hasReadCallLogPermission(this)) {
            syncScheduler.ensurePeriodicSyncScheduled()
        }
    }

    override fun provideCallArchiveRepository(): CallArchiveRepository = callArchiveRepository
}

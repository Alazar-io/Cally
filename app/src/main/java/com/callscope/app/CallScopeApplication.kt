package com.callscope.app

import android.app.Application
import com.callscope.app.data.local.database.CallScopeDatabase
import com.callscope.app.data.platform.calllog.AndroidCallLogDataSource
import com.callscope.app.data.repository.RoomCallArchiveRepository
import com.callscope.app.domain.repository.CallArchiveRepository

class CallScopeApplication : Application() {

    val database: CallScopeDatabase by lazy {
        CallScopeDatabase.create(this)
    }

    val callArchiveRepository: CallArchiveRepository by lazy {
        RoomCallArchiveRepository(
            database = database,
            providerSource = AndroidCallLogDataSource(this),
        )
    }
}

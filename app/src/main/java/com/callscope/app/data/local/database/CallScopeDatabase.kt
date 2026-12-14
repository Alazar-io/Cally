package com.callscope.app.data.local.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.callscope.app.data.local.dao.CallRecordDao
import com.callscope.app.data.local.dao.SyncMetadataDao
import com.callscope.app.data.local.entity.CallRecordEntity
import com.callscope.app.data.local.entity.SyncMetadataEntity

@Database(
    entities = [
        CallRecordEntity::class,
        SyncMetadataEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class CallScopeDatabase : RoomDatabase() {

    abstract fun callRecordDao(): CallRecordDao

    abstract fun syncMetadataDao(): SyncMetadataDao

    companion object {
        const val DATABASE_NAME = "callscope_archive.db"

        fun create(context: Context): CallScopeDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                CallScopeDatabase::class.java,
                DATABASE_NAME,
            ).build()
        }
    }
}

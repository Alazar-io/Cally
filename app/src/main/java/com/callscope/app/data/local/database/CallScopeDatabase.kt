package com.callscope.app.data.local.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.callscope.app.data.local.dao.CallRecordDao
import com.callscope.app.data.local.dao.SyncMetadataDao
import com.callscope.app.data.local.entity.CallRecordEntity
import com.callscope.app.data.local.entity.SyncMetadataEntity

@Database(
    entities = [
        CallRecordEntity::class,
        SyncMetadataEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class CallScopeDatabase : RoomDatabase() {

    abstract fun callRecordDao(): CallRecordDao

    abstract fun syncMetadataDao(): SyncMetadataDao

    companion object {
        const val DATABASE_NAME = "callscope_archive.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sync_metadata ADD COLUMN last_sync_trigger TEXT")
                db.execSQL("ALTER TABLE sync_metadata ADD COLUMN consecutive_failure_count INTEGER NOT NULL DEFAULT 0")
            }
        }

        fun create(context: Context): CallScopeDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                CallScopeDatabase::class.java,
                DATABASE_NAME,
            )
                .addMigrations(MIGRATION_1_2)
                .build()
        }
    }
}

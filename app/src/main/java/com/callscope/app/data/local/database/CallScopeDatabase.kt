package com.callscope.app.data.local.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.callscope.app.data.local.dao.CallRecordDao
import com.callscope.app.data.local.dao.ContactDao
import com.callscope.app.data.local.dao.SyncMetadataDao
import com.callscope.app.data.local.entity.CallRecordEntity
import com.callscope.app.data.local.entity.ContactEntity
import com.callscope.app.data.local.entity.PhoneNumberMappingEntity
import com.callscope.app.data.local.entity.SyncMetadataEntity

@Database(
    entities = [
        CallRecordEntity::class,
        SyncMetadataEntity::class,
        ContactEntity::class,
        PhoneNumberMappingEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
abstract class CallScopeDatabase : RoomDatabase() {

    abstract fun callRecordDao(): CallRecordDao

    abstract fun syncMetadataDao(): SyncMetadataDao

    abstract fun contactDao(): ContactDao

    companion object {
        const val DATABASE_NAME = "callscope_archive.db"

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE sync_metadata ADD COLUMN last_sync_trigger TEXT")
                db.execSQL("ALTER TABLE sync_metadata ADD COLUMN consecutive_failure_count INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `contacts` (`lookup_key` TEXT NOT NULL, `display_name` TEXT NOT NULL, `last_updated_ms` INTEGER NOT NULL, PRIMARY KEY(`lookup_key`))"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `phone_number_mappings` (`number_key` TEXT NOT NULL, `contact_lookup_key` TEXT NOT NULL, `raw_number` TEXT NOT NULL, `label` TEXT, PRIMARY KEY(`number_key`))"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_phone_number_mappings_contact_lookup_key` ON `phone_number_mappings` (`contact_lookup_key`)"
                )
            }
        }

        fun create(context: Context): CallScopeDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                CallScopeDatabase::class.java,
                DATABASE_NAME,
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()
        }
    }
}

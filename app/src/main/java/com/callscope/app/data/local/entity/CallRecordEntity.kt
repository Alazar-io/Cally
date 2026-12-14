package com.callscope.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "call_records",
    indices = [
        Index(value = ["dedup_key"], unique = true),
        Index(value = ["base_fingerprint"]),
        Index(value = ["date_epoch_ms"]),
        Index(value = ["provider_call_id"]),
    ],
)
data class CallRecordEntity(
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "id")
    val id: Long = 0L,
    @ColumnInfo(name = "provider_call_id")
    val providerCallId: Long?,
    @ColumnInfo(name = "base_fingerprint")
    val baseFingerprint: String,
    @ColumnInfo(name = "dedup_key")
    val dedupKey: String,
    @ColumnInfo(name = "collision_ordinal")
    val collisionOrdinal: Int = 1,
    @ColumnInfo(name = "date_epoch_ms")
    val dateEpochMs: Long,
    @ColumnInfo(name = "raw_number")
    val rawNumber: String,
    @ColumnInfo(name = "normalized_number")
    val normalizedNumber: String?,
    @ColumnInfo(name = "country_iso")
    val countryIso: String?,
    @ColumnInfo(name = "call_type")
    val callType: Int,
    @ColumnInfo(name = "duration_seconds")
    val durationSeconds: Long,
    @ColumnInfo(name = "cached_name")
    val cachedName: String?,
    @ColumnInfo(name = "phone_account_id")
    val phoneAccountId: String?,
    @ColumnInfo(name = "phone_account_component_name")
    val phoneAccountComponentName: String?,
    @ColumnInfo(name = "features_mask")
    val featuresMask: Int,
    @ColumnInfo(name = "origin_classification")
    val originClassification: String,
    @ColumnInfo(name = "is_read")
    val isRead: Boolean,
    @ColumnInfo(name = "provider_last_modified_ms")
    val providerLastModifiedMs: Long,
    @ColumnInfo(name = "first_seen_epoch_ms")
    val firstSeenEpochMs: Long,
    @ColumnInfo(name = "last_synced_epoch_ms")
    val lastSyncedEpochMs: Long,
)

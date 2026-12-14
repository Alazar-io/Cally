package com.callscope.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "phone_number_mappings",
    indices = [
        Index(value = ["contact_lookup_key"]),
    ],
)
data class PhoneNumberMappingEntity(
    @PrimaryKey
    @ColumnInfo(name = "number_key")
    val numberKey: String,
    @ColumnInfo(name = "contact_lookup_key")
    val contactLookupKey: String,
    @ColumnInfo(name = "raw_number")
    val rawNumber: String,
    @ColumnInfo(name = "label")
    val label: String?,
)

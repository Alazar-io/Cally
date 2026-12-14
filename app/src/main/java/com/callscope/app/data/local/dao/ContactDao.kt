package com.callscope.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.callscope.app.data.local.entity.ContactEntity
import com.callscope.app.data.local.entity.PhoneNumberMappingEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ContactDao {

    @Query("SELECT * FROM contacts ORDER BY display_name ASC")
    fun observeAllContacts(): Flow<List<ContactEntity>>

    @Query("SELECT * FROM phone_number_mappings")
    fun observeAllMappings(): Flow<List<PhoneNumberMappingEntity>>

    @Query("DELETE FROM phone_number_mappings")
    suspend fun clearMappings()

    @Query("DELETE FROM contacts")
    suspend fun clearContacts()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertContacts(contacts: List<ContactEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMappings(mappings: List<PhoneNumberMappingEntity>)

    @Query("SELECT COUNT(*) FROM contacts")
    suspend fun countContacts(): Int
}

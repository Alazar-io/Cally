package com.callscope.app.data.repository

import androidx.room.withTransaction
import com.callscope.app.data.local.database.CallScopeDatabase
import com.callscope.app.data.local.entity.ContactEntity
import com.callscope.app.data.local.entity.PhoneNumberMappingEntity
import com.callscope.app.data.platform.contacts.ContactsDataSource
import com.callscope.app.data.platform.contacts.ContactsReadResult
import com.callscope.app.domain.repository.ContactDirectorySnapshot
import com.callscope.app.domain.repository.ContactsRepository
import com.callscope.app.domain.repository.ContactsSyncResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class RoomContactsRepository(
    private val database: CallScopeDatabase,
    private val dataSource: ContactsDataSource,
    private val clockEpochMs: () -> Long = { System.currentTimeMillis() },
) : ContactsRepository {

    private val contactDao = database.contactDao()
    private val refreshMutex = Mutex()

    override fun observeDirectory(): Flow<ContactDirectorySnapshot> {
        return combine(
            contactDao.observeAllContacts(),
            contactDao.observeAllMappings(),
        ) { contacts, mappings ->
            val namesByKey = contacts.associate { it.lookupKey to it.displayName }
            val lookupByNum = mappings.associate { it.numberKey to it.contactLookupKey }
            val numbersByLookup = mappings
                .groupBy { it.contactLookupKey }
                .mapValues { (_, list) -> list.map { it.rawNumber }.distinct() }
            ContactDirectorySnapshot(
                namesByLookupKey = namesByKey,
                lookupKeyByNumberKey = lookupByNum,
                numbersByLookupKey = numbersByLookup,
            )
        }
    }

    override suspend fun refreshFromSystemContacts(): ContactsSyncResult = refreshMutex.withLock {
        when (val result = dataSource.readAllPhoneNumbers()) {
            is ContactsReadResult.PermissionMissing -> ContactsSyncResult.PermissionMissing
            is ContactsReadResult.Error -> ContactsSyncResult.Error(result.message)
            is ContactsReadResult.Success -> {
                val now = clockEpochMs()
                val contactEntities = result.entries
                    .groupBy { it.lookupKey }
                    .map { (lookupKey, items) ->
                        ContactEntity(
                            lookupKey = lookupKey,
                            displayName = items.first().displayName,
                            lastUpdatedMs = now,
                        )
                    }
                val mappingEntities = result.entries
                    .distinctBy { it.numberKey }
                    .map { entry ->
                        PhoneNumberMappingEntity(
                            numberKey = entry.numberKey,
                            contactLookupKey = entry.lookupKey,
                            rawNumber = entry.rawNumber,
                            label = entry.label,
                        )
                    }

                database.withTransaction {
                    contactDao.clearMappings()
                    contactDao.clearContacts()
                    if (contactEntities.isNotEmpty()) {
                        contactDao.insertContacts(contactEntities)
                    }
                    if (mappingEntities.isNotEmpty()) {
                        contactDao.insertMappings(mappingEntities)
                    }
                }
                ContactsSyncResult.Success(
                    contactsCount = contactEntities.size,
                    mappingsCount = mappingEntities.size,
                )
            }
        }
    }
}

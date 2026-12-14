package com.callscope.app.domain.repository

import kotlinx.coroutines.flow.Flow

data class ContactDirectorySnapshot(
    val namesByLookupKey: Map<String, String> = emptyMap(),
    val lookupKeyByNumberKey: Map<String, String> = emptyMap(),
    val numbersByLookupKey: Map<String, List<String>> = emptyMap(),
)

sealed interface ContactsSyncResult {
    data class Success(val contactsCount: Int, val mappingsCount: Int) : ContactsSyncResult
    data object PermissionMissing : ContactsSyncResult
    data class Error(val message: String) : ContactsSyncResult
}

interface ContactsRepository {
    fun observeDirectory(): Flow<ContactDirectorySnapshot>
    suspend fun refreshFromSystemContacts(): ContactsSyncResult
}

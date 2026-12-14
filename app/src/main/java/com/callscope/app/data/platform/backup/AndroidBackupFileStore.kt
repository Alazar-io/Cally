package com.callscope.app.data.platform.backup

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

interface BackupFileStore {
    suspend fun writeText(uri: Uri, content: String): Result<Unit>
    suspend fun readText(uri: Uri): Result<String>
}

class AndroidBackupFileStore(
    context: Context,
) : BackupFileStore {

    private val contentResolver = context.applicationContext.contentResolver

    override suspend fun writeText(uri: Uri, content: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val stream = contentResolver.openOutputStream(uri, "wt")
                ?: contentResolver.openOutputStream(uri)
                ?: error("Unable to open destination file for writing.")
            stream.use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
                out.flush()
            }
        }
    }

    override suspend fun readText(uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val stream = contentResolver.openInputStream(uri)
                ?: error("Unable to open backup file for reading.")
            stream.use { input ->
                input.readBytes().toString(Charsets.UTF_8)
            }
        }
    }
}

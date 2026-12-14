package com.callscope.app.domain.backup

import java.security.MessageDigest

/**
 * Pure Kotlin versioned backup encoder/decoder with deterministic SHA-256 payload integrity
 * validation and zero Android framework JSON dependencies.
 */
object BackupCodec {

    fun buildDocument(
        records: List<BackupCallRecord>,
        exportedAtEpochMs: Long,
    ): BackupDocument {
        return BackupDocument(
            appId = BACKUP_APP_ID,
            formatVersion = CURRENT_BACKUP_FORMAT_VERSION,
            exportedAtEpochMs = exportedAtEpochMs,
            recordCount = records.size,
            payloadSha256 = computePayloadDigest(records),
            records = records,
        )
    }

    fun encode(document: BackupDocument): String {
        val sb = StringBuilder(document.records.size * 220 + 256)
        sb.append("{\n")
        sb.append("  \"appId\": "); appendJsonString(sb, document.appId); sb.append(",\n")
        sb.append("  \"formatVersion\": ").append(document.formatVersion).append(",\n")
        sb.append("  \"exportedAtEpochMs\": ").append(document.exportedAtEpochMs).append(",\n")
        sb.append("  \"recordCount\": ").append(document.recordCount).append(",\n")
        sb.append("  \"payloadSha256\": "); appendJsonString(sb, document.payloadSha256); sb.append(",\n")
        sb.append("  \"records\": [")
        if (document.records.isNotEmpty()) {
            sb.append('\n')
            document.records.forEachIndexed { index, record ->
                sb.append("    {")
                sb.append("\"providerCallId\": ").append(record.providerCallId?.toString() ?: "null").append(", ")
                sb.append("\"baseFingerprint\": "); appendJsonString(sb, record.baseFingerprint); sb.append(", ")
                sb.append("\"dedupKey\": "); appendJsonString(sb, record.dedupKey); sb.append(", ")
                sb.append("\"collisionOrdinal\": ").append(record.collisionOrdinal).append(", ")
                sb.append("\"dateEpochMs\": ").append(record.dateEpochMs).append(", ")
                sb.append("\"rawNumber\": "); appendJsonString(sb, record.rawNumber); sb.append(", ")
                sb.append("\"normalizedNumber\": "); appendNullableJsonString(sb, record.normalizedNumber); sb.append(", ")
                sb.append("\"countryIso\": "); appendNullableJsonString(sb, record.countryIso); sb.append(", ")
                sb.append("\"callType\": ").append(record.callType).append(", ")
                sb.append("\"durationSeconds\": ").append(record.durationSeconds).append(", ")
                sb.append("\"cachedName\": "); appendNullableJsonString(sb, record.cachedName); sb.append(", ")
                sb.append("\"phoneAccountId\": "); appendNullableJsonString(sb, record.phoneAccountId); sb.append(", ")
                sb.append("\"phoneAccountComponentName\": "); appendNullableJsonString(sb, record.phoneAccountComponentName); sb.append(", ")
                sb.append("\"featuresMask\": ").append(record.featuresMask).append(", ")
                sb.append("\"originClassification\": "); appendJsonString(sb, record.originClassification); sb.append(", ")
                sb.append("\"isRead\": ").append(record.isRead).append(", ")
                sb.append("\"providerLastModifiedMs\": ").append(record.providerLastModifiedMs).append(", ")
                sb.append("\"firstSeenEpochMs\": ").append(record.firstSeenEpochMs).append(", ")
                sb.append("\"lastSyncedEpochMs\": ").append(record.lastSyncedEpochMs)
                sb.append("}")
                if (index < document.records.lastIndex) sb.append(',')
                sb.append('\n')
            }
            sb.append("  ")
        }
        sb.append("]\n")
        sb.append("}\n")
        return sb.toString()
    }

    fun decodeAndValidate(rawJson: String): BackupParseResult {
        val root = try {
            val parsed = MiniJsonParser(rawJson).parseRoot()
            parsed as? Map<*, *> ?: return BackupParseResult.Invalid("Backup file root must be a JSON object.")
        } catch (e: IllegalArgumentException) {
            return BackupParseResult.Invalid("Invalid JSON structure: ${e.message ?: "malformed"}")
        }

        val appId = root["appId"] as? String
            ?: return BackupParseResult.Invalid("Missing appId header in backup file.")
        if (appId != BACKUP_APP_ID) {
            return BackupParseResult.Invalid("Unrecognized backup appId: $appId")
        }

        val formatVersion = (root["formatVersion"] as? Long)?.toInt()
            ?: return BackupParseResult.Invalid("Missing or invalid formatVersion.")
        if (formatVersion <= 0) {
            return BackupParseResult.Invalid("Invalid backup formatVersion: $formatVersion")
        }
        if (formatVersion > CURRENT_BACKUP_FORMAT_VERSION) {
            return BackupParseResult.UnsupportedVersion(formatVersion)
        }

        val exportedAtEpochMs = (root["exportedAtEpochMs"] as? Long)
            ?: return BackupParseResult.Invalid("Missing or invalid exportedAtEpochMs.")
        val declaredCount = (root["recordCount"] as? Long)?.toInt()
            ?: return BackupParseResult.Invalid("Missing or invalid recordCount.")
        val payloadSha256 = root["payloadSha256"] as? String
            ?: return BackupParseResult.Invalid("Missing payloadSha256 integrity checksum.")
        val rawRecords = root["records"] as? List<*>
            ?: return BackupParseResult.Invalid("Missing records array.")

        if (declaredCount != rawRecords.size) {
            return BackupParseResult.Invalid(
                "Backup record count mismatch (declared $declaredCount, found ${rawRecords.size})."
            )
        }

        val parsedRecords = ArrayList<BackupCallRecord>(rawRecords.size)
        for ((index, item) in rawRecords.withIndex()) {
            val map = item as? Map<*, *>
                ?: return BackupParseResult.Invalid("Record #$index is not a JSON object.")
            val record = parseRecord(map, index)
                ?: return BackupParseResult.Invalid("Record #$index is missing required fields or has invalid values.")
            parsedRecords.add(record)
        }

        val computedDigest = computePayloadDigest(parsedRecords)
        if (!computedDigest.equals(payloadSha256.trim(), ignoreCase = true)) {
            return BackupParseResult.Invalid(
                "Backup integrity verification failed (SHA-256 checksum mismatch). File may be corrupted or modified."
            )
        }

        return BackupParseResult.Valid(
            BackupDocument(
                appId = appId,
                formatVersion = formatVersion,
                exportedAtEpochMs = exportedAtEpochMs,
                recordCount = declaredCount,
                payloadSha256 = computedDigest,
                records = parsedRecords,
            )
        )
    }

    fun computePayloadDigest(records: List<BackupCallRecord>): String {
        val digest = MessageDigest.getInstance("SHA-256")
        for (record in records) {
            val canonicalLine = listOf(
                record.providerCallId?.toString() ?: "",
                record.baseFingerprint,
                record.dedupKey,
                record.collisionOrdinal.toString(),
                record.dateEpochMs.toString(),
                record.rawNumber,
                record.normalizedNumber ?: "",
                record.countryIso ?: "",
                record.callType.toString(),
                record.durationSeconds.toString(),
                record.cachedName ?: "",
                record.phoneAccountId ?: "",
                record.phoneAccountComponentName ?: "",
                record.featuresMask.toString(),
                record.originClassification,
                record.isRead.toString(),
                record.providerLastModifiedMs.toString(),
                record.firstSeenEpochMs.toString(),
                record.lastSyncedEpochMs.toString(),
            ).joinToString(separator = "\u001F")
            digest.update(canonicalLine.toByteArray(Charsets.UTF_8))
            digest.update('\n'.code.toByte())
        }
        return digest.digest().joinToString(separator = "") { "%02x".format(it) }
    }

    private fun parseRecord(map: Map<*, *>, @Suppress("UNUSED_PARAMETER") index: Int): BackupCallRecord? {
        val baseFingerprint = (map["baseFingerprint"] as? String)?.takeIf { it.isNotBlank() } ?: return null
        val dedupKey = (map["dedupKey"] as? String)?.takeIf { it.isNotBlank() } ?: return null
        val collisionOrdinal = (map["collisionOrdinal"] as? Long)?.toInt()?.takeIf { it >= 1 } ?: return null
        val dateEpochMs = (map["dateEpochMs"] as? Long)?.takeIf { it >= 0L } ?: return null
        val rawNumber = (map["rawNumber"] as? String) ?: return null
        val callType = (map["callType"] as? Long)?.toInt() ?: return null
        val durationSeconds = (map["durationSeconds"] as? Long)?.takeIf { it >= 0L } ?: return null
        val featuresMask = (map["featuresMask"] as? Long)?.toInt() ?: return null
        val originClassification = (map["originClassification"] as? String)?.takeIf { it.isNotBlank() } ?: return null
        val isRead = (map["isRead"] as? Boolean) ?: return null
        val providerLastModifiedMs = (map["providerLastModifiedMs"] as? Long) ?: return null
        val firstSeenEpochMs = (map["firstSeenEpochMs"] as? Long) ?: return null
        val lastSyncedEpochMs = (map["lastSyncedEpochMs"] as? Long) ?: return null

        val providerCallId = when (val rawId = map["providerCallId"]) {
            null -> null
            is Long -> rawId
            else -> return null
        }

        return BackupCallRecord(
            providerCallId = providerCallId,
            baseFingerprint = baseFingerprint,
            dedupKey = dedupKey,
            collisionOrdinal = collisionOrdinal,
            dateEpochMs = dateEpochMs,
            rawNumber = rawNumber,
            normalizedNumber = map["normalizedNumber"] as? String,
            countryIso = map["countryIso"] as? String,
            callType = callType,
            durationSeconds = durationSeconds,
            cachedName = map["cachedName"] as? String,
            phoneAccountId = map["phoneAccountId"] as? String,
            phoneAccountComponentName = map["phoneAccountComponentName"] as? String,
            featuresMask = featuresMask,
            originClassification = originClassification,
            isRead = isRead,
            providerLastModifiedMs = providerLastModifiedMs,
            firstSeenEpochMs = firstSeenEpochMs,
            lastSyncedEpochMs = lastSyncedEpochMs,
        )
    }

    private fun appendNullableJsonString(sb: StringBuilder, value: String?) {
        if (value == null) sb.append("null") else appendJsonString(sb, value)
    }

    private fun appendJsonString(sb: StringBuilder, value: String) {
        sb.append('"')
        for (ch in value) {
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (ch.code < 0x20) {
                        sb.append("\\u%04x".format(ch.code))
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        sb.append('"')
    }
}

private class MiniJsonParser(private val input: String) {
    private var pos = 0

    fun parseRoot(): Any? {
        skipWhitespace()
        val value = parseValue()
        skipWhitespace()
        if (pos < input.length) {
            throw IllegalArgumentException("Unexpected trailing character at index $pos")
        }
        return value
    }

    private fun parseValue(): Any? {
        skipWhitespace()
        if (pos >= input.length) throw IllegalArgumentException("Unexpected end of JSON input")
        return when (val ch = input[pos]) {
            '{' -> parseObject()
            '[' -> parseArray()
            '"' -> parseString()
            't' -> { expectLiteral("true"); true }
            'f' -> { expectLiteral("false"); false }
            'n' -> { expectLiteral("null"); null }
            '-', in '0'..'9' -> parseLongNumber()
            else -> throw IllegalArgumentException("Unexpected token '$ch' at index $pos")
        }
    }

    private fun parseObject(): Map<String, Any?> {
        pos++ // '{'
        val result = linkedMapOf<String, Any?>()
        skipWhitespace()
        if (pos < input.length && input[pos] == '}') {
            pos++
            return result
        }
        while (true) {
            skipWhitespace()
            if (pos >= input.length || input[pos] != '"') {
                throw IllegalArgumentException("Expected string key at index $pos")
            }
            val key = parseString()
            skipWhitespace()
            if (pos >= input.length || input[pos] != ':') {
                throw IllegalArgumentException("Expected ':' after key at index $pos")
            }
            pos++
            val value = parseValue()
            result[key] = value
            skipWhitespace()
            if (pos >= input.length) throw IllegalArgumentException("Unterminated object")
            when (input[pos]) {
                ',' -> pos++
                '}' -> { pos++; return result }
                else -> throw IllegalArgumentException("Expected ',' or '}' at index $pos")
            }
        }
    }

    private fun parseArray(): List<Any?> {
        pos++ // '['
        val list = mutableListOf<Any?>()
        skipWhitespace()
        if (pos < input.length && input[pos] == ']') {
            pos++
            return list
        }
        while (true) {
            list.add(parseValue())
            skipWhitespace()
            if (pos >= input.length) throw IllegalArgumentException("Unterminated array")
            when (input[pos]) {
                ',' -> pos++
                ']' -> { pos++; return list }
                else -> throw IllegalArgumentException("Expected ',' or ']' at index $pos")
            }
        }
    }

    private fun parseString(): String {
        pos++ // opening '"'
        val sb = StringBuilder()
        while (pos < input.length) {
            val ch = input[pos++]
            when (ch) {
                '"' -> return sb.toString()
                '\\' -> {
                    if (pos >= input.length) throw IllegalArgumentException("Unterminated escape")
                    when (val esc = input[pos++]) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (pos + 4 > input.length) throw IllegalArgumentException("Invalid unicode escape")
                            val hex = input.substring(pos, pos + 4)
                            sb.append(hex.toInt(16).toChar())
                            pos += 4
                        }
                        else -> throw IllegalArgumentException("Invalid escape '\\$esc'")
                    }
                }
                else -> sb.append(ch)
            }
        }
        throw IllegalArgumentException("Unterminated string literal")
    }

    private fun parseLongNumber(): Long {
        val start = pos
        if (input[pos] == '-') pos++
        if (pos >= input.length || !input[pos].isDigit()) {
            throw IllegalArgumentException("Invalid number at index $start")
        }
        while (pos < input.length && input[pos].isDigit()) pos++
        val token = input.substring(start, pos)
        return token.toLongOrNull() ?: throw IllegalArgumentException("Number out of range: $token")
    }

    private fun expectLiteral(literal: String) {
        if (!input.startsWith(literal, pos)) {
            throw IllegalArgumentException("Expected '$literal' at index $pos")
        }
        pos += literal.length
    }

    private fun skipWhitespace() {
        while (pos < input.length && input[pos].isWhitespace()) pos++
    }
}

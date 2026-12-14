package com.callscope.app.data.repository

import com.callscope.app.data.local.entity.CallRecordEntity
import com.callscope.app.data.platform.calllog.CallClassificationInspector
import com.callscope.app.data.platform.calllog.ProviderCallRow
import java.security.MessageDigest

/**
 * Computes deterministic fingerprints and resolves record identity/collisions without losing
 * legitimate duplicate-timestamp records or creating duplicate rows across repeated imports.
 */
object CallIdentityResolver {

    fun computeBaseFingerprint(row: ProviderCallRow): String {
        val payload = buildString {
            append(row.dateEpochMs)
            append('|')
            append(row.rawNumber)
            append('|')
            append(row.callType)
            append('|')
            append(row.durationSeconds)
            append('|')
            append(row.phoneAccountComponentName.orEmpty())
            append('|')
            append(row.phoneAccountId.orEmpty())
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray(Charsets.UTF_8))
        return digest.joinToString(separator = "") { byte -> "%02x".format(byte) }
    }

    fun formatDedupKey(baseFingerprint: String, collisionOrdinal: Int): String {
        return if (collisionOrdinal <= 1) {
            baseFingerprint
        } else {
            "$baseFingerprint#$collisionOrdinal"
        }
    }

    /**
     * Selects an existing entity matching [row] when one represents the same call, or returns null
     * along with the next available [collisionOrdinal] when a new row must be inserted.
     */
    fun resolveMatchOrNextOrdinal(
        row: ProviderCallRow,
        providerIdentityMatch: CallRecordEntity?,
        sameFingerprintCandidates: List<CallRecordEntity>,
        claimedLocalIdsInRun: Set<Long>,
    ): ResolutionDecision {
        if (providerIdentityMatch != null) {
            return if (providerIdentityMatch.id !in claimedLocalIdsInRun) {
                ResolutionDecision.Match(providerIdentityMatch)
            } else {
                // Same provider identity was already processed in this run; skip without inserting duplicate.
                ResolutionDecision.AlreadyProcessedInRun
            }
        }

        val unclaimedMatch = sameFingerprintCandidates.firstOrNull { candidate ->
            candidate.id !in claimedLocalIdsInRun &&
                (candidate.providerCallId == null || candidate.providerCallId == row.providerCallId)
        } ?: sameFingerprintCandidates.firstOrNull { candidate ->
            candidate.id !in claimedLocalIdsInRun
        }
        if (unclaimedMatch != null) {
            return ResolutionDecision.Match(unclaimedMatch)
        }

        val nextOrdinal = allocateNextAvailableOrdinal(sameFingerprintCandidates)
        return ResolutionDecision.InsertNew(collisionOrdinal = nextOrdinal)
    }

    fun allocateNextAvailableOrdinal(
        sameFingerprintCandidates: List<CallRecordEntity>,
        excludeEntityId: Long? = null,
    ): Int {
        val usedOrdinals = sameFingerprintCandidates
            .filter { excludeEntityId == null || it.id != excludeEntityId }
            .map { it.collisionOrdinal }
            .toSet()
        var nextOrdinal = 1
        while (nextOrdinal in usedOrdinals) {
            nextOrdinal++
        }
        return nextOrdinal
    }

    fun hasMutableChanges(existing: CallRecordEntity, incoming: ProviderCallRow, newBaseFingerprint: String): Boolean {
        val originName = CallClassificationInspector.classifyOrigin(incoming.phoneAccountComponentName).name
        return existing.providerCallId != incoming.providerCallId ||
            existing.baseFingerprint != newBaseFingerprint ||
            existing.normalizedNumber != incoming.normalizedNumber ||
            existing.countryIso != incoming.countryIso ||
            existing.callType != incoming.callType ||
            existing.durationSeconds != incoming.durationSeconds ||
            existing.cachedName != incoming.cachedName ||
            existing.phoneAccountId != incoming.phoneAccountId ||
            existing.phoneAccountComponentName != incoming.phoneAccountComponentName ||
            existing.featuresMask != incoming.featuresMask ||
            existing.originClassification != originName ||
            existing.isRead != incoming.isRead ||
            existing.providerLastModifiedMs != incoming.providerLastModifiedMs
    }

    sealed interface ResolutionDecision {
        data class Match(val existing: CallRecordEntity) : ResolutionDecision
        data object AlreadyProcessedInRun : ResolutionDecision
        data class InsertNew(val collisionOrdinal: Int) : ResolutionDecision
    }
}

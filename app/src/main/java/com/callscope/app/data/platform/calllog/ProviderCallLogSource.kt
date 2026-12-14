package com.callscope.app.data.platform.calllog

interface ProviderCallLogSource {
    suspend fun readBatch(
        anchor: CallLogPageAnchor?,
        batchSize: Int,
        modifiedOrDateSinceMs: Long? = null,
    ): ProviderBatchResult
}

package com.callscope.app.data.platform.calllog

/**
 * Abstraction for reading a bounded sample of system call-log records in Milestone 0.
 */
interface CallLogReader {
    suspend fun readSample(limit: Int = DEFAULT_SAMPLE_LIMIT): CallLogSampleResult

    companion object {
        const val DEFAULT_SAMPLE_LIMIT = 25
    }
}

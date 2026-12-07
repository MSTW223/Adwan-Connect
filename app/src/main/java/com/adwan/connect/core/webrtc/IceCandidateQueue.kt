package com.adwan.connect.core.webrtc

data class QueuedIceCandidate(
    val sdpMid: String,
    val sdpMLineIndex: Int,
    val sdp: String
) {
    val dedupKey: String get() = "$sdpMid|$sdpMLineIndex|$sdp"
}

enum class IceEnqueueOutcome {
    APPLIED,
    QUEUED,
    DUPLICATE_IGNORED,
    STALE_IGNORED
}

/**
 * Thread-safe, per-call and per-PeerConnection-generation ICE candidate buffer.
 * Guarantees ordered flushing after setRemoteDescription, deduplication, and stale-generation isolation.
 */
class IceCandidateQueue {

    private val lock = Any()
    private var activeCallId: String = ""
    private var activeGeneration: Long = 0L
    private var remoteDescriptionReady: Boolean = false
    private val pendingQueue = ArrayList<QueuedIceCandidate>()
    private val seenKeys = HashSet<String>()

    fun beginSession(callId: String): Long = synchronized(lock) {
        activeCallId = callId
        activeGeneration++
        remoteDescriptionReady = false
        pendingQueue.clear()
        seenKeys.clear()
        activeGeneration
    }

    fun beginRestart(callId: String): Long = synchronized(lock) {
        if (activeCallId != callId) {
            activeCallId = callId
        }
        activeGeneration++
        remoteDescriptionReady = false
        pendingQueue.clear()
        seenKeys.clear()
        activeGeneration
    }

    fun currentGeneration(): Long = synchronized(lock) { activeGeneration }

    fun pendingCount(): Int = synchronized(lock) { pendingQueue.size }

    fun isRemoteDescriptionReady(): Boolean = synchronized(lock) { remoteDescriptionReady }

    fun enqueueOrApply(
        callId: String,
        generation: Long,
        candidate: QueuedIceCandidate,
        applyImmediately: (QueuedIceCandidate) -> Boolean
    ): IceEnqueueOutcome {
        val shouldApplyNow: Boolean
        synchronized(lock) {
            if (activeCallId.isNotEmpty() && callId.isNotEmpty() && callId != activeCallId) {
                return IceEnqueueOutcome.STALE_IGNORED
            }
            if (generation != activeGeneration) {
                return IceEnqueueOutcome.STALE_IGNORED
            }
            if (!seenKeys.add(candidate.dedupKey)) {
                return IceEnqueueOutcome.DUPLICATE_IGNORED
            }
            if (remoteDescriptionReady) {
                shouldApplyNow = true
            } else {
                pendingQueue.add(candidate)
                shouldApplyNow = false
            }
        }
        if (!shouldApplyNow) {
            return IceEnqueueOutcome.QUEUED
        }
        val applied = runCatching { applyImmediately(candidate) }.getOrDefault(false)
        if (!applied) {
            synchronized(lock) {
                if (generation == activeGeneration && !remoteDescriptionReady) {
                    pendingQueue.add(candidate)
                    return IceEnqueueOutcome.QUEUED
                }
            }
        }
        return IceEnqueueOutcome.APPLIED
    }

    fun flushOnRemoteDescriptionSet(
        callId: String,
        generation: Long,
        applyCandidate: (QueuedIceCandidate) -> Boolean
    ): Int {
        val snapshot: List<QueuedIceCandidate> = synchronized(lock) {
            if (activeCallId.isNotEmpty() && callId.isNotEmpty() && callId != activeCallId) {
                return 0
            }
            if (generation != activeGeneration) {
                return 0
            }
            remoteDescriptionReady = true
            if (pendingQueue.isEmpty()) {
                emptyList()
            } else {
                pendingQueue.toList().also { pendingQueue.clear() }
            }
        }
        var appliedCount = 0
        for (candidate in snapshot) {
            val ok = runCatching { applyCandidate(candidate) }.getOrDefault(false)
            if (ok) appliedCount++
        }
        return appliedCount
    }

    fun clear() = synchronized(lock) {
        activeCallId = ""
        activeGeneration++
        remoteDescriptionReady = false
        pendingQueue.clear()
        seenKeys.clear()
    }
}

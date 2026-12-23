package io.github.markovcd.capynib.core.sync

import io.github.markovcd.capynib.core.memos.SyncFailure
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Runs one sync at a time, when asked. A request made while typing waits [typingDelay] and takes
 * every request made meanwhile with it, so a note syncs about once per [typingDelay] while being
 * written. Typing sends the edits alone ([SyncEngine.syncEdits]) while every memo was listed within
 * [fullSyncEvery]. A failed sync is retried after each of [retryDelays] in turn, except when the server
 * refused the token, which only the user can fix.
 */
class SyncScheduler(
    private val scope: CoroutineScope,
    private val clock: () -> Long,
    private val typingDelay: Duration = 1.seconds,
    private val retryDelays: List<Duration> = listOf(5.seconds, 15.seconds, 1.minutes, 5.minutes),
    private val fullSyncEvery: Duration = 5.minutes,
    private val engine: () -> SyncEngine?,
) {
    private val requests = Channel<Request>(Channel.UNLIMITED)
    private val mutableStatus = MutableStateFlow<SyncStatus>(if (engine() == null) SyncStatus.Local else SyncStatus.Waiting)
    private val running = Mutex()
    private var retry: Job? = null
    private var failures = 0

    /** When a sync last listed every memo and nothing has failed since. */
    private var fullSyncAt: Long? = null

    val status: StateFlow<SyncStatus> = mutableStatus.asStateFlow()

    init {
        scope.launch {
            for (request in requests) {
                if (!request.immediate) delay(typingDelay)
                var full = request.full
                while (true) full = (requests.tryReceive().getOrNull() ?: break).full || full
                run(full)
            }
        }
    }

    /** Asks for a sync: [immediate] for an explicit request, otherwise after the typing delay; [full] to hear of every change on the server. */
    fun requestSync(immediate: Boolean = false, full: Boolean = immediate) {
        requests.trySend(Request(immediate, full))
    }

    /** Syncs now, after any sync already running, and returns how it ended. For background work. */
    suspend fun syncNow(): SyncStatus {
        run(full = true)
        return status.value
    }

    private suspend fun run(full: Boolean) = running.withLock {
        retry?.cancel()
        val current = engine()
        if (current == null) {
            mutableStatus.value = SyncStatus.Local
            return@withLock
        }
        mutableStatus.value = SyncStatus.Syncing
        val listing = full || !listedLately()
        val report = if (listing) current.sync() else current.syncEdits()
        val failure = report.failure
        // A refusal comes after the listing; any other failure may have come before it.
        if (failure != null && report.refused == 0) fullSyncAt = null else if (listing) fullSyncAt = clock()
        if (failure == null) {
            failures = 0
            mutableStatus.value = SyncStatus.Synced(clock())
            return@withLock
        }
        mutableStatus.value = SyncStatus.Failed(failure, clock())
        if (failure !is SyncFailure.Unauthorized && retryDelays.isNotEmpty()) {
            val wait = retryDelays[minOf(failures, retryDelays.lastIndex)]
            failures++
            retry = scope.launch {
                delay(wait)
                requestSync(immediate = true, full = false)
            }
        }
    }

    private fun listedLately(): Boolean = fullSyncAt?.let { clock() - it in 0..<fullSyncEvery.inWholeMilliseconds } ?: false

    private data class Request(val immediate: Boolean, val full: Boolean)
}

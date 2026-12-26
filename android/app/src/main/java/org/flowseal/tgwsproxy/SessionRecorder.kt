package org.flowseal.tgwsproxy

/**
 * Measures one proxy session for the "Last session" card. The core's counters run for the whole
 * process (they are not reset on start), so a session is the difference from a baseline taken at
 * the same moment as the start time. [ProxyService] owns it: the UI may not be open.
 * A core restart inside a session (new settings, watchdog) does not end it.
 */
class SessionRecorder {
    private var open = false
    private var startedAt = 0L
    private var baseBytes = 0L
    private var baseErrors = 0

    /** [now] is a monotonic clock in ms. Ignored while a session is already open. */
    @Synchronized
    fun begin(now: Long, stats: CoreStats) {
        if (open) return
        open = true
        startedAt = now
        baseBytes = stats.down + stats.up
        baseErrors = stats.errors
    }

    /** Hands the session so far to [save]; does nothing when none is open. */
    @Synchronized
    fun checkpoint(now: Long, stats: CoreStats, save: (LastSession) -> Unit) {
        if (!open) return
        save(LastSession(now - startedAt, stats.down + stats.up - baseBytes, stats.errors - baseErrors))
    }

    /** Saves the final figures and closes the session. */
    @Synchronized
    fun end(now: Long, stats: CoreStats, save: (LastSession) -> Unit) {
        checkpoint(now, stats, save)
        open = false
    }
}

package app.yorin.server

import java.util.Optional

/**
 * Exits the server when the app that started it is gone, so a hard kill of the app (SIGKILL, a crash, `tauri dev`
 * killing it) never leaves the server listening. The parent counts as gone when its process no longer exists, or
 * when this process was handed to another parent (a different start time means the pid was reused).
 */
object ParentWatch {
    fun isGone(parentPid: Long, parent: Optional<ProcessHandle> = ProcessHandle.of(parentPid), startedAt: Optional<java.time.Instant>? = null): Boolean {
        val handle = parent.orElse(null) ?: return true
        if (!handle.isAlive) return true
        val expected = startedAt?.orElse(null) ?: return false
        val actual = handle.info().startInstant().orElse(null) ?: return false
        return actual != expected
    }

    /** Polls every `periodMillis` on a daemon thread; calls `onGone` once. Returns the thread. */
    fun start(parentPid: Long, periodMillis: Long = 1000, onGone: () -> Unit): Thread {
        val startedAt = ProcessHandle.of(parentPid).flatMap { it.info().startInstant() }
        val thread = Thread({
            while (true) {
                if (isGone(parentPid, ProcessHandle.of(parentPid), startedAt)) {
                    onGone()
                    return@Thread
                }
                try {
                    Thread.sleep(periodMillis)
                } catch (_: InterruptedException) {
                    return@Thread
                }
            }
        }, "parent-watch")
        thread.isDaemon = true
        thread.start()
        return thread
    }
}

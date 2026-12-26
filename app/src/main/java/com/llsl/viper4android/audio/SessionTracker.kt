package com.llsl.viper4android.audio

/** Tracks effect lifetimes by audio session, rather than by transient player IDs. Call on one thread. */
internal class SessionTracker(
    private val schedule: (Long, () -> Unit) -> (() -> Unit),
    private val open: (Int, String) -> Unit,
    private val close: (Int) -> Unit,
    private val gracePeriodMs: Long = 2_000,
) {
    private val sessions = mutableMapOf<Int, String>()
    private val pending = mutableMapOf<Int, () -> Unit>()

    // Include sessions in the grace period so filter changes also apply on a quick resume.
    fun snapshot(): Map<Int, String> = sessions.toMap()

    fun update(active: Map<Int, String>) {
        for ((id, packageName) in active) {
            if (id <= 0) continue
            pending.remove(id)?.invoke()
            val previous = sessions[id]
            if (previous != null && packageName.isNotEmpty() && previous != packageName) {
                sessions.remove(id)
                close(id)
            }
            if (id !in sessions) {
                sessions[id] = packageName
                open(id, packageName)
            }
        }
        for (id in sessions.keys.toList()) {
            if (id in active || id in pending) continue
            pending[id] =
                schedule(gracePeriodMs) {
                    pending.remove(id)
                    if (sessions.remove(id) != null) close(id)
                }
        }
    }

    fun clear() {
        pending.values.forEach { it() }
        pending.clear()
        val ids = sessions.keys.toList()
        sessions.clear()
        ids.forEach(close)
    }
}

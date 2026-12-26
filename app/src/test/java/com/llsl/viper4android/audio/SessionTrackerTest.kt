package com.llsl.viper4android.audio

import org.junit.Assert.assertEquals
import org.junit.Test

class SessionTrackerTest {
    private class Fixture {
        class Task(
            val due: Long,
            val action: () -> Unit,
            var cancelled: Boolean = false,
        )

        var now = 0L
        val tasks = mutableListOf<Task>()
        val events = mutableListOf<String>()
        val tracker =
            SessionTracker(
                schedule = { delay, action ->
                    val task = Task(now + delay, action)
                    tasks.add(task)
                    val cancel: () -> Unit = { task.cancelled = true }
                    cancel
                },
                open = { id, pkg -> events.add("open $id $pkg") },
                close = { events.add("close $it") },
            )

        fun advance(milliseconds: Long) {
            now += milliseconds
            val due = tasks.filter { it.due <= now }
            tasks.removeAll(due.toSet())
            due.filterNot { it.cancelled }.forEach { it.action() }
        }
    }

    @Test fun seekReusesSameSessionAndCancelsRelease() {
        val f = Fixture()
        f.tracker.update(mapOf(145 to "youtube"))
        f.tracker.update(emptyMap())
        f.advance(500)
        f.tracker.update(mapOf(145 to "youtube"))
        f.advance(3000)
        assertEquals(listOf("open 145 youtube"), f.events)
    }

    @Test fun releaseRunsOnlyAfterGracePeriod() {
        val f = Fixture()
        f.tracker.update(mapOf(145 to "youtube"))
        f.tracker.update(emptyMap())
        f.advance(1999)
        assertEquals(1, f.events.size)
        f.advance(1)
        assertEquals(listOf("open 145 youtube", "close 145"), f.events)
        f.tracker.update(mapOf(145 to "youtube"))
        assertEquals("open 145 youtube", f.events.last())
        assertEquals(3, f.events.size)
    }

    @Test fun repeatedInactiveSnapshotsDoNotExtendGracePeriod() {
        val f = Fixture()
        f.tracker.update(mapOf(1 to "player"))
        f.tracker.update(emptyMap())
        f.advance(1000)
        f.tracker.update(emptyMap())
        f.advance(1000)
        assertEquals(listOf("open 1 player", "close 1"), f.events)
    }

    @Test fun differentSessionGetsNewEffectWhileOldOneExpires() {
        val f = Fixture()
        f.tracker.update(mapOf(145 to "youtube"))
        f.tracker.update(mapOf(146 to "youtube"))
        assertEquals(listOf("open 145 youtube", "open 146 youtube"), f.events)
        f.advance(2000)
        assertEquals("close 145", f.events.last())
        assertEquals(3, f.events.size)
    }

    @Test fun sameNumberWithDifferentOwnerIsNotReused() {
        val f = Fixture()
        f.tracker.update(mapOf(1 to "first"))
        f.tracker.update(mapOf(1 to "second"))
        assertEquals(listOf("open 1 first", "close 1", "open 1 second"), f.events)
    }

    @Test fun filterSnapshotRetainsSessionsUntilRelease() {
        val f = Fixture()
        val active = mapOf(1 to "player")
        f.tracker.update(active)
        f.tracker.update(emptyMap())
        val snapshot = f.tracker.snapshot()
        f.advance(2000)
        assertEquals(active, snapshot)
        assertEquals(emptyMap<Int, String>(), f.tracker.snapshot())
    }

    @Test fun filterIsReappliedWhenPackageBecomesKnown() {
        val f = Fixture()
        f.tracker.update(mapOf(1 to ""))
        f.tracker.update(mapOf(1 to "player"))
        f.tracker.update(mapOf(1 to ""))
        assertEquals(listOf("open 1 ", "close 1", "open 1 player"), f.events)
        assertEquals(mapOf(1 to "player"), f.tracker.snapshot())
    }

    @Test fun stopReleasesImmediatelyAndCancelsTimers() {
        val f = Fixture()
        f.tracker.update(mapOf(1 to "a", 2 to "b"))
        f.tracker.update(mapOf(2 to "b"))
        f.tracker.clear()
        f.advance(3000)
        assertEquals(listOf("open 1 a", "open 2 b", "close 1", "close 2"), f.events)
    }
}

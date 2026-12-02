package com.timewell.core

import kotlin.test.*

class EventFolderTest {
    private fun e(p: String, t: RawEventType, ts: Long, c: String = "Main") = RawEvent(p, c, t, ts)

    @Test fun pairsResumeAndPause() {
        val r = EventFolder.fold(listOf(e("a", RawEventType.RESUMED, 10), e("a", RawEventType.PAUSED, 50)), 100)
        assertEquals(listOf(UsageInterval("a", 10, 50)), r.closed)
        assertEquals(100, r.resumeFromMs)
    }

    @Test fun unfinishedActivityStaysOpenAndPinsResumePoint() {
        val r = EventFolder.fold(listOf(e("a", RawEventType.RESUMED, 10), e("b", RawEventType.RESUMED, 20), e("b", RawEventType.PAUSED, 30)), 100)
        assertEquals(mapOf("a" to 10L), r.stillOpen)
        assertEquals(10, r.resumeFromMs)
        assertEquals(1, r.closed.size)
    }

    @Test fun screenOffClosesEverything() {
        val r = EventFolder.fold(listOf(e("a", RawEventType.RESUMED, 10), e("b", RawEventType.RESUMED, 15, "Pip"), e("x", RawEventType.SCREEN_OFF, 40)), 100)
        assertEquals(setOf(UsageInterval("a", 10, 40), UsageInterval("b", 15, 40)), r.closed.toSet())
        assertTrue(r.stillOpen.isEmpty())
    }

    @Test fun shutdownClosesLikeScreenOff() {
        val r = EventFolder.fold(listOf(e("a", RawEventType.RESUMED, 10), e("sys", RawEventType.SHUTDOWN, 25)), 100)
        assertEquals(listOf(UsageInterval("a", 10, 25)), r.closed)
    }

    @Test fun orphanPauseIsIgnored() {
        val r = EventFolder.fold(listOf(e("a", RawEventType.PAUSED, 5)), 100)
        assertTrue(r.closed.isEmpty())
    }

    @Test fun overlappingActivitiesOfSameAppDontInflateTotal() {
        val r = EventFolder.fold(listOf(
            e("a", RawEventType.RESUMED, 0, "One"), e("a", RawEventType.RESUMED, 10, "Two"),
            e("a", RawEventType.PAUSED, 12, "One"), e("a", RawEventType.PAUSED, 30, "Two")), 100)
        assertEquals(30, Spans.total(Spans.merge(Spans.clip(r.closed, 0, 100))))
    }

    @Test fun unsortedInputIsHandled() {
        val r = EventFolder.fold(listOf(e("a", RawEventType.PAUSED, 50), e("a", RawEventType.RESUMED, 10)), 100)
        assertEquals(listOf(UsageInterval("a", 10, 50)), r.closed)
    }
}

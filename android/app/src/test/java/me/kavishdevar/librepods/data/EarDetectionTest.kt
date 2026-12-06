package me.kavishdevar.librepods.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EarDetectionTest {
    private data class Scheduled(val due: Long, val action: () -> Unit)

    private var now = 0L
    private val scheduled = mutableListOf<Scheduled>()
    private val changes = mutableListOf<Pair<Int, Int>>()
    private val detector = EarDetectionDebouncer(
        schedule = { delay, action ->
            val task = Scheduled(now + delay, action)
            scheduled.add(task)
            val cancel: () -> Unit = { scheduled.remove(task) }
            cancel
        },
        onChanged = { previous, current -> changes.add(previous to current) }
    )

    private fun advance(milliseconds: Long) {
        now += milliseconds
        scheduled.filter { it.due <= now }.toList().forEach { it.action() }
    }

    private fun report(count: Int, enabled: Boolean = true, removal: Long = 2000, insertion: Long = 2000) {
        detector.observe(count, enabled, removal, insertion)
    }

    @Test fun firstReportSeedsStateWithoutPlaybackAction() {
        report(2)
        advance(3000)
        assertEquals(2, detector.confirmedCount)
        assertTrue(changes.isEmpty())
    }

    @Test fun briefLossCancelsRemovalAndDoesNotScheduleResume() {
        report(2)
        report(0)
        advance(1999)
        report(2)
        advance(1)
        assertTrue(changes.isEmpty())
        assertTrue(scheduled.isEmpty())
    }

    @Test fun repeatedReportsDoNotExtendDebounce() {
        report(2)
        report(0)
        repeat(19) {
            advance(100)
            report(0)
        }
        assertEquals(1, scheduled.size)
        assertTrue(changes.isEmpty())
        advance(100)
        assertEquals(listOf(2 to 0), changes)
        assertTrue(scheduled.isEmpty())
    }

    @Test fun insertionAndRemovalUseIndependentDelays() {
        report(2)
        report(0, removal = 1000)
        advance(1000)
        report(1, insertion = 3000)
        advance(2999)
        assertEquals(listOf(2 to 0), changes)
        advance(1)
        assertEquals(listOf(2 to 0, 0 to 1), changes)
    }

    @Test fun disablingAndDisconnectingDiscardPendingActions() {
        report(2)
        report(0)
        report(0, enabled = false)
        advance(2000)
        report(2)
        detector.reset()
        advance(2000)
        report(1)
        assertTrue(changes.isEmpty())
        assertTrue(scheduled.isEmpty())
    }

    @Test fun zeroDelayAppliesImmediately() {
        report(2)
        report(0, removal = 0)
        assertEquals(listOf(2 to 0), changes)
    }

    @Test fun settingsDefaultToTwoSecondsAndClampOutOfRangeValues() {
        assertEquals(2000L, EarDetectionSettings.delayMillis(EarDetectionSettings.DEFAULT_DELAY_SECONDS))
        assertEquals(0L, EarDetectionSettings.delayMillis(-1))
        assertEquals(10_000L, EarDetectionSettings.delayMillis(99))
    }
}

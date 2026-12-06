package me.kavishdevar.librepods.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryNotificationTest {
    private val battery = AirPodsNotifications.BatteryNotification()

    private fun packet(vararg records: ByteArray) =
        byteArrayOf(4, 0, 4, 0, 4, 0, records.size.toByte()) + records.fold(byteArrayOf()) { bytes, record ->
            bytes + record
        }

    @Test fun reportsLeftRightAndCaseIndependentlyAndDropsDuplicateUpdates() {
        val report = packet(
            byteArrayOf(2, 1, 63, 2, 1),
            byteArrayOf(8, 1, 95, 1, 1),
            byteArrayOf(4, 1, 82, 2, 1),
        )
        assertTrue(battery.setBattery(report))
        assertEquals(listOf(82, 63, 95), battery.getBattery().map { it.level })
        assertFalse(battery.setBattery(report))
    }

    @Test fun singleComponentAndUnknownBatteryAreHandledWithoutInventingCharge() {
        assertTrue(battery.setBattery(packet(byteArrayOf(2, 1, 70, 2, 1))))
        assertEquals(listOf(4, 2, 4), battery.getBattery().map { it.status })
        assertTrue(battery.setBattery(packet(byteArrayOf(2, 1, -1, 2, 1))))
        assertEquals(listOf(4, 4, 4), battery.getBattery().map { it.status })
    }

    @Test fun truncatedReportDoesNotOverwriteKnownLevels() {
        val report = packet(byteArrayOf(2, 1, 70, 1, 1))
        assertTrue(battery.setBattery(report))
        assertFalse(battery.setBattery(report.copyOf(report.size - 1)))
        assertEquals(70, battery.getBattery()[1].level)
    }
}

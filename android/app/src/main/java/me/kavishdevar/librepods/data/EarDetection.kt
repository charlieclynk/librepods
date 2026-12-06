/*
    LibrePods - AirPods liberated from Apple’s ecosystem
    Copyright (C) 2025 LibrePods contributors

    This program is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>.
*/


package me.kavishdevar.librepods.data

object EarDetectionSettings {
    const val REMOVAL_DELAY = "ear_removal_delay_seconds"
    const val INSERTION_DELAY = "ear_insertion_delay_seconds"
    const val PAUSE_ON_SINGLE_REMOVAL = "ear_pause_on_single_removal"
    const val DEFAULT_DELAY_SECONDS = 2
    val delayRange = 0..10

    fun delayMillis(seconds: Int): Long = seconds.coerceIn(delayRange) * 1_000L
}

/** Ear reports describe the current primary and secondary buds, whose order can change. */
internal class EarDetectionDebouncer(
    private val schedule: (Long, () -> Unit) -> (() -> Unit),
    private val onChanged: (previousCount: Int, currentCount: Int) -> Unit
) {
    var confirmedCount: Int? = null
        private set
    private var pendingCount: Int? = null
    private var cancelPending: (() -> Unit)? = null

    fun observe(count: Int, enabled: Boolean, removalDelayMillis: Long, insertionDelayMillis: Long) {
        val previous = confirmedCount
        if (previous == null || !enabled || count == previous) {
            cancel()
            confirmedCount = count
            return
        }
        if (pendingCount == count) return

        cancel()
        val delay = if (count < previous) removalDelayMillis else insertionDelayMillis
        if (delay == 0L) {
            confirm(previous, count)
        } else {
            pendingCount = count
            cancelPending = schedule(delay) {
                if (pendingCount == count) confirm(previous, count)
            }
        }
    }

    private fun confirm(previous: Int, count: Int) {
        cancel()
        confirmedCount = count
        onChanged(previous, count)
    }

    fun cancel() {
        cancelPending?.invoke()
        cancelPending = null
        pendingCount = null
    }

    fun reset() {
        cancel()
        confirmedCount = null
    }
}

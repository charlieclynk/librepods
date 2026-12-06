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

package me.kavishdevar.librepods.bluetooth

import android.bluetooth.BluetoothSocket
import android.util.Log
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

private const val TAG = "ATTManager"

enum class ATTHandles(val value: Int) {
    TRANSPARENCY(0x18),
    LOUD_SOUND_REDUCTION(0x1B),
    HEARING_AID(0x2A)
}

enum class ATTCCCDHandles(val value: Int) {
    TRANSPARENCY(ATTHandles.TRANSPARENCY.value + 1),
    //    LOUD_SOUND_REDUCTION(ATTHandles.LOUD_SOUND_REDUCTION.value + 1), // doesn't work
    HEARING_AID(ATTHandles.HEARING_AID.value + 1)
}

class ATTManagerv2 {
    val characteristicList = ConcurrentHashMap<ATTHandles, ByteArray>()
    private data class PendingResponse(
        val socket: BluetoothSocket,
        val opcode: Byte,
        val response: ArrayBlockingQueue<ByteArray> = ArrayBlockingQueue(1)
    )

    private val pendingResponse = AtomicReference<PendingResponse?>()
    private val requestLock = Any()
    @Volatile private var readerThread: Thread? = null
    @Volatile private var onNotificationReceived: ((handle: Byte, value: ByteArray) -> Unit)? = null

    @Synchronized
    fun startReader() {
        if (readerThread?.isAlive == true) return
        val socket = BluetoothConnectionManager.attSocket ?: return
        val reader = Thread({
            try {
                runReaderLoop(socket)
            } finally {
                finishReader(socket)
            }
        }, "ATT-Reader").apply { isDaemon = true }
        readerThread = reader
        reader.start()
    }

    @Synchronized
    private fun finishReader(socket: BluetoothSocket) {
        if (readerThread === Thread.currentThread()) {
            readerThread = null
            pendingResponse.get()?.takeIf { it.socket === socket }?.response?.offer(byteArrayOf())
        }
    }

    @Synchronized
    private fun stopReader() {
        readerThread?.interrupt()
        readerThread = null
        pendingResponse.getAndSet(null)?.response?.offer(byteArrayOf())
    }

    fun setOnNotificationReceived(listener: ((handle: Byte, value: ByteArray) -> Unit)?) {
        onNotificationReceived = listener
    }

    fun enableNotification(handle: ATTCCCDHandles) {
        writeCharacteristic(handle.value.toByte(), byteArrayOf(0x01))
    }

    fun getCharacteristic(handle: ATTHandles): ByteArray? {
        val storedValue = characteristicList[handle]
        return if (storedValue?.isNotEmpty() != true) {
            readCharacteristic(handle)
        } else storedValue
    }

    fun readCharacteristic(handle: ATTHandles, timeoutMillis: Long = 2000): ByteArray? {
        val value = exchange(byteArrayOf(0x0A, handle.value.toByte(), 0x00), 0x0B, timeoutMillis)
            ?.drop(1)?.toByteArray() ?: return null
        characteristicList[handle] = value
        return value
    }

    fun writeCharacteristic(handle: ATTHandles, data: ByteArray, timeoutMillis: Long = 2000) {
        val response = exchange(byteArrayOf(0x12, handle.value.toByte(), 0x00) + data, 0x13, timeoutMillis)
        if (response != null) characteristicList[handle] = data
    }

    fun writeCharacteristic(handle: Byte, data: ByteArray, timeoutMillis: Long = 2000) {
        exchange(byteArrayOf(0x12, handle, 0x00) + data, 0x13, timeoutMillis)
    }

    private fun exchange(packet: ByteArray, responseOpcode: Byte, timeoutMillis: Long): ByteArray? =
        synchronized(requestLock) {
            val socket = BluetoothConnectionManager.attSocket ?: return@synchronized null
            if (readerThread?.isAlive != true) return@synchronized null
            val pending = PendingResponse(socket, responseOpcode)
            pendingResponse.set(pending)
            try {
                socket.outputStream.write(packet)
                socket.outputStream.flush()
                pending.response.poll(timeoutMillis, TimeUnit.MILLISECONDS)
                    ?.takeIf { it.firstOrNull() == responseOpcode && socket === BluetoothConnectionManager.attSocket }
            } catch (e: Exception) {
                Log.w(TAG, "ATT request failed", e)
                null
            } finally {
                pendingResponse.compareAndSet(pending, null)
            }
        }

    fun disconnected() {
        characteristicList.clear()
        stopReader()
        val socket = BluetoothConnectionManager.attSocket?: return
        try {
            socket.close()
        } catch (e: Exception) {
            Log.w(TAG, "error closing socket: ${e.message}")
        }
        Log.d(TAG, "ATT disconnected")
    }

    private fun runReaderLoop(socket: BluetoothSocket) {
        try {
            val input = socket.inputStream
            val buffer = ByteArray(512)
            while (readerThread === Thread.currentThread()) {
                val count = input.read(buffer)
                if (count < 0) break
                if (count == 0) continue
                val opcode = buffer[0]
                if (opcode == 0x1B.toByte() && count >= 3) {
                    onNotificationReceived?.invoke(buffer[1], buffer.copyOfRange(3, count))
                } else {
                    val pending = pendingResponse.get()
                    if (pending?.socket === socket && (opcode == pending.opcode || opcode == 1.toByte())) {
                        pending.response.offer(buffer.copyOf(count))
                    }
                }
            }
        } catch (e: Exception) {
            if (readerThread === Thread.currentThread()) Log.w(TAG, "ATT reader stopped", e)
        }
    }
}

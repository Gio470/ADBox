package dev.adbox.toolkit.usb

import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import dev.adbox.toolkit.adb.AdbChannel
import dev.adbox.toolkit.adb.AdbWireConnection
import java.io.*

internal interface Session : Closeable {
    val banner:String get()=""
    val serialHint:String get()=""
    fun open(service: String): AdbChannel
    fun connected(): Boolean
    /** Why the connection ended, if it wasn't closed on purpose. */
    fun failure(): IOException? = null
}
internal class UsbTransport(private val manager: UsbManager, private val device: UsbDevice, queued:Boolean) : Closeable {
    private val face = (0 until device.interfaceCount).map(device::getInterface).firstOrNull {
        it.interfaceClass == 255 && it.interfaceSubclass == 66 && it.interfaceProtocol == 1
    } ?: throw IOException("USB debugging is off on that device")
    private val endpoints = (0 until face.endpointCount).map(face::getEndpoint).filter { it.type == UsbConstants.USB_ENDPOINT_XFER_BULK }
    private val inputEndpoint = endpoints.firstOrNull { it.direction == UsbConstants.USB_DIR_IN } ?: throw IOException("Missing USB input endpoint")
    private val outputEndpoint = endpoints.firstOrNull { it.direction == UsbConstants.USB_DIR_OUT } ?: throw IOException("Missing USB output endpoint")
    private val connection = manager.openDevice(device) ?: throw IOException("Android didn't allow USB access")
    @Volatile private var closed = false
    init { if (!connection.claimInterface(face, true)) { connection.close(); throw IOException("Another app is using this USB device") } }
    private val asynchronous = if(queued)QueuedUsbTransport(AndroidQueuedUsbDriver(manager,device,connection,inputEndpoint,outputEndpoint),inputEndpoint.maxPacketSize,outputEndpoint.maxPacketSize,60000)else null
    val input:InputStream = asynchronous?.input ?: object : InputStream() {
        private var buffer = ByteArray(16384)
        private var size = 0
        private var position = 0
        private var errors = 0
        override fun read(): Int { val one = ByteArray(1); return if (read(one, 0, 1) < 0) -1 else one[0].toInt() and 255 }
        override fun read(bytes: ByteArray, offset: Int, length: Int): Int {
            if (length == 0) return 0
            while (position >= size) {
                if (closed || !manager.deviceList.containsKey(device.deviceName)) return -1
                // Never more than the rest of the frame: see QueuedUsbTransport. Android drops a transfer that runs out of time
                // halfway, so only the wait for a single packet, which can't be half there, gets a short limit.
                val packet = inputEndpoint.maxPacketSize
                val wanted = minOf(buffer.size, (minOf(length, buffer.size) + packet - 1) / packet * packet)
                val started = android.os.SystemClock.elapsedRealtime()
                size = connection.bulkTransfer(inputEndpoint, buffer, wanted, if (wanted > packet) 10000 else 1000)
                position = 0
                // A read that fails at once is a USB error. A device with nothing to say runs into the time limit.
                if (size < 0 && android.os.SystemClock.elapsedRealtime() - started < 500) {
                    if (++errors == 10) throw IOException("The USB connection failed. Check the cable.")
                    Thread.sleep(50)
                } else errors = 0
                if (size <= 0) continue
            }
            val n = minOf(length, size - position)
            buffer.copyInto(bytes, offset, position, position + n); position += n
            return n
        }
    }
    val output:OutputStream = asynchronous?.output ?: UsbAdbOutputStream(outputEndpoint.maxPacketSize){bytes,offset,length->
        if(closed||!manager.deviceList.containsKey(device.deviceName))throw IOException("USB disconnected")
        val started=android.os.SystemClock.elapsedRealtime()
        val result=connection.bulkTransfer(outputEndpoint,bytes,offset,length,30000)
        if(result<0)throw IOException("USB endpoint 0x${outputEndpoint.address.toString(16)} returned $result for $length B after ${android.os.SystemClock.elapsedRealtime()-started} ms (30 s limit; host ${Build.MODEL}, Android ${Build.VERSION.RELEASE}). Re-enter Apply update from ADB and reconnect the cable.")
        result
    }
    /** What an earlier connection left unread would be taken for the start of this one. */
    fun discardPending() {
        if (asynchronous != null) return asynchronous.discardPending(150, 2000)
        val left = ByteArray(16384)
        for (i in 1..128) if (connection.bulkTransfer(inputEndpoint, left, left.size, 150) <= 0) break
    }
    override fun close() { if (!closed) { closed = true;if(asynchronous!=null)asynchronous.close()else{connection.releaseInterface(face);connection.close()} } }
}
internal class UsbSession(val wire: AdbWireConnection,override val banner:String,override val serialHint:String) : Session {
    override fun open(service: String) = wire.open(service)
    override fun connected() = wire.isConnected
    override fun failure() = wire.failure()
    override fun close() = wire.close()
}

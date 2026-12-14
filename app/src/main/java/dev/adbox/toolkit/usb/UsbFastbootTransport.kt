package dev.adbox.toolkit.usb

import dev.adbox.toolkit.fastboot.FastbootClient
import android.hardware.usb.*
import android.os.SystemClock
import android.util.Log
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

/** Fastboot responses retain USB packet boundaries; this is not an ADB stream. */
internal class UsbFastbootTransport(private val manager: UsbManager, private val device: UsbDevice) : FastbootClient.Transport {
    private val face = (0 until device.interfaceCount).map(device::getInterface).firstOrNull {
        it.interfaceClass == 255 && it.interfaceSubclass == 66 && it.interfaceProtocol == 3
    } ?: throw IOException("This USB device has no Fastboot interface")
    private val endpoints = (0 until face.endpointCount).map(face::getEndpoint).filter { it.type == UsbConstants.USB_ENDPOINT_XFER_BULK }
    private val incoming = endpoints.firstOrNull { it.direction == UsbConstants.USB_DIR_IN } ?: throw IOException("Missing Fastboot input endpoint")
    private val outgoing = endpoints.firstOrNull { it.direction == UsbConstants.USB_DIR_OUT } ?: throw IOException("Missing Fastboot output endpoint")
    private val closed = AtomicBoolean()
    @Volatile private var connection = open()
    private fun open(): UsbDeviceConnection {
        val opened = manager.openDevice(device) ?: throw IOException("Android didn't allow USB access")
        if (!opened.claimInterface(face, true)) { opened.close(); throw IOException("Another app is using this USB device") }
        // An answer left over from an earlier connection would be taken for the answer to the next command.
        val left = ByteArray(16384)
        for (i in 1..64) if (opened.bulkTransfer(incoming, left, left.size, 30) <= 0) break
        return opened
    }
    override fun isOpen() = !closed.get() && manager.deviceList.containsKey(device.deviceName)
    override fun command(bytes: ByteArray) {
        if (!isOpen()) throw IOException("Fastboot USB device disconnected")
        val started = SystemClock.elapsedRealtime()
        var n = connection.bulkTransfer(outgoing, bytes, bytes.size, 5000)
        // Failing at once means the open handle died, as it does when this phone has slept. Nothing was sent, so a new handle can send it.
        if (n < 0 && SystemClock.elapsedRealtime() - started < 1000 && isOpen()) {
            Log.w("ADBox", "Fastboot USB handle is dead, opening it again")
            connection.releaseInterface(face); connection.close(); connection = open()
            n = connection.bulkTransfer(outgoing, bytes, bytes.size, 5000)
        }
        if (n != bytes.size) { close(); throw IOException("The USB command wasn't sent. Check the cable.") }
    }
    override fun data(bytes: ByteArray, offset: Int, length: Int) {
        var position=offset;var remaining=length
        while(remaining>0){
            if(!isOpen())throw IOException("Fastboot USB device disconnected during image transfer")
            val n=connection.bulkTransfer(outgoing,bytes,position,minOf(remaining,16384),10000)
            if(n<=0){close();throw IOException("The image transfer failed. Check the cable.")}
            position+=n;remaining-=n
        }
    }
    override fun response(timeoutMillis: Int): ByteArray {
        val end=System.nanoTime()+timeoutMillis.toLong()*1_000_000
        val bytes=ByteArray(256);var errors=0
        while(true){
            if(!isOpen())throw IOException("Fastboot USB device disconnected")
            val remaining=(end-System.nanoTime())/1_000_000
            if(remaining<=0)throw IOException("The bootloader response timed out")
            val wait=minOf(1000L,remaining).toInt();val started=SystemClock.elapsedRealtime()
            val n=connection.bulkTransfer(incoming,bytes,bytes.size,wait)
            if(n>0)return bytes.copyOf(n)
            // A read that fails at once is a USB error. A device that is only slow runs into the time limit.
            if(n<0&&SystemClock.elapsedRealtime()-started<wait/2){if(++errors==10)throw IOException("The USB connection failed. Check the cable.");Thread.sleep(50)}else errors=0
        }
    }
    override fun readData(bytes:ByteArray,offset:Int,length:Int,timeoutMillis:Int):Int {
        if(!isOpen())throw IOException("Fastboot USB device disconnected during readback")
        val n=connection.bulkTransfer(incoming,bytes,offset,minOf(length,16384),timeoutMillis)
        if(n<=0)throw IOException("Fastboot partition readback timed out")
        return n
    }
    override fun close() { if(closed.compareAndSet(false,true)){connection.releaseInterface(face);connection.close()} }
}

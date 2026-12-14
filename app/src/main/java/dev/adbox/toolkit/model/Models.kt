package dev.adbox.toolkit.model

import android.app.PendingIntent
import android.hardware.usb.UsbDevice
import dev.adbox.toolkit.fastboot.FastbootClient
import dev.adbox.toolkit.rom.RomPlan
import dev.adbox.toolkit.usb.Session
import java.io.*

data class DeviceInfo(val model: String, val android: String, val serial: String, val battery: String, val ram: String, val mode:String="Android")
data class UsbTarget(val device: UsbDevice, val name: String, val fastboot: Boolean)
data class FastbootInfo(val product:String,val serial:String,val userspace:Boolean,val variables:Map<String,String>)
data class ConnectionSummary(val id:String,val label:String,val fastboot:Boolean)
data class SavedScript(val name:String,val body:String)
data class FirmwareItem(val file:File,val name:String,val partition:String)

/** An open or remembered target. */
internal data class Profile(val id:String,val adb:Session?,val boot:FastbootClient?,val info:DeviceInfo?,val bootInfo:FastbootInfo?,val target:UsbDevice){fun connected()=adb?.connected()==true||boot?.isConnected==true}
/** A device that dropped off without being disconnected by the user. */
internal class LostConnection(private val target:UsbDevice,val path:String="/sdcard"){
    var name:String=target.deviceName;var tries=0;var retryAt=0L
    fun matches(other:UsbDevice)=other.vendorId==target.vendorId&&other.productId==target.productId
}
internal data class UsbPermissionRequest(val target: UsbDevice, val token: String, val callback: PendingIntent)

enum class RomPhase { Empty, Reading, Ready, Installing, Done, Failed }
/** Why an installation is paused: the phone is restarting, or Android needs USB access to be allowed again. */
enum class RomWait { None, Phone, Permission }
data class RomStatus(
    val phase:RomPhase=RomPhase.Empty,
    val name:String="",
    val problem:String="",
    val needsRecovery:Boolean=false,
    val steps:List<RomPlan.Step> =emptyList(),
    val step:Int=-1,
    val progress:Float=-1f,
    val detail:String="",
    val wait:RomWait=RomWait.None,
    val stopping:Boolean=false,
    val changed:Boolean=false,
    val restarted:Boolean=false
){val running:Boolean get()=phase==RomPhase.Installing}
enum class RomCheckLevel { Good, Warn, Stop }
data class RomCheck(val level:RomCheckLevel,val title:String,val detail:String="")

enum class SideloadPhase { Idle, Preparing, Serving, Waiting, Complete, Failed }
data class SideloadStatus(
    val phase:SideloadPhase=SideloadPhase.Idle,
    val name:String="",
    val uniqueBytes:Long=0,
    val totalBytes:Long=0,
    val message:String="",
    val target:String=""
){
    val running:Boolean get()=phase in listOf(SideloadPhase.Preparing,SideloadPhase.Serving,SideloadPhase.Waiting)
    val coverage:Float get()=if(totalBytes>0)(uniqueBytes.toDouble()/totalBytes).toFloat().coerceIn(0f,1f)else 0f
    val percent:Int get()=if(totalBytes>0)(uniqueBytes*100/totalBytes).toInt().coerceIn(0,100)else 0
}

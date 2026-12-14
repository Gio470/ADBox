package dev.adbox.toolkit.model

import android.app.PendingIntent
import android.content.Intent
import android.hardware.usb.UsbDevice
import androidx.lifecycle.viewModelScope
import dev.adbox.toolkit.FastbootOperationService
import dev.adbox.toolkit.adb.AdbIdentity
import dev.adbox.toolkit.adb.AdbWireConnection
import dev.adbox.toolkit.fastboot.FastbootClient
import dev.adbox.toolkit.rom.RomInstaller
import dev.adbox.toolkit.usb.Session
import dev.adbox.toolkit.usb.UsbFastbootTransport
import dev.adbox.toolkit.usb.UsbSession
import dev.adbox.toolkit.usb.UsbTransport
import kotlinx.coroutines.*
import java.io.*
import java.util.UUID

// Finding USB targets, asking for access, connecting, switching and disconnecting.

private const val RECONNECT_TRIES=4

internal fun ADBoxViewModel.refreshUsb() {
    usbTargets = usb.deviceList.values.filter { d -> (0 until d.interfaceCount).any { val i=d.getInterface(it);i.interfaceClass==255&&i.interfaceSubclass==66&&(i.interfaceProtocol==1||i.interfaceProtocol==3) } }
        .map { UsbTarget(it, it.productName ?: "USB Android device",isFastboot(it)) }
}
private fun ADBoxViewModel.isFastboot(target:UsbDevice)=(0 until target.interfaceCount).any{val i=target.getInterface(it);i.interfaceClass==255&&i.interfaceSubclass==66&&i.interfaceProtocol==3}

internal fun ADBoxViewModel.clearUsbPermissionRequest() {
    pendingUsbPermission?.callback?.cancel()
    pendingUsbPermission = null
}

internal fun ADBoxViewModel.handleUsbPermission(intent: Intent, reportedTarget: UsbDevice?) {
    val request = pendingUsbPermission ?: return
    // Ignore delayed results from an earlier request or another USB device.
    if (intent.getStringExtra(permissionRequestExtra) != request.token) return
    if (reportedTarget != null && (reportedTarget.deviceName != request.target.deviceName || reportedTarget.deviceId != request.target.deviceId)) return
    clearUsbPermissionRequest()
    val attachedTarget = usb.deviceList[request.target.deviceName]?.takeIf { it.deviceId == request.target.deviceId }
    // Actual permission is authoritative, even if callback extras are missing.
    if (attachedTarget == null) notice = "The device was unplugged"
    else if (usb.hasPermission(attachedTarget)) connectUsb(attachedTarget)
    else notice = "USB access wasn't allowed"
}

internal fun ADBoxViewModel.requestUsb(target: UsbDevice) {
    if (busy) return
    val existing=profiles["usb:${target.deviceName}"];if(existing?.connected()==true){selectConnection(existing.id);return}
    clearUsbPermissionRequest()
    if (usb.hasPermission(target)) {
        connectUsb(target)
        return
    }
    val token = UUID.randomUUID().toString()
    val callback = usbPermissionCallback(target, token)
    pendingUsbPermission = UsbPermissionRequest(target, token, callback)
    try {
        usb.requestPermission(target, callback)
    } catch (e: Exception) {
        clearUsbPermissionRequest()
        notice = e.message ?: "Android couldn't ask for USB access"
    }
}

/** Android opened ADBox for a device that was just plugged in, and has allowed access to it. */
internal fun ADBoxViewModel.deviceAttached(target: UsbDevice) {
    refreshUsb()
    if (activeConnectionId == null) requestUsb(target)
}

private fun ADBoxViewModel.usbPermissionCallback(target: UsbDevice, token: String): PendingIntent {
    val intent = Intent(permissionAction).setPackage(context.packageName).putExtra(permissionRequestExtra, token)
    // UsbManager fills EXTRA_DEVICE and EXTRA_PERMISSION_GRANTED when sending
    // this callback. An immutable PendingIntent silently drops those extras.
    val flags = PendingIntent.FLAG_CANCEL_CURRENT or PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_MUTABLE
    return PendingIntent.getBroadcast(context, target.deviceId, intent, flags)
}

private fun ADBoxViewModel.identity() = AdbIdentity.loadOrCreate(File(context.filesDir, "adb-identity"))

private fun ADBoxViewModel.connectUsb(target: UsbDevice) {
    if (busy) return
    work(if (isFastboot(target)) "Connecting" else "Connecting. Allow USB debugging on the other device if it asks.") {
        // Back after a cable blip, it opens on the folder it was showing.
        val path = lost.values.firstOrNull { it.matches(target) }?.path
        if (open(target)) { if (path != null && fastboot == null) remotePath = path; showConnected() }
    }
}

/** Opens [target] and selects it. False when another connection took over meanwhile. */
private suspend fun ADBoxViewModel.open(target: UsbDevice, waitSeconds: Int = 60): Boolean {
    val epoch = ++generation
    if (isFastboot(target)) return openFastboot(target, epoch) != null
    closePreviousConnection()
    val next = withContext(Dispatchers.IO) {
        val transport = UsbTransport(usb, target, queuedUsb)
        try {
            transport.discardPending()
            val wire = AdbWireConnection(transport.input, transport.output, transport, identity())
            UsbSession(wire, wire.connect(waitSeconds), runCatching { target.serialNumber }.getOrNull() ?: target.deviceName)
        } catch (e: Exception) { transport.close(); throw e }
    }
    if (epoch != generation) { withContext(Dispatchers.IO) { next.close() }; return false }
    session = next; connectedUsbName = target.deviceName
    try { loadInfo(epoch) } catch (e: Exception) { if (epoch == generation) closePreviousConnection(); withContext(Dispatchers.IO) { next.close() }; throw e }
    if (epoch != generation) return false
    rememberConnection("usb:${target.deviceName}", target)
    status = "Connected"
    return true
}

/** Leaves the open page alone unless it is for the other kind of device. */
private fun ADBoxViewModel.showConnected() {
    when {
        fastboot != null -> showFastboot()
        device?.mode == "Sideload" -> screen = Screen.Sideload
        screen == Screen.Fastboot -> screen = Screen.Home
    }
}

private suspend fun ADBoxViewModel.readInfo(s:Session):DeviceInfo {
    if(s.banner.startsWith("sideload::")||s.banner.startsWith("rescue::"))return DeviceInfo(Regex("ro.product.model=([^;]+)").find(s.banner)?.groupValues?.get(1)?:"Recovery","—",s.serialHint.ifBlank{"Recovery device"},"—","—","Sideload")
    return try{
        val text=withContext(Dispatchers.IO){readText(s,"getprop ro.product.model; getprop ro.build.version.release; getprop ro.serialno; dumpsys battery | grep level; head -n 1 /proc/meminfo",64000)}
        val rows=text.lines();val battery=Regex("level:\\s*(\\d+)").find(text)?.groupValues?.get(1)?.plus("%")?:"—"
        val ram=Regex("MemTotal:\\s*(\\d+)").find(text)?.groupValues?.get(1)?.toLongOrNull()?.let{String.format(java.util.Locale.US,"%.1f GB",it/1048576.0)}?:"—"
        DeviceInfo(rows.getOrNull(0).orEmpty().ifBlank{"Android device"},rows.getOrNull(1).orEmpty(),rows.getOrNull(2).orEmpty(),battery,ram,if(s.banner.startsWith("recovery::"))"Recovery"else "Android")
    }catch(e:Exception){if(!s.connected())throw e;DeviceInfo("Recovery","—",s.serialHint.ifBlank{"ADB device"},"—","—","Recovery")}
}

private suspend fun ADBoxViewModel.loadInfo(epoch:Int){val info=readInfo(requireSession());if(epoch!=generation)return;device=info;resetDeviceTools()}
private fun ADBoxViewModel.resetDeviceTools(){remotePath="/sdcard";files=emptyList();packages=emptyList();logs="";screenshot=null;searchResults=emptyList();filesLoaded=false;appsLoadedSystem=null;logsLoaded=false;fileLoadKey=null;appLoadKey=null;browseRequest++;appRequest++;searchRequest++}

/** Opens the Fastboot tab, unless the page that is open works with Fastboot too. */
private fun ADBoxViewModel.showFastboot(){if(screen!=Screen.Rom&&screen!=Screen.Backup)screen=Screen.Fastboot}

/** Null when another connection took over meanwhile. */
private suspend fun ADBoxViewModel.openFastboot(target:UsbDevice,epoch:Int):FastbootClient?{
    closePreviousConnection()
    val client=withContext(Dispatchers.IO){FastbootClient(UsbFastbootTransport(usb,target))}
    if(epoch!=generation){withContext(Dispatchers.IO){client.close()};return null}
    fastboot=client;connectedUsbName=target.deviceName;fastbootOutput="";fastbootProgress=-1f
    try{loadFastbootInfo(client,epoch)}catch(e:Exception){if(epoch==generation)closePreviousConnection();withContext(Dispatchers.IO){client.close()};throw e}
    if(epoch!=generation)return null
    rememberConnection("usb:${target.deviceName}",target);status="Connected"
    return client
}

/**
 * Waits for the phone being installed to come back from a restart. Android sees it as a new USB device,
 * so access has to be allowed again. Phones that were already attached are never mistaken for it.
 */
internal suspend fun ADBoxViewModel.awaitRestartedPhone(stopped:()->Boolean):FastbootClient{
    val old=connectedUsbName;val others=usb.deviceList.keys-setOfNotNull(old)
    disconnect();status="Waiting for the phone to restart"
    val deadline=android.os.SystemClock.elapsedRealtime()+10*60_000L
    var gone=false;var seen:String?=null;var seenAt=0L;var asked=false;var failures=0
    try{while(true){
        if(stopped())throw RomInstaller.Stopped()
        val attached=usb.deviceList
        if(old==null||old !in attached)gone=true
        val target=attached.values.firstOrNull{isFastboot(it)&&it.deviceName !in others&&(gone||it.deviceName!=old)}
        when{
            target==null->{
                seen=null;rom=rom.copy(wait=RomWait.Phone)
                if(android.os.SystemClock.elapsedRealtime()>deadline)throw IOException("The phone didn't come back within 10 minutes. Check the cable and its screen.")
            }
            usb.hasPermission(target)->{
                rom=rom.copy(wait=RomWait.Phone)
                try{openFastboot(target,++generation)?.let{return it}}catch(e:IOException){if(++failures>=5)throw e}
                delay(1000)
            }
            seen!=target.deviceName->{seen=target.deviceName;seenAt=android.os.SystemClock.elapsedRealtime();asked=false;rom=rom.copy(wait=RomWait.Permission)}
            // Android asks on its own when a device is plugged in, in a window over this one. Ask only if it didn't, or was told no.
            !asked&&uiResumed&&android.os.SystemClock.elapsedRealtime()-seenAt>1500->{asked=true;askForRestartedPhone()}
        }
        delay(400)
    }}finally{rom=rom.copy(wait=RomWait.None)}
}

/** The answer is read from UsbManager while waiting, so no pending request is kept for it. */
internal fun ADBoxViewModel.askForRestartedPhone(){
    val target=usb.deviceList.values.firstOrNull{isFastboot(it)&&!usb.hasPermission(it)}?:return
    try{usb.requestPermission(target,usbPermissionCallback(target,UUID.randomUUID().toString()))}catch(e:Exception){notice=e.message?:"Android couldn't ask for USB access"}
}

private fun ADBoxViewModel.rememberConnection(id:String,target:UsbDevice){
    val profile=Profile(id,session,fastboot,device,fastbootDevice,target)
    profiles[id]?.takeIf{it.adb!==session||it.boot!==fastboot}?.let{old->viewModelScope.launch(Dispatchers.IO){runCatching{old.adb?.close()};runCatching{old.boot?.close()}}}
    lost.values.removeAll{it.matches(target)}
    profiles[id]=profile;activeConnectionId=id;publishConnections()
}

internal fun ADBoxViewModel.publishConnections(){
    connections=profiles.values.filter{it.connected()}.map{ConnectionSummary(it.id,it.info?.model?:it.bootInfo?.product?:"Device",it.boot!=null)}
    if(backgroundConnections&&connections.isNotEmpty())FastbootOperationService.retain(context,"connections",connections.singleOrNull()?.let{"Connected to ${it.label}"}?:"${connections.size} devices connected")
    else FastbootOperationService.release(context,"connections")
}

internal fun ADBoxViewModel.selectConnection(id:String){
    if(busy)return;val profile=profiles[id]?.takeIf{it.connected()}?:return
    generation++;stopShell();stopLogs();stopTerminal();stopMirror();session=profile.adb;fastboot=profile.boot;device=profile.info;fastbootDevice=profile.bootInfo;connectedUsbName=profile.target.deviceName;activeConnectionId=id;resetDeviceTools();resetFastbootDiagnostics();fastbootOutput="";showConnected();status="Connected"
}

internal fun ADBoxViewModel.startConnectionWatch(){
    connectionWatch=viewModelScope.launch{
        while(isActive){
            delay(1500)
            profiles.values.filter{!it.connected()}.forEach{profile->
                if(profile.id==activeConnectionId)disconnect(true)
                else{
                    profiles.remove(profile.id);lost[profile.id]=LostConnection(profile.target)
                    withContext(Dispatchers.IO){runCatching{profile.adb?.close()};runCatching{profile.boot?.close()}};publishConnections()
                }
            }
            if(autoReconnect&&!busy&&activeConnectionId==null&&lost.isNotEmpty())reconnectLost()
        }
    }
}

/** Opens a dropped device again, on the page that is open. Failures wait longer each time, and only the last one is shown. */
private fun ADBoxViewModel.reconnectLost(){
    val now=android.os.SystemClock.elapsedRealtime();val attached=usb.deviceList.values
    for(dropped in lost.values.toList()){
        val target=attached.firstOrNull{dropped.matches(it)&&"usb:${it.deviceName}" !in profiles&&usb.hasPermission(it)}?:continue
        // Plugged in again, it deserves a fresh start.
        if(target.deviceName!=dropped.name){dropped.name=target.deviceName;dropped.tries=0;dropped.retryAt=0}
        if(now<dropped.retryAt)continue
        dropped.tries++;dropped.retryAt=now+(2000L shl dropped.tries)
        viewModelScope.launch{
            operations++;status="Reconnecting"
            try{if(open(target,15)&&fastboot==null)remotePath=dropped.path}
            catch(e:CancellationException){throw e}
            catch(e:Exception){
                android.util.Log.w("ADBox","Reconnect ${dropped.tries} failed",e);status="Disconnected"
                if(dropped.tries>=RECONNECT_TRIES){lost.values.remove(dropped);notice=e.message?:"Couldn't reconnect"}
            }finally{operations--}
        }
        return
    }
}

/** [reconnect] is for a connection that dropped: the device is opened again once it is back. */
internal fun ADBoxViewModel.disconnect(reconnect:Boolean=false){
    val id=activeConnectionId;val old=session;val oldFastboot=fastboot
    if(id!=null){recordJobs.remove(id)?.cancel();recordChannels.remove(id)?.let{c->viewModelScope.launch(Dispatchers.IO){runCatching{c.close()}}}}
    if(id!=null){
        val profile=profiles.remove(id);lost.remove(id)
        if(reconnect&&profile!=null){
            val unplugged=profile.target.deviceName !in usb.deviceList
            android.util.Log.w("ADBox","Connection dropped, ${if(unplugged)"unplugged or restarted"else "USB error"}",old?.failure())
            lost[id]=LostConnection(profile.target,remotePath)
            if(!rom.running)notice="${profile.info?.model?:profile.bootInfo?.product?:"Device"} disconnected"
        }
    }
    generation++;stopShell();stopLogs();stopTerminal();stopMirror();session=null;fastboot=null;fastbootDevice=null;device=null;connectedUsbName=null;activeConnectionId=null;fastbootProgress=-1f;resetDeviceTools();resetFastbootDiagnostics();status="Disconnected"
    viewModelScope.launch(Dispatchers.IO){runCatching{old?.close()};runCatching{oldFastboot?.close()}}
    publishConnections()
}

private suspend fun ADBoxViewModel.closePreviousConnection(){stopShell();stopLogs();stopTerminal();stopMirror();session=null;fastboot=null;device=null;fastbootDevice=null;connectedUsbName=null;activeConnectionId=null;resetFastbootDiagnostics()}
internal fun ADBoxViewModel.reboot(mode:String) = work("Rebooting") {val s=requireSession();withContext(Dispatchers.IO){s.open("reboot:$mode").close()};disconnect();if(mode=="bootloader"||mode=="fastboot")showFastboot()}

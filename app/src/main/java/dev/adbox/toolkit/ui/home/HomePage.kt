package dev.adbox.toolkit.ui.home

import android.content.pm.PackageManager
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import dev.adbox.fina.ui.screen.home.*
import dev.adbox.toolkit.model.*
import dev.adbox.toolkit.ui.components.LocalBottomSpace
import dev.adbox.toolkit.ui.connection.targetMode

/** FinaSU's home page, showing the device on the cable where FinaSU shows its own root status. */
@Composable internal fun HomePage(model:ADBoxViewModel,onConnect:()->Unit,onReboot:(String)->Unit) {
    val usbHost=LocalContext.current.packageManager.hasSystemFeature(PackageManager.FEATURE_USB_HOST)
    val device=model.device
    val boot=model.fastbootDevice
    val found=model.usbTargets.firstOrNull()
    LaunchedEffect(Unit){model.refreshUsb()}
    val state=HomeState(
        status=when{device!=null||boot!=null->HomeStatus.Connected;found!=null->HomeStatus.Found;else->HomeStatus.None},
        title=device?.model?:boot?.product?:found?.name?:"No device",
        summary=when {
            device!=null->if(device.mode=="Android")"Android ${device.android}"else device.mode
            boot!=null->if(boot.userspace)"Fastbootd"else "Bootloader"
            found!=null->"Tap to connect"
            !usbHost->"This phone can't control USB devices"
            else->"Plug one in with a USB cable"
        },
        mode=if(device!=null||boot!=null)targetMode(model)else "",
        facts=facts(model),
        canCapture=device!=null&&device.mode!="Sideload",
        enabled=!model.busy,
    )
    HomePagerCoui(state,HomeActions(onConnections=onConnect,onScreenshot={model.captureScreenshot()},onReboot={onReboot(it.mode)}),LocalBottomSpace.current)
}

private fun facts(model:ADBoxViewModel):List<HomeFact> = buildList {
    fun fact(label:String,value:String?){if(!value.isNullOrBlank()&&value!="—"&&value!="Unavailable")add(HomeFact(label,value))}
    model.device?.let { device ->
        fact("Battery",device.battery)
        fact("Memory",device.ram)
        fact("Serial number",device.serial)
    }
    model.fastbootDevice?.let { boot ->
        fact("Bootloader",when(boot.variables["unlocked"]?.lowercase()){"yes","true"->"Unlocked";"no","false"->"Locked";else->null})
        fact("Active slot",boot.variables["current-slot"]?.uppercase())
        fact("Serial number",boot.serial)
        fact("Bootloader version",boot.variables["version-bootloader"])
    }
}

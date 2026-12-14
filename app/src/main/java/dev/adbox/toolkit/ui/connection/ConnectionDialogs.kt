package dev.adbox.toolkit.ui.connection

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.adbox.toolkit.model.*
import dev.adbox.toolkit.ui.components.*
import dev.adbox.toolkit.ui.theme.toolkitColors

/** Every device on the cable: the open connections to switch between, and the ones that can still be connected. */
@Composable internal fun ConnectionDialog(model:ADBoxViewModel,onDismiss:()->Unit) {
    val open=model.connections
    val found=model.usbTargets.filter{target->open.none{it.id=="usb:${target.device.deviceName}"}}
    ToolkitDialog(onDismissRequest=onDismiss,title=if(open.isEmpty())"Connect"else "Connections",confirm=confirmAction("Scan again",enabled=!model.busy){model.refreshUsb()},dismiss=dismissAction("Close"){onDismiss()}) {
        open.forEach { connection->
            val active=model.activeConnectionId==connection.id
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                ToolkitChip(selected=active,onClick={onDismiss();if(!active)model.selectConnection(connection.id)},enabled=!model.busy,modifier=Modifier.weight(1f),label="${connection.label} · ${if(connection.fastboot)"Fastboot" else "USB"}")
                if(active)ToolkitIconButton(onClick={model.disconnect()},enabled=!model.busy){Icon(Icons.Outlined.LinkOff,"Disconnect ${connection.label}")}
            }
        }
        if(open.isEmpty()&&found.isEmpty())Text("No device found. Turn on USB debugging on it, or start it in its bootloader.",color=toolkitColors.summary)
        found.forEach { target->
            ToolkitTonalButton(onClick={onDismiss();model.requestUsb(target.device)},enabled=!model.busy,modifier=Modifier.fillMaxWidth()) {
                Icon(if(target.fastboot)Icons.Outlined.DeveloperBoard else Icons.Outlined.Usb,null)
                Spacer(Modifier.width(8.dp))
                Text("${target.name} · ${if(target.fastboot)"Fastboot"else "ADB"}")
            }
        }
    }
}

/** [mode] is "" for Android, "recovery", "bootloader" or "fastboot". */
@Composable internal fun RebootDialog(model:ADBoxViewModel,mode:String,onDismiss:()->Unit) {
    val name=model.device?.model
    LaunchedEffect(name){if(name==null)onDismiss()}
    if(name==null)return
    val target=when(mode){"recovery"->"recovery";"bootloader"->"the bootloader";"fastboot"->"fastbootd";else->"Android"}
    ToolkitDialog(onDismissRequest=onDismiss,title="Reboot $name to $target?",confirm=confirmAction("Reboot",enabled=!model.busy){onDismiss();model.reboot(mode)},dismiss=dismissAction("Cancel"){onDismiss()}) {
        Text("Unsaved work on the device is lost.")
    }
}

internal fun targetMode(model:ADBoxViewModel):String=when {
    model.fastbootDevice?.userspace==true->"FASTBOOTD"
    model.fastbootDevice!=null->"FASTBOOT"
    model.device?.mode=="Sideload"->"SIDELOAD"
    model.device?.mode=="Recovery"->"RECOVERY"
    model.device!=null->"ADB"
    else->"NO DEVICE"
}

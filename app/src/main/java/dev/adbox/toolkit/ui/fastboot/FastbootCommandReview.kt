package dev.adbox.toolkit.ui.fastboot

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import dev.adbox.toolkit.model.*
import dev.adbox.toolkit.ui.components.*
import dev.adbox.toolkit.ui.theme.toolkitColors

/** Asks before a command that changes the device. Locking and unlocking need a typed word. */
@Composable internal fun FastbootCommandReview(command:String,device:FastbootInfo?,onDismiss:()->Unit,enabled:Boolean=true,warning:String?=null,onConfirm:()->Unit){
    val lockChange=listOf("flashing unlock","flashing lock","oem unlock","oem lock").any{command.startsWith(it)}
    val locking=lockChange&&!command.contains("unlock")
    val word=if(locking)"LOCK"else "UNLOCK"
    var typed by remember(command){mutableStateOf("")}
    val erasing=command.startsWith("erase:")
    val (title,button)=when{
        erasing->"Erase ${command.removePrefix("erase:")}?" to "Erase"
        lockChange->"${if(locking)"Lock"else "Unlock"} ${if(command.endsWith("_critical"))"critical partitions"else "the bootloader"}?" to if(locking)"Lock"else "Unlock"
        command.startsWith("set_active:")->"Switch to slot ${command.substringAfter(':').uppercase()}?" to "Switch"
        command=="continue"->"Continue startup?" to "Continue"
        command=="reboot"->"Reboot to Android?" to "Reboot"
        command.startsWith("reboot-")->"Reboot to ${command.removePrefix("reboot-").let{if(it=="fastboot")"fastbootd"else it}}?" to "Reboot"
        else->"Send this command?" to "Send"
    }
    val detail=when{
        erasing->"Its contents are lost."
        locking->"This can erase everything on the device. With a custom ROM on it, it may never start again."
        lockChange->"This can erase everything on the device."
        command.startsWith("set_active:")->"The device starts from this slot next time."
        command=="continue"||command.startsWith("reboot")->null
        else->"It can change the device or its data."
    }
    ToolkitDialog(
        onDismissRequest=onDismiss,title=title,dismiss=dismissAction("Cancel"){onDismiss()},
        confirm=confirmAction(button,enabled=enabled&&device!=null&&(!lockChange||typed==word),destructive=erasing||lockChange){onConfirm()}
    ){
        TargetLine(device)
        if(button=="Send")Text(command,fontFamily=FontFamily.Monospace,fontWeight=FontWeight.SemiBold)
        if(detail!=null)Text(detail)
        if(warning!=null)Text(warning,color=MaterialTheme.colorScheme.error)
        if(lockChange)ToolkitField(typed,{typed=it},Modifier.fillMaxWidth(),label="Type $word to confirm")
    }
}

/** Which device a dialog is about. */
@Composable internal fun TargetLine(device:FastbootInfo?){if(device!=null)Text("${device.product} · ${device.serial}",color=toolkitColors.summary)}

@Composable internal fun EraseDialog(model:ADBoxViewModel,onDismiss:()->Unit){
    val token=remember{model.fastbootConnectionToken}
    var partition by rememberSaveable{mutableStateOf("")}
    ToolkitDialog(
        onDismissRequest=onDismiss,title="Erase a partition",dismiss=dismissAction("Cancel"){onDismiss()},
        confirm=confirmAction("Erase",enabled=!model.busy&&partition.matches(partitionName),destructive=true){onDismiss();model.runFastboot("erase:$partition",token)}
    ){
        TargetLine(model.fastbootDevice)
        ToolkitField(partition,{partition=it},Modifier.fillMaxWidth(),label="Partition")
        Text("Its contents are lost.")
    }
}

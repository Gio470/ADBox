package dev.adbox.toolkit.ui.fastboot

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.itos.coui.menu.CouiMenuItem
import dev.adbox.fina.ui.component.coui.ManagerMoreIcon
import dev.adbox.fina.ui.component.coui.ManagerTopBarMenu
import dev.adbox.toolkit.fastboot.FastbootDiagnostics
import dev.adbox.toolkit.model.*
import dev.adbox.toolkit.ui.components.*
import dev.adbox.toolkit.ui.theme.toolkitColors
import kotlinx.coroutines.delay

private enum class FastbootPage(val title:String) { Device("Device"), Flash("Flash"), Slots("Slots"), Partitions("Partitions"), Console("Console") }
private data class FastbootReviewRequest(val command:String,val token:Int,val target:FastbootInfo,val warning:String?=null)

private val presets=listOf("getvar:all","getvar:product","getvar:unlocked","getvar:current-slot","flashing get_unlock_ability")

@Composable internal fun FastbootScreen(model:ADBoxViewModel,onConnect:()->Unit,onBootloader:()->Unit,onImage:(Boolean)->Unit) {
    val device=model.fastbootDevice
    var chosen by rememberSaveable{mutableStateOf(FastbootPage.Device)}
    var command by rememberSaveable{mutableStateOf("getvar:all")}
    var review by remember{mutableStateOf<FastbootReviewRequest?>(null)}
    fun run(value:String){
        val target=model.fastbootDevice?:return
        val normalized=normalizeFastboot(value)
        if(FastbootDiagnostics.readOnlyCommand(normalized))model.runFastboot(normalized)
        else {
            val slot=normalized.removePrefix("set_active:")
            val bad=model.fastbootDiagnostics?.slots?.get(slot)?.get("slot-unbootable")?.lowercase() in listOf("yes","true","1")
            review=FastbootReviewRequest(normalized,model.fastbootConnectionToken,target,if(normalized.startsWith("set_active:")&&bad)"The bootloader says slot ${slot.uppercase()} can't start."else null)
        }
    }
    LaunchedEffect(model.fastbootConnectionToken){review=null}
    val slots=device?.variables?.let{FastbootDiagnostics.slotNames(it["slot-count"],it["current-slot"])}.orEmpty()
    val pages=FastbootPage.entries.filter{it!=FastbootPage.Slots||slots.isNotEmpty()}
    val page=chosen.takeIf{it in pages}?:FastbootPage.Device
    // Reading a value is over at once, and a card for it would only make the page jump.
    val working by produceState(false,model.fastbootBusy){if(model.fastbootBusy)delay(600);value=model.fastbootBusy}
    val listState=rememberLazyListState()
    LaunchedEffect(page,device!=null) { listState.scrollToItem(0) }
    ToolkitPage("Fastboot",listState,actions={if(device!=null)FastbootMenus(model,::run)}) {
        if(device==null) {
            item("connect"){
                ToolkitStart(Icons.Outlined.DeveloperBoard,"No Fastboot device","Start the device in its bootloader or fastbootd, then plug it in."){
                    ToolkitButton(onClick=onConnect,enabled=!model.busy,modifier=Modifier.fillMaxWidth()){Text("Connect")}
                    val adb=model.device?.takeIf{it.mode!="Sideload"}
                    if(adb!=null)ToolkitTonalButton(onClick=onBootloader,enabled=!model.busy,modifier=Modifier.fillMaxWidth()){Text("Reboot ${adb.model} to bootloader")}
                }
            }
            item("rom"){ToolkitActions(listOf(ToolkitAction(Icons.Outlined.InstallMobile,"Install a ROM",!model.busy){model.screen=Screen.Rom}))}
            return@ToolkitPage
        }
        item("pages") {
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                pages.forEach { entry->ToolkitChip(selected=page==entry,onClick={chosen=entry},label=entry.title) }
            }
        }
        if(working)item("operation") {
            ToolkitCard(color=toolkitColors.tint){
                Text(if(model.fastbootProgress>=0)model.fastbootPhase else model.status,style=MaterialTheme.typography.titleSmall)
                if(model.fastbootProgress>=0)ToolkitProgress(progress={model.fastbootProgress},modifier=Modifier.fillMaxWidth())else ToolkitProgress(Modifier.fillMaxWidth())
                Text("Keep the cable connected.",style=MaterialTheme.typography.bodySmall)
            }
        }
        when(page){
            FastbootPage.Device->{
                item("device"){FastbootDeviceCard(device)}
                item("bootloader"){FastbootBootloaderTools(model,device,::run)}
            }
            FastbootPage.Flash->item("flash"){FirmwareTools(model,onImage)}
            FastbootPage.Slots->{
                items(slots,key={"slot-$it"}){slot->FastbootSlotCard(model,device,slot,::run)}
                if(model.fastbootDiagnostics==null)item("slot-status"){ToolkitTonalButton(onClick={model.readFastbootDiagnostics()},enabled=!model.busy,modifier=Modifier.fillMaxWidth()){Text("Read slot status")}}
            }
            FastbootPage.Partitions->item("partitions"){FastbootPartitionTools(model)}
            FastbootPage.Console->{
                item("console-presets"){
                    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        (model.fastbootHistory.take(5)+presets).distinct().forEach{preset->ToolkitActionChip(onClick={command=preset},label=preset)}
                    }
                }
                item("console-command"){
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically){
                        ToolkitField(command,{command=it},Modifier.weight(1f),label="Command",enabled=!model.busy,mono=true)
                        ToolkitIconButton(onClick={run(command)},enabled=!model.busy&&command.isNotBlank(),modifier=Modifier.size(52.dp)){Icon(Icons.Outlined.PlayArrow,"Send")}
                    }
                }
            }
        }
        if(model.fastbootOutput.isNotBlank()||page==FastbootPage.Console)item("output") {
            ToolkitConsole(model.fastbootOutput,Modifier.fillMaxWidth().height(300.dp))
        }
    }
    review?.let{request->
        FastbootCommandReview(
            request.command,request.target,{review=null},enabled=!model.busy&&model.fastbootDevice!=null&&request.token==model.fastbootConnectionToken,warning=request.warning
        ){review=null;model.runFastboot(request.command,request.token)}
    }
}

@Composable private fun FastbootMenus(model:ADBoxViewModel,run:(String)->Unit){
    val clipboard=LocalClipboardManager.current
    var reboot by remember{mutableStateOf(false)}
    var more by remember{mutableStateOf(false)}
    var report by rememberSaveable{mutableStateOf("")}
    val save=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")){uri->if(uri!=null&&report.isNotBlank())model.saveBytes(uri,report.toByteArray());report=""}
    val idle=!model.busy
    ManagerTopBarMenu(reboot,{reboot=it},listOf(
        "Android" to "reboot","Bootloader" to "reboot-bootloader","Fastbootd" to "reboot-fastboot","Recovery" to "reboot-recovery","Continue startup" to "continue"
    ).map{(title,command)->CouiMenuItem(command,title,enabled=idle)},{reboot=false;run(it)}){Icon(Icons.Filled.PowerSettingsNew,"Reboot")}
    ManagerTopBarMenu(more,{more=it},listOf(
        CouiMenuItem({model.readFastbootDiagnostics()},"Refresh",enabled=idle),
        CouiMenuItem({clipboard.setText(AnnotatedString(model.fastbootReport()))},"Copy report",enabled=idle),
        CouiMenuItem({report=model.fastbootReport();save.launch("adbox-fastboot-report.txt")},"Save report",enabled=idle)
    ),{more=false;it()}){ManagerMoreIcon("More")}
}

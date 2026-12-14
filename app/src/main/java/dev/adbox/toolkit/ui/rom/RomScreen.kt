package dev.adbox.toolkit.ui.rom

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.adbox.toolkit.model.*
import dev.adbox.toolkit.rom.RomPackage
import dev.adbox.toolkit.ui.components.*

/** Choose a ROM, review what it contains, then install it. The review stays until another ROM is chosen. */
@Composable internal fun RomScreen(model:ADBoxViewModel,onConnect:()->Unit,onBootloader:()->Unit){
    val rom=model.rom
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->if(uri!=null)model.openRom(uri)}
    val onChoose={picker.launch(arrayOf("*/*"))}
    // The connection the review was opened for. A different one closes it.
    var confirm by remember{mutableStateOf<Int?>(null)}
    val list=rememberLazyListState()
    LaunchedEffect(rom.phase){confirm=null;list.scrollToItem(0)}
    val opened=model.romPackage
    ToolkitPage("ROM installer",list){
        when(rom.phase){
            RomPhase.Empty,RomPhase.Reading->{
                if(rom.problem.isNotBlank())item("problem"){RomProblem(rom){model.screen=Screen.Sideload}}
                item("choose"){
                    val reading=rom.phase==RomPhase.Reading
                    ToolkitStart(Icons.Outlined.InstallMobile,if(reading)rom.name else "No ROM chosen","Factory images, fastboot ZIPs, full OTA ZIPs and payload.bin work."){
                        if(reading)ToolkitProgress(Modifier.fillMaxWidth())
                        else ToolkitButton(onClick=onChoose,enabled=!model.busy,modifier=Modifier.fillMaxWidth()){Text("Choose ROM")}
                    }
                }
            }
            RomPhase.Ready->if(opened!=null){
                item("rom"){RomSummary(opened,rom.name,!model.busy,onChoose)}
                item("contents"){RomContents(opened,model.romFirmware,!model.busy){model.romFirmware=it}}
                item("data"){RomData(model.romErase,!model.busy){model.romErase=it}}
                item("checks"){RomChecks(model.romChecks(opened))}
                item("install"){
                    when{
                        model.fastbootDevice!=null->{
                            val ready=model.romErase!=null&&model.romChecks(opened).none{it.level==RomCheckLevel.Stop}
                            ToolkitButton(onClick={confirm=model.connectionToken},enabled=!model.busy&&ready,modifier=Modifier.fillMaxWidth()){Text(if(model.romErase==null)"Choose Erase or Keep first"else "Install")}
                        }
                        model.device!=null&&model.device?.mode!="Sideload"->ToolkitButton(onClick=onBootloader,enabled=!model.busy,modifier=Modifier.fillMaxWidth()){Text("Reboot ${model.device?.model} to bootloader")}
                        else->Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                            ToolkitButton(onClick=onConnect,enabled=!model.busy,modifier=Modifier.fillMaxWidth()){Text("Connect")}
                            ToolkitNote("Start the phone in its bootloader or fastbootd, then plug it in.")
                        }
                    }
                }
            }
            RomPhase.Installing,RomPhase.Done,RomPhase.Failed->{
                item("progress"){RomProgressCard(model)}
                if(rom.steps.isNotEmpty())item("steps"){RomSteps(rom)}
                if(model.romLog.isNotBlank())item("log"){ToolkitConsole(model.romLog,Modifier.fillMaxWidth().height(280.dp))}
            }
        }
    }
    if(opened!=null&&model.fastbootDevice!=null&&confirm==model.connectionToken)RomConfirm(model,opened){confirm=null}
}

@Composable private fun RomProblem(rom:RomStatus,onSideload:()->Unit){
    ToolkitCard(color=MaterialTheme.colorScheme.errorContainer){
        Text(if(rom.needsRecovery)"Made for recovery"else "Can't be installed",style=MaterialTheme.typography.titleLarge)
        Text(rom.name,style=MaterialTheme.typography.bodySmall,maxLines=2,overflow=TextOverflow.Ellipsis)
        Text(rom.problem,style=MaterialTheme.typography.bodyMedium)
        if(rom.needsRecovery)ToolkitTonalButton(onClick=onSideload,modifier=Modifier.fillMaxWidth()){Text("Open Sideload")}
    }
}

@Composable private fun RomRow(icon:ImageVector,title:String,detail:String?,iconLabel:String?=null,tint:androidx.compose.ui.graphics.Color=LocalContentColor.current,trailing:@Composable ()->Unit={}){
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)){
        Icon(icon,iconLabel,Modifier.size(24.dp),tint=tint)
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)){
            Text(title,style=MaterialTheme.typography.titleSmall)
            if(!detail.isNullOrBlank())Text(detail,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
        trailing()
    }
}

@Composable private fun RomSummary(rom:RomPackage,name:String,enabled:Boolean,onChoose:()->Unit){
    val kind=when(rom.kind){RomPackage.Kind.FACTORY->"Factory images";RomPackage.Kind.IMAGES->"Fastboot images";RomPackage.Kind.PAYLOAD->"Full OTA package"}
    val facts=listOfNotNull(
        kind,rom.products.takeIf{it.isNotEmpty()}?.joinToString(" or ","for "),rom.build.ifBlank{null},rom.securityPatch.ifBlank{null}?.let{"security patch $it"}
    )
    ToolkitCard(if(rom.android.isBlank())kind else "Android ${rom.android}"){
        Text(name,style=MaterialTheme.typography.bodySmall,maxLines=3,overflow=TextOverflow.Ellipsis)
        Text(facts.drop(if(rom.android.isBlank())1 else 0).joinToString(" · ").replaceFirstChar(Char::uppercase),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
        ToolkitTonalButton(onClick=onChoose,enabled=enabled,modifier=Modifier.fillMaxWidth()){Text("Choose another")}
    }
}

@Composable private fun RomContents(rom:RomPackage,firmware:Boolean,enabled:Boolean,onFirmware:(Boolean)->Unit){
    var all by rememberSaveable(rom.name){mutableStateOf(false)}
    fun part(vararg roles:RomPackage.Role)=rom.images.filter{it.role in roles}
    fun size(images:List<RomPackage.Image>)="${images.size} ${if(images.size==1)"image"else "images"} · ${formatBytes(images.sumOf{it.size})}"
    val system=part(RomPackage.Role.SYSTEM,RomPackage.Role.OTHER_SLOT);val boot=part(RomPackage.Role.BOOT);val low=part(RomPackage.Role.BOOTLOADER,RomPackage.Role.RADIO,RomPackage.Role.FIRMWARE)
    ToolkitCard("Contents"){
        RomRow(Icons.Outlined.Android,"System",size(system))
        if(boot.isNotEmpty())RomRow(Icons.Outlined.RocketLaunch,"Boot",size(boot))
        if(low.isNotEmpty())RomRow(Icons.Outlined.Memory,if(rom.kind==RomPackage.Kind.FACTORY)"Bootloader and radio"else "Firmware",size(low)){ToolkitSwitch(firmware,onFirmware,enabled=enabled)}
        if(low.isNotEmpty())Text(when{
            firmware->"If the cable comes out while this is written, the phone may never start again."
            rom.kind==RomPackage.Kind.FACTORY->"The maker's own script installs these too."
            else->"Turn this on only if the ROM's instructions ask for it."
        },style=MaterialTheme.typography.bodySmall,color=if(firmware)MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
        ToolkitTextButton(onClick={all=!all},modifier=Modifier.fillMaxWidth()){Text(if(all)"Hide images"else "Show images")}
        if(all)Column(verticalArrangement=Arrangement.spacedBy(8.dp)){rom.images.forEach{image->
            val skipped=image.role==RomPackage.Role.UNUSED||!firmware&&image in low
            Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){
                Text(image.file,Modifier.weight(1f),style=MaterialTheme.typography.bodySmall)
                Text(if(skipped)"Not installed"else formatBytes(image.size),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }}
    }
}

@Composable private fun RomData(erase:Boolean?,enabled:Boolean,onErase:(Boolean)->Unit){
    ToolkitCard("Data on the phone"){
        // Neither is chosen at first, so the phone is never erased by default.
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            listOf("Erase" to true,"Keep" to false).forEach{(label,value)->ToolkitChip(selected=erase==value,onClick={onErase(value)},label=label,modifier=Modifier.weight(1f),enabled=enabled)}
        }
        Text(when(erase){
            true->"Everything on the phone is deleted."
            false->"Only works when updating the ROM the phone already runs."
            null->"Erase for a different ROM. Keep to update the same one."
        },style=MaterialTheme.typography.bodySmall,color=if(erase==true)MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable private fun RomChecks(checks:List<RomCheck>){
    ToolkitCard("Checks"){
        checks.forEach{check->
            when(check.level){
                RomCheckLevel.Good->RomRow(Icons.Outlined.CheckCircle,check.title,check.detail,"Passed",MaterialTheme.colorScheme.primary)
                RomCheckLevel.Warn->RomRow(Icons.AutoMirrored.Outlined.HelpOutline,check.title,check.detail,"Check yourself")
                RomCheckLevel.Stop->RomRow(Icons.Outlined.ErrorOutline,check.title,check.detail,"Must be fixed",MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable private fun RomSteps(rom:RomStatus){
    ToolkitCard("Steps"){
        rom.steps.forEachIndexed{index,step->
            val done=index<rom.step;val now=index==rom.step
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                Box(Modifier.size(20.dp),contentAlignment=Alignment.Center){when{
                    done->Icon(Icons.Outlined.CheckCircle,"Done",tint=MaterialTheme.colorScheme.primary)
                    now&&rom.running->CircularProgressIndicator(Modifier.size(18.dp),strokeWidth=2.5.dp)
                    now->Icon(Icons.Outlined.ErrorOutline,"Stopped here",tint=MaterialTheme.colorScheme.error)
                    else->Icon(Icons.Outlined.RadioButtonUnchecked,"Waiting",tint=MaterialTheme.colorScheme.outlineVariant)
                }}
                Text(romStepTitle(step),style=MaterialTheme.typography.bodyMedium,color=if(done||now)MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

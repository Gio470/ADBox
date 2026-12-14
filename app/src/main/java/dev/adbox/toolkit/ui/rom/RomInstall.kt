package dev.adbox.toolkit.ui.rom

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.adbox.toolkit.model.*
import dev.adbox.toolkit.rom.RomPackage
import dev.adbox.toolkit.ui.components.*

/** The last look before writing. A ROM that isn't known to fit the phone needs the phone's name typed in. */
@Composable internal fun RomConfirm(model:ADBoxViewModel,rom:RomPackage,onDismiss:()->Unit){
    val token=remember{model.connectionToken};val phone=model.fastbootDevice
    val erase=model.romErase==true
    val word=if(model.romMatchesPhone(rom))null else model.romTargetName()?:"INSTALL"
    var typed by remember{mutableStateOf("")}
    val slot=phone?.variables?.get("current-slot")?.takeIf{it=="a"||it=="b"}
    ToolkitDialog(
        onDismissRequest=onDismiss,title=if(erase)"Erase the phone and install?"else "Install this ROM?",dismiss=dismissAction("Cancel"){onDismiss()},
        confirm=confirmAction(if(erase)"Erase and install"else "Install",enabled=!model.busy&&phone!=null&&token==model.connectionToken&&(word==null||typed.trim().equals(word,true))){onDismiss();model.installRom(token)}
    ){
        Text(model.rom.name,fontWeight=FontWeight.SemiBold)
        Text("${phone?.product} · ${phone?.serial}${if(slot==null)""else " · slot ${slot.uppercase()}"}",style=MaterialTheme.typography.bodySmall)
        Text(if(erase)"All apps, photos, files and accounts on the phone are deleted."else "Back up the phone first.")
        Text("Keep the cable connected and stay nearby. The phone restarts a few times, and Android may ask here for USB access again.")
        Text("Don't install a build older than the one on the phone. Some phones never start again after that.",color=MaterialTheme.colorScheme.error)
        if(word!=null){
            Text("ADBox can't tell if this ROM is for this phone. The wrong one can stop it from starting.",color=MaterialTheme.colorScheme.error)
            ToolkitField(typed,{typed=it},Modifier.fillMaxWidth(),label="Type $word to install anyway")
        }
    }
}

@Composable internal fun RomProgressCard(model:ADBoxViewModel){
    val rom=model.rom
    var stop by remember{mutableStateOf(false)}
    LaunchedEffect(rom.phase){stop=false}
    val failed=rom.phase==RomPhase.Failed;val step=rom.steps.getOrNull(rom.step)
    ToolkitCard(color=if(failed)MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer){
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
            when{
                rom.running->CircularProgressIndicator(Modifier.size(25.dp),strokeWidth=3.dp)
                failed->Icon(Icons.Outlined.ErrorOutline,null,Modifier.size(28.dp))
                else->Icon(Icons.Outlined.CheckCircle,null,Modifier.size(28.dp))
            }
            Text(when{failed->"Installation stopped";rom.phase==RomPhase.Done->"ROM installed";rom.wait!=RomWait.None->"Waiting for the phone";step!=null->romStepTitle(step);else->"Getting ready"},style=MaterialTheme.typography.titleLarge)
        }
        Text(rom.name,style=MaterialTheme.typography.bodySmall,maxLines=2)
        when(rom.phase){
            RomPhase.Installing->{
                if(rom.progress>=0)ToolkitProgress(progress={rom.progress},modifier=Modifier.fillMaxWidth())else ToolkitProgress(Modifier.fillMaxWidth())
                Text(when(rom.wait){
                    RomWait.Permission->"Allow USB access when Android asks."
                    RomWait.Phone->"It is restarting. If it stops in a recovery menu, choose Enter fastboot."
                    RomWait.None->listOfNotNull(step?.let{"Step ${rom.step+1} of ${rom.steps.size}"},rom.detail.ifBlank{null},rom.progress.takeIf{it>=0}?.let{"${(it*100).toInt()}%"}).joinToString(" · ").ifBlank{"Reading the phone"}
                },style=MaterialTheme.typography.bodyMedium)
                if(rom.wait==RomWait.Permission)ToolkitButton(onClick={model.askForRestartedPhone()},modifier=Modifier.fillMaxWidth()){Text("Ask again")}
                Text("Keep the cable connected.",style=MaterialTheme.typography.bodySmall)
                ToolkitTonalButton(onClick={stop=true},enabled=!rom.stopping,modifier=Modifier.fillMaxWidth()){Text(if(rom.stopping)"Stopping"else "Stop")}
            }
            RomPhase.Failed->{
                Text(rom.problem,style=MaterialTheme.typography.bodyMedium)
                Text(if(rom.changed)"The ROM is only partly installed. Keep the phone on, connect it in its bootloader or fastbootd, and install again."else "Nothing was written to the phone.",style=MaterialTheme.typography.bodyMedium,fontWeight=FontWeight.SemiBold)
                ToolkitButton(onClick={model.reviewRom()},enabled=!model.busy,modifier=Modifier.fillMaxWidth()){Text("Back")}
            }
            else->{
                Text(if(rom.restarted)"The phone is restarting. The first start can take 10 minutes."else "Hold the phone's power button to start it.",style=MaterialTheme.typography.bodyMedium)
                Text("If recovery offers a factory reset, accept it.",style=MaterialTheme.typography.bodySmall)
                ToolkitButton(onClick={model.closeRom()},enabled=!model.busy,modifier=Modifier.fillMaxWidth()){Text("Done")}
            }
        }
    }
    if(stop)ToolkitDialog(onDismissRequest={stop=false},title="Stop the installation?",confirm=confirmAction("Stop",destructive=true){stop=false;model.stopRom()},dismiss=dismissAction("Keep going"){stop=false}){Text("The phone may not start until a ROM is installed completely.")}
}

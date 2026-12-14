package dev.adbox.toolkit.ui.tools

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.adbox.toolkit.model.*
import dev.adbox.toolkit.ui.components.*

/** Copies folders and partitions off the device, and back. In Fastboot only partitions can be read. */
@Composable internal fun BackupScreen(model:ADBoxViewModel){
    val boot=model.fastbootDevice
    var partition by rememberSaveable{mutableStateOf(false)};var root by rememberSaveable{mutableStateOf(false)}
    var path by rememberSaveable{mutableStateOf("/sdcard")};var restore by remember{mutableStateOf<Uri?>(null)}
    var name by rememberSaveable(boot?.serial){mutableStateOf("boot"+boot?.variables?.get("current-slot")?.takeIf{it=="a"||it=="b"}?.let{"_$it"}.orEmpty())}
    val save=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")){uri->
        if(uri!=null){if(model.fastbootDevice!=null)model.fastbootBackup(name,uri)else model.backupAdb(path,partition,root,uri)}
    }
    val open=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){restore=it}
    LaunchedEffect(model.connectionToken){restore=null}
    val idle=!model.busy
    ToolkitPage("Backup & restore"){
        item{ToolkitCard{
            if(boot!=null){
                ToolkitField(name,{name=it},Modifier.fillMaxWidth(),label="Partition",enabled=idle)
                ToolkitButton(onClick={save.launch("$name.img")},enabled=idle&&name.matches(Regex("[A-Za-z0-9_.-]{1,128}")),modifier=Modifier.fillMaxWidth()){Text("Back up")}
            }else{
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    ToolkitChip(selected=!partition,onClick={partition=false;path="/sdcard"},label="Folder",enabled=idle)
                    ToolkitChip(selected=partition,onClick={partition=true;path="/dev/block/by-name/boot_a"},label="Partition",enabled=idle)
                }
                ToolkitField(path,{path=it},Modifier.fillMaxWidth(),label="Path",enabled=idle,mono=true)
                Row(verticalAlignment=Alignment.CenterVertically){Text("Use root",Modifier.weight(1f),style=MaterialTheme.typography.titleSmall);ToolkitSwitch(root,{root=it},enabled=idle)}
                ToolkitButton(onClick={save.launch(if(partition)path.substringAfterLast('/')+".img"else "adbox-files.tar")},enabled=idle,modifier=Modifier.fillMaxWidth()){Text("Back up")}
                ToolkitTonalButton(onClick={open.launch(arrayOf("*/*"))},enabled=idle,modifier=Modifier.fillMaxWidth()){Text("Restore")}
            }
        }}
        if(model.busy)item{ToolkitProgress(Modifier.fillMaxWidth())}
        if(model.advancedProgress.isNotBlank())item{ToolkitNote(model.advancedProgress)}
    }
    restore?.let{uri->
        ToolkitDialog(onDismissRequest={restore=null},title="Restore this backup?",confirm=confirmAction("Restore"){restore=null;model.restoreAdb(path,partition,root,uri)},dismiss=dismissAction("Cancel"){restore=null}){
            Text(remember(uri){model.displayName(uri)})
            Text(if(partition)"Everything on $path is overwritten."else "Files in $path with the same names are replaced.")
        }
    }
}

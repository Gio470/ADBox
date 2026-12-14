package dev.adbox.toolkit.ui.fastboot

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.adbox.toolkit.model.*
import dev.adbox.toolkit.ui.components.*
import dev.adbox.toolkit.ui.theme.toolkitColors

/** Everything that writes images. [onImage] picks one, for a one-time boot when true. */
@Composable internal fun FirmwareTools(model:ADBoxViewModel,onImage:(Boolean)->Unit){
    var plan by remember{mutableStateOf(false)}
    val zip=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->if(uri!=null){model.prepareFirmware(listOf(uri),true);plan=true}}
    val several=rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()){uris->if(uris.isNotEmpty()){model.prepareFirmware(uris,false);plan=true}}
    val idle=!model.busy
    Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
        ToolkitActions(buildList{
            add(ToolkitAction(Icons.Outlined.FileUpload,"Flash an image",idle){onImage(false)})
            add(ToolkitAction(Icons.Outlined.PlayArrow,"Boot an image once",idle){onImage(true)})
            add(ToolkitAction(Icons.Outlined.LibraryAdd,"Flash several images",idle){several.launch(arrayOf("*/*"))})
            add(ToolkitAction(Icons.Outlined.FolderZip,"Flash the images in a ZIP",idle){zip.launch(arrayOf("*/*"))})
            if(model.firmware.isNotEmpty())add(ToolkitAction(Icons.Outlined.Checklist,"Continue with ${model.firmware.size} images",idle){plan=true})
            add(ToolkitAction(Icons.Outlined.InstallMobile,"Install a ROM",idle){model.screen=Screen.Rom})
        })
        if(model.advancedProgress.isNotBlank())ToolkitNote(model.advancedProgress)
    }
    if(plan&&(model.busy||model.firmware.isNotEmpty()))FirmwarePlan(model){plan=false}
}

@Composable private fun FirmwarePlan(model:ADBoxViewModel,onDismiss:()->Unit){
    val ready=model.firmware.isNotEmpty()&&!model.busy&&model.firmware.all{it.partition.matches(partitionName)}
    ToolkitDialog(
        onDismissRequest={if(!model.busy)onDismiss()},title="Flash several images",dismiss=dismissAction("Cancel",enabled=!model.busy){onDismiss()},
        confirm=confirmAction("Flash",enabled=ready){onDismiss();model.flashFirmware()}
    ){
        TargetLine(model.fastbootDevice)
        if(model.busy)ToolkitProgress(Modifier.fillMaxWidth())
        LazyColumn(Modifier.heightIn(max=350.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
            items(model.firmware.size){index->
                val item=model.firmware[index]
                Column(verticalArrangement=Arrangement.spacedBy(4.dp)){
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Column(Modifier.weight(1f)){Text(item.name,fontWeight=FontWeight.SemiBold);Text(formatBytes(item.file.length()),color=toolkitColors.summary)}
                        ToolkitIconButton(onClick={model.removeFirmware(index)},enabled=!model.busy){Icon(Icons.Outlined.Close,"Remove ${item.name}")}
                    }
                    ToolkitField(item.partition,{model.editFirmware(index,it)},Modifier.fillMaxWidth(),label="Partition",enabled=!model.busy)
                }
            }
        }
        if(ready)Text("Everything on these partitions is overwritten.")
    }
}

@Composable internal fun LogicalPartitionTools(model:ADBoxViewModel,onDismiss:()->Unit){
    val target=remember{model.fastbootDevice};val token=remember{model.fastbootConnectionToken}
    var action by rememberSaveable{mutableStateOf("create")};var name by rememberSaveable{mutableStateOf("")};var size by rememberSaveable{mutableStateOf("")};var review by remember{mutableStateOf<String?>(null)}
    val megabytes=size.toLongOrNull()?.takeIf{it>0&&it<Long.MAX_VALUE/1048576}
    val ready=name.matches(partitionName)&&(action=="delete"||megabytes!=null)
    ToolkitDialog(
        onDismissRequest=onDismiss,title="Logical partitions",dismiss=dismissAction("Cancel"){onDismiss()},
        confirm=confirmAction("Next",enabled=ready){review="$action-logical-partition:$name"+if(action=="delete")""else ":${megabytes!!*1048576}"}
    ){
        if(target?.userspace==false)Text("Most devices only allow this in fastbootd.",color=toolkitColors.summary)
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(5.dp)){
            listOf("create" to "Create","resize" to "Resize","delete" to "Delete").forEach{(value,label)->ToolkitChip(selected=action==value,onClick={action=value},label=label)}
        }
        ToolkitField(name,{name=it},Modifier.fillMaxWidth(),label="Partition")
        if(action!="delete")ToolkitField(size,{size=it.filter(Char::isDigit)},Modifier.fillMaxWidth(),label="Size in MiB")
    }
    review?.let{command->
        FastbootCommandReview(command,target,{review=null},enabled=!model.busy&&model.fastbootDevice!=null&&token==model.fastbootConnectionToken){review=null;onDismiss();model.runFastboot(command,token)}
    }
}

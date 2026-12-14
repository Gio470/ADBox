package dev.adbox.toolkit.ui.fastboot

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.adbox.toolkit.fastboot.FastbootDiagnostics
import dev.adbox.toolkit.fastboot.FastbootImageSelection
import dev.adbox.toolkit.model.*
import dev.adbox.toolkit.ui.components.*

/** Opens the image picker, for a one-time boot when true, and reviews the chosen file before anything is sent. */
@Composable internal fun rememberFastbootImagePicker(model:ADBoxViewModel):(Boolean)->Unit {
    var fastbootUri by remember{mutableStateOf<Uri?>(null)}
    var bootImage by rememberSaveable{mutableStateOf(false)}
    var imageTargetToken by rememberSaveable{mutableIntStateOf(-1)}
    val image=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->
        if(uri!=null){if(model.fastbootDevice!=null&&imageTargetToken==model.fastbootConnectionToken)fastbootUri=uri else model.notice="The device changed. Choose the image again."}
    }
    fastbootUri?.let{uri->FastbootImageReview(model,uri,bootImage,imageTargetToken){fastbootUri=null}}
    return {boot->bootImage=boot;imageTargetToken=model.fastbootConnectionToken;image.launch(arrayOf("*/*"))}
}

@Composable private fun FastbootImageReview(model:ADBoxViewModel,uri:Uri,boot:Boolean,expectedToken:Int,onDismiss:()->Unit){
    val name=remember(uri){model.displayName(uri)}
    val target=remember(uri,expectedToken){model.fastbootDevice}
    var partition by rememberSaveable(uri.toString(),boot){mutableStateOf(if(boot)"boot"else FastbootImageSelection.suggestedPartition(name))}
    val sameTarget=model.fastbootDevice!=null&&expectedToken==model.fastbootConnectionToken
    val ready=sameTarget&&!model.busy
    val valid=partition.matches(partitionName)
    val base=FastbootImageSelection.baseName(partition)
    ToolkitDialog(
        onDismissRequest=onDismiss,title=if(boot)"Boot this image once?"else "Flash image",dismiss=dismissAction("Cancel"){onDismiss()},
        confirm=confirmAction(if(boot)"Boot"else if(valid)"Flash $partition"else "Flash",enabled=ready&&(boot||valid)){onDismiss();model.flashFastboot(uri,partition,boot,expectedToken)}
    ){
        Text(name,fontWeight=FontWeight.SemiBold)
        TargetLine(target)
        if(!sameTarget)Text("The device changed. Choose the image again.",color=MaterialTheme.colorScheme.error)
        if(boot)Text("It runs from memory. Nothing is written.")
        else {
            ToolkitField(partition,{partition=it},Modifier.fillMaxWidth(),label="Partition",enabled=ready)
            FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp),verticalArrangement=Arrangement.spacedBy(2.dp)){
                listOf("boot","init_boot","vendor_boot","dtbo","recovery","vbmeta","super","system","vendor").forEach{name->ToolkitChip(selected=base==name,onClick={partition=name},enabled=ready,label=name)}
            }
            val values=target?.variables.orEmpty();val active=values["current-slot"]
            if(FastbootDiagnostics.slotNames(values["slot-count"],active).isNotEmpty())Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                listOf("","a","b").forEach{slot->
                    ToolkitChip(
                        selected=valid&&partition==(base+if(slot.isBlank())""else "_$slot"),enabled=ready&&valid&&(slot.isBlank()||base.length<=126),
                        label=if(slot.isBlank())"No slot"else "Slot ${slot.uppercase()}${if(slot==active)" · active"else ""}",
                        onClick={try{partition=FastbootImageSelection.selectSlot(partition,slot)}catch(e:java.io.IOException){model.notice=e.message}}
                    )
                }
            }
            if(valid)Text("Everything on $partition is overwritten.")
        }
    }
}

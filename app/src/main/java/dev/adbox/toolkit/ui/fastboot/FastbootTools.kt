package dev.adbox.toolkit.ui.fastboot

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Help
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.itos.coui.layout.Divider as CouiDivider
import dev.adbox.toolkit.fastboot.FastbootClient
import dev.adbox.toolkit.fastboot.FastbootDiagnostics
import dev.adbox.toolkit.model.*
import dev.adbox.toolkit.ui.components.*
import dev.adbox.toolkit.ui.theme.toolkitColors

/** What the bootloader calls its values, in words. A value without a name here keeps its own. */
private val names=mapOf(
    "serialno" to "Serial number","version" to "Protocol","version-bootloader" to "Bootloader version","version-baseband" to "Baseband version","unlocked" to "Unlocked",
    "secure" to "Secure boot","current-slot" to "Active slot","slot-count" to "Slots","max-download-size" to "Download limit","max-fetch-size" to "Read limit",
    "battery-soc" to "Battery","battery-voltage" to "Battery voltage","slot-successful" to "Started before","slot-unbootable" to "Unbootable","slot-retry-count" to "Tries left",
    "partition-size" to "Size","partition-type" to "File system","is-logical" to "Logical","has-slot" to "Has slots"
)

@Composable private fun FastbootValues(values:Map<String,String>){
    val shown=values.filterValues{it.isNotBlank()&&it!=FastbootDiagnostics.UNAVAILABLE}
    SelectionContainer{Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
        if(shown.isEmpty())Text("Not reported",style=MaterialTheme.typography.bodySmall,color=toolkitColors.summary)
        shown.forEach{(name,value)->
            val key=name.substringBefore(':')
            val size=if(key.endsWith("-size"))FastbootClient.byteSize(value)else null
            Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){
                Text(names[key]?:name,Modifier.weight(1f),style=MaterialTheme.typography.bodySmall,color=toolkitColors.summary)
                Text(size?.let(::formatBytes)?:value,Modifier.weight(1f),fontSize=12.sp,fontFamily=FontFamily.Monospace)
            }
        }
    }}
}

@Composable internal fun FastbootDeviceCard(device:FastbootInfo)=ToolkitCard(device.product){
    FastbootValues(mapOf("Mode" to if(device.userspace)"Fastbootd"else "Bootloader")+(device.variables-setOf("product","is-userspace")))
}

@Composable internal fun FastbootBootloaderTools(model:ADBoxViewModel,device:FastbootInfo,run:(String)->Unit){
    if(device.userspace)return ToolkitNote("Reboot to the bootloader to lock or unlock it.")
    val unlocked=when(device.variables["unlocked"]?.lowercase()){"yes","true","1"->true;"no","false","0"->false;else->null}
    val idle=!model.busy
    ToolkitActions(buildList{
        if(unlocked!=true){
            add(ToolkitAction(Icons.AutoMirrored.Outlined.Help,"Check if it can be unlocked",idle){run("flashing get_unlock_ability")})
            add(ToolkitAction(Icons.Outlined.LockOpen,"Unlock bootloader",idle){run("flashing unlock")})
        }
        if(unlocked!=false)add(ToolkitAction(Icons.Outlined.Lock,"Lock bootloader",idle){run("flashing lock")})
        add(ToolkitAction(Icons.Outlined.LockOpen,"Unlock critical partitions",idle){run("flashing unlock_critical")})
        add(ToolkitAction(Icons.Outlined.Lock,"Lock critical partitions",idle){run("flashing lock_critical")})
    })
}

@Composable internal fun FastbootSlotCard(model:ADBoxViewModel,device:FastbootInfo,slot:String,run:(String)->Unit){
    val active=device.variables["current-slot"]==slot
    ToolkitCard("Slot ${slot.uppercase()}${if(active)" · active"else ""}"){
        model.fastbootDiagnostics?.slots?.get(slot)?.let{FastbootValues(it)}
        if(!active)ToolkitTonalButton(onClick={run("set_active:$slot")},enabled=!model.busy,modifier=Modifier.fillMaxWidth()){Text("Switch to slot ${slot.uppercase()}")}
    }
}

internal val partitionName=Regex("[A-Za-z0-9_.-]{1,128}")

@Composable internal fun FastbootPartitionTools(model:ADBoxViewModel){
    var partition by rememberSaveable{mutableStateOf("boot")}
    var erase by remember{mutableStateOf(false)}
    var logical by remember{mutableStateOf(false)}
    LaunchedEffect(model.fastbootConnectionToken){erase=false;logical=false}
    val idle=!model.busy
    Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
        ToolkitCard{
            ToolkitField(partition,{partition=it},Modifier.fillMaxWidth(),label="Partition",enabled=idle)
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                listOf("boot","init_boot","vendor_boot","dtbo","recovery","vbmeta","super","system","vendor","userdata").forEach{name->ToolkitActionChip(onClick={partition=name},enabled=idle,label=name)}
            }
            ToolkitButton(onClick={model.inspectFastbootPartition(partition)},enabled=idle&&partition.matches(partitionName),modifier=Modifier.fillMaxWidth()){Text("Read details")}
            model.fastbootPartition?.let{result->
                CouiDivider()
                Text(result.name,fontWeight=FontWeight.SemiBold)
                FastbootValues(result.variables)
            }
        }
        ToolkitActions(listOf(
            ToolkitAction(Icons.Outlined.Backup,"Back up a partition",idle){model.screen=Screen.Backup},
            ToolkitAction(Icons.Outlined.DeleteOutline,"Erase a partition",idle){erase=true},
            ToolkitAction(Icons.Outlined.ViewAgenda,"Logical partitions",idle){logical=true}
        ))
    }
    if(erase)EraseDialog(model){erase=false}
    if(logical)LogicalPartitionTools(model){logical=false}
}

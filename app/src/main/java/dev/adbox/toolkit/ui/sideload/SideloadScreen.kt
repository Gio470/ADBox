package dev.adbox.toolkit.ui.sideload

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.adbox.toolkit.model.*
import dev.adbox.toolkit.ui.components.*

@Composable internal fun SideloadScreen(model:ADBoxViewModel,onConnect:()->Unit,onRecovery:()->Unit) {
    var update by remember { mutableStateOf<Uri?>(null) }
    var pickerToken by rememberSaveable { mutableIntStateOf(-1) }
    val device=model.device
    val ready=device?.mode in listOf("Recovery","Sideload")
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri->
        if(uri!=null) {
            if(pickerToken==model.connectionToken&&model.device?.mode in listOf("Recovery","Sideload"))update=uri
            else model.notice="The device changed. Choose the ZIP again."
        }
    }
    val list=rememberLazyListState()
    LaunchedEffect(model.connectionToken) { update=null }
    LaunchedEffect(model.sideload.running) { if(model.sideload.running)list.animateScrollToItem(0) }
    ToolkitPage("Sideload",list) {
        if(model.sideload.phase!=SideloadPhase.Idle)item("progress"){SideloadProgressCard(model.sideload)}
        if(!model.sideload.running)item("start"){
            ToolkitStart(
                Icons.Outlined.SystemUpdate,if(device==null)"No device in recovery"else device.model,
                if(device?.mode=="Android")"Updates are sent to recovery."else "Select Apply update from ADB in recovery."
            ) {
                when {
                    ready->ToolkitButton(onClick={pickerToken=model.connectionToken;picker.launch(arrayOf("*/*"))},enabled=!model.busy,modifier=Modifier.fillMaxWidth()){Text("Choose ZIP")}
                    device?.mode=="Android"->ToolkitButton(onClick=onRecovery,enabled=!model.busy,modifier=Modifier.fillMaxWidth()){Text("Reboot to recovery")}
                    else->ToolkitButton(onClick=onConnect,enabled=!model.busy,modifier=Modifier.fillMaxWidth()){Text("Connect")}
                }
            }
        }
    }
    update?.let { uri->
        ToolkitDialog(
            onDismissRequest={update=null},title="Send this ZIP?",dismiss=dismissAction("Cancel"){update=null},
            confirm=confirmAction("Send",enabled=!model.busy&&pickerToken==model.connectionToken&&ready){update=null;model.adbSideload(uri)}
        ){Text(remember(uri){model.displayName(uri)});Text("Keep the cable connected.")}
    }
}

@Composable private fun SideloadProgressCard(progress:SideloadStatus){
    val clipboard=LocalClipboardManager.current
    val failed=progress.phase==SideloadPhase.Failed
    ToolkitCard(color=if(failed)MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer){
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
            if(progress.running)CircularProgressIndicator(Modifier.size(25.dp),strokeWidth=3.dp)
            else Icon(if(failed)Icons.Outlined.ErrorOutline else Icons.Outlined.CheckCircle,null,Modifier.size(28.dp))
            Text(when(progress.phase){
                SideloadPhase.Preparing->"Checking the ZIP"
                SideloadPhase.Serving->"Sending · ${progress.percent}%"
                SideloadPhase.Waiting->"Waiting for recovery"
                SideloadPhase.Complete->"Sent"
                else->"Stopped"
            },style=MaterialTheme.typography.titleLarge)
        }
        Text(progress.name,style=MaterialTheme.typography.bodySmall,maxLines=2,overflow=TextOverflow.Ellipsis)
        when(progress.phase){
            SideloadPhase.Preparing,SideloadPhase.Waiting->ToolkitProgress(Modifier.fillMaxWidth())
            SideloadPhase.Serving->{
                ToolkitProgress(progress={progress.coverage},modifier=Modifier.fillMaxWidth())
                Text("${formatBytes(progress.uniqueBytes)} of ${formatBytes(progress.totalBytes)}",style=MaterialTheme.typography.bodySmall)
            }
            else->Unit
        }
        if(progress.message.isNotBlank())Text(progress.message,style=MaterialTheme.typography.bodySmall)
        if(failed)ToolkitTextButton(onClick={clipboard.setText(AnnotatedString("${progress.target}\n${progress.name}\n${progress.message}"))}){Text("Copy details")}
    }
}

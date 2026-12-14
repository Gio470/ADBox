package dev.adbox.toolkit.ui.tools

import dev.adbox.fina.ui.component.coui.ManagerTopBarButton
import com.itos.coui.menu.CouiMenuItem
import dev.adbox.fina.ui.component.coui.ManagerMoreIcon
import dev.adbox.fina.ui.component.coui.ManagerTopBarMenu
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.adbox.toolkit.model.*
import dev.adbox.toolkit.ui.components.*

@Composable internal fun LogcatScreen(model:ADBoxViewModel,onRecordingExport:()->Unit,onExport:()->Unit) {
    var query by rememberSaveable { mutableStateOf("") };var severity by rememberSaveable { mutableStateOf("All") }
    val lines=remember(model.logs,query,severity) { model.logs.lineSequence().filter { it.contains(query,true)&&(severity=="All"||(severity=="Errors"&&it.contains(" E "))||(severity=="Warnings"&&it.contains(" W "))) }.toList() }
    var menu by remember { mutableStateOf(false) }
    ToolkitToolPage("Logcat",actions={
        ManagerTopBarButton(onClick={model.refreshLogs()},enabled=!model.busy&&!model.recording){Icon(Icons.Outlined.Refresh,"Refresh")}
        ManagerTopBarMenu(menu,{menu=it},listOf(
            CouiMenuItem(onExport,"Save this log",enabled=model.logs.isNotBlank()&&!model.busy),
            CouiMenuItem(onRecordingExport,"Save last recording",enabled=!model.busy)
        ),{menu=false;it()}){ManagerMoreIcon("More")}
    }) {
        ToolkitField(query,{query=it},Modifier.fillMaxWidth(),label="Search")
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            listOf("All","Errors","Warnings").forEach { ToolkitChip(selected=severity==it,onClick={severity=it},label=it) }
            ToolkitChip(selected=model.liveLogs,onClick=model::toggleLiveLogs,enabled=!model.recording,label="Live")
        }
        ToolkitConsole(remember(lines){lines.joinToString("\n")},Modifier.weight(1f).fillMaxWidth(),if(model.logs.isBlank())"No log yet"else "Nothing found")
        ToolkitTonalButton(onClick=model::toggleRecording,enabled=model.device!=null&&!model.busy,modifier=Modifier.fillMaxWidth()) {Text(if(model.recording)"Stop recording"else "Record")}
    }
}

/** The pickers and dialogs Logcat opens. The app holds them, not the page, so a picked file still counts if the page closes. */
internal class LogPrompts(val exportRecording:()->Unit,val export:()->Unit)

@Composable internal fun rememberLogPrompts(model:ADBoxViewModel):LogPrompts {
    val exportRecorded=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")){uri->if(uri!=null)model.exportRecording(uri)}
    val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")){uri->if(uri!=null)model.saveBytes(uri,model.logs.toByteArray())}
    return LogPrompts({exportRecorded.launch("adbox-recorded-logcat.txt")}){export.launch("adbox-logcat.txt")}
}

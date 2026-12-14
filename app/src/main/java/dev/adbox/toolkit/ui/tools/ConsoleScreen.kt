package dev.adbox.toolkit.ui.tools

import dev.adbox.fina.ui.component.coui.ManagerTopBarButton
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.adbox.toolkit.model.*
import dev.adbox.toolkit.ui.components.*

@Composable internal fun ConsoleScreen(model:ADBoxViewModel) {
    var command by rememberSaveable { mutableStateOf("") }
    var history by rememberSaveable { mutableStateOf(false) }
    ToolkitToolPage("Console",actions={ManagerTopBarButton(onClick={history=!history}){Icon(Icons.Outlined.History,"Command history")}}) {
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            listOf("Device" to "getprop","Processes" to "ps -A","Battery" to "dumpsys battery","Storage" to "df -h").forEach { (title,value)->ToolkitActionChip(onClick={command=value},label=title) }
        }
        if(history)ToolkitCard(modifier=Modifier.heightIn(max=160.dp)) { Column(Modifier.verticalScroll(rememberScrollState())) {
            if(model.history.isEmpty())Text("No commands yet",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            model.history.forEach { previous->Text(previous,Modifier.fillMaxWidth().clickable{command=previous;history=false}.padding(vertical=10.dp),fontFamily=FontFamily.Monospace,fontSize=12.sp) }
        } }
        ToolkitConsole(model.output,Modifier.weight(1f).fillMaxWidth())
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            ToolkitField(command,{command=it},modifier=Modifier.weight(1f),label="Command",minLines=1,maxLines=3,mono=true,enabled=!model.shellRunning)
            ToolkitIconButton(onClick={if(model.shellRunning)model.stopShell()else model.runShell(command)},enabled=model.shellRunning||command.isNotBlank(),modifier=Modifier.size(52.dp)) {
                Icon(if(model.shellRunning)Icons.Outlined.Stop else Icons.Outlined.PlayArrow,if(model.shellRunning)"Stop command"else "Run command")
            }
        }
    }
}

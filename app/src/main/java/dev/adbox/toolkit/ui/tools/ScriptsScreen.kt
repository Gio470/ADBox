package dev.adbox.toolkit.ui.tools

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.adbox.fina.ui.component.coui.ManagerTopBarButton
import dev.adbox.toolkit.model.*
import dev.adbox.toolkit.ui.components.*

@Composable internal fun ScriptsScreen(model:ADBoxViewModel){
    var opened by rememberSaveable{mutableStateOf<String?>(null)}
    // The name of the script being changed, or "" for a new one.
    var edited by rememberSaveable{mutableStateOf<String?>(null)}
    ToolkitPage("Scripts",actions={ManagerTopBarButton(onClick={edited=""}){Icon(Icons.Outlined.Add,"New script")}}){
        if(model.scripts.isEmpty())item{ToolkitEmptyMessage("No scripts",Icons.Outlined.Code)}
        else item{ToolkitActions(model.scripts.map{script->ToolkitAction(Icons.Outlined.Code,script.name){opened=script.name}})}
    }
    model.scripts.firstOrNull{it.name==opened}?.let{script->
        val token=remember{model.connectionToken}
        val ready=model.device!=null&&model.device?.mode!="Sideload"&&!model.shellRunning&&token==model.connectionToken
        ToolkitDialog(onDismissRequest={opened=null},title=script.name,confirm=confirmAction("Run",enabled=ready){opened=null;model.runScript(script)},dismiss=dismissAction("Close"){opened=null}){
            Text(script.body,Modifier.heightIn(max=260.dp).verticalScroll(rememberScrollState()),fontFamily=FontFamily.Monospace,fontSize=12.sp)
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                ToolkitTonalButton(onClick={opened=null;edited=script.name},modifier=Modifier.weight(1f)){Text("Edit")}
                ToolkitTonalButton(onClick={opened=null;model.deleteScript(script.name)},destructive=true,modifier=Modifier.weight(1f)){Text("Delete")}
            }
        }
    }
    edited?.let{original->
        var name by rememberSaveable{mutableStateOf(original)}
        var body by rememberSaveable{mutableStateOf(model.scripts.firstOrNull{it.name==original}?.body.orEmpty())}
        ToolkitDialog(
            onDismissRequest={edited=null},title=if(original.isEmpty())"New script"else "Edit script",dismiss=dismissAction("Cancel"){edited=null},
            confirm=confirmAction("Save",enabled=name.isNotBlank()&&body.isNotBlank()){edited=null;if(original.isNotEmpty())model.deleteScript(original);model.saveScript(name.trim(),body)}
        ){
            ToolkitField(name,{name=it},Modifier.fillMaxWidth(),label="Name")
            ToolkitField(body,{body=it},Modifier.fillMaxWidth(),label="Commands",minLines=5,maxLines=12,mono=true)
        }
    }
}

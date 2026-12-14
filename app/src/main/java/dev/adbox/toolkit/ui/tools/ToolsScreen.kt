package dev.adbox.toolkit.ui.tools

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import dev.adbox.fina.ui.component.coui.*
import dev.adbox.toolkit.model.*
import dev.adbox.toolkit.ui.components.*
import dev.adbox.toolkit.ui.connection.targetMode
import dev.adbox.toolkit.ui.navigation.*

/** The Tools tab: every tool in its group. [open] shows one. */
@Composable internal fun ToolsScreen(open:(Screen)->Unit)=ToolkitPage("Tools") {
    ToolGroup.entries.forEach { group->
        item(group.name){ToolkitActions(tools.filter{it.group==group}.map{tool->ToolkitAction(tool.icon,tool.title){open(tool.screen)}},group.title)}
    }
}

/** Stands in for a tool while no ADB device is connected. */
@Composable internal fun EmptyTool(screen:Screen,model:ADBoxViewModel,onConnect:()->Unit){
    val tool=toolkitTool(screen)
    val other=when{model.fastbootDevice!=null->Screen.Fastboot;model.device?.mode=="Sideload"->Screen.Sideload;else->null}
    ToolkitPage(tool?.title.orEmpty()){
        item{
            ToolkitStart(
                tool?.icon?:Icons.Outlined.Build,if(other==null)"No device"else "Not available in ${targetMode(model).lowercase()}",
                if(other==null)"Turn on USB debugging on it, then plug it in."else "Start the device normally to use this."
            ){
                if(other==null)ToolkitButton(onClick=onConnect,enabled=!model.busy,modifier=Modifier.fillMaxWidth()){Text("Connect")}
                else ToolkitTonalButton(onClick={model.screen=other},modifier=Modifier.fillMaxWidth()){Text("Open ${other.name}")}
            }
        }
    }
}

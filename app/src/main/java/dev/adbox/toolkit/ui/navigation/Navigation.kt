package dev.adbox.toolkit.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Subject
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.graphics.vector.ImageVector
import dev.adbox.fina.ui.component.bottombar.BottomBarDestination
import dev.adbox.toolkit.model.Screen

internal enum class ToolGroup(val title:String){Shell("Shell"),Content("Files & apps"),Device("Device")}
internal data class Tool(val screen:Screen,val group:ToolGroup,val title:String,val icon:ImageVector)

/** Every page of the Tools tab. Its list and the page titles read from here. */
internal val tools=listOf(
    Tool(Screen.Console,ToolGroup.Shell,"Console",Icons.Outlined.Terminal),
    Tool(Screen.Terminal,ToolGroup.Shell,"Terminal",Icons.Outlined.Keyboard),
    Tool(Screen.Scripts,ToolGroup.Shell,"Scripts",Icons.Outlined.Code),
    Tool(Screen.Files,ToolGroup.Content,"Files",Icons.Outlined.Folder),
    Tool(Screen.Apps,ToolGroup.Content,"Apps",Icons.Outlined.Apps),
    Tool(Screen.Backup,ToolGroup.Content,"Backup & restore",Icons.Outlined.Backup),
    Tool(Screen.Mirror,ToolGroup.Device,"Screen control",Icons.Outlined.Cast),
    Tool(Screen.Logcat,ToolGroup.Device,"Logcat",Icons.AutoMirrored.Outlined.Subject)
)

/** The tab a page belongs to. The ROM installer opens from Fastboot, every other page that is not a tab itself from Tools. */
internal fun tabOf(screen:Screen)=when(screen){
    Screen.Home->BottomBarDestination.Home
    Screen.Fastboot,Screen.Rom->BottomBarDestination.Fastboot
    Screen.Sideload->BottomBarDestination.Sideload
    Screen.Settings->BottomBarDestination.Setting
    else->BottomBarDestination.Tools
}
internal val BottomBarDestination.screen get()=when(this){
    BottomBarDestination.Home->Screen.Home
    BottomBarDestination.Tools->Screen.Tools
    BottomBarDestination.Fastboot->Screen.Fastboot
    BottomBarDestination.Sideload->Screen.Sideload
    BottomBarDestination.Setting->Screen.Settings
}
internal fun toolkitTool(screen:Screen)=tools.firstOrNull{it.screen==screen}

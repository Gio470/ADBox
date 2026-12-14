package dev.adbox.toolkit.ui.tools

import dev.adbox.fina.ui.component.coui.ManagerTopBarButton
import androidx.compose.foundation.lazy.LazyListScope
import com.itos.coui.menu.CouiMenuItem
import dev.adbox.fina.ui.component.coui.ManagerMoreIcon
import dev.adbox.fina.ui.component.coui.ManagerTopBarMenu
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import dev.adbox.toolkit.model.*
import dev.adbox.toolkit.ui.components.*

@Composable internal fun AppsScreen(model:ADBoxViewModel,onInstall:()->Unit,onSelect:(String)->Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var menu by remember { mutableStateOf(false) }
    fun LazyListScope.packages(names:List<String>)=itemsIndexed(names,key={_,it->it},contentType={_,_->"package"}) { index,pkg->
        ToolkitListRow(index,names.size,Icons.Outlined.Apps,pkg.substringAfterLast('.'),pkg,onClick={onSelect(pkg)},enabled=!model.busy){ManagerMoreIcon("App actions")}
    }
    ToolkitSearchPage("Apps","Search apps",query,{query=it},actions={
        ManagerTopBarButton(onClick=onInstall,enabled=!model.busy){Icon(Icons.Outlined.Add,"Install an app")}
        ManagerTopBarMenu(menu,{menu=it},listOf(
            CouiMenuItem(model::refreshApps,"Refresh",enabled=!model.busy),
            CouiMenuItem({model.includeSystem=!model.includeSystem;model.refreshApps()},"System apps",enabled=!model.busy,checked=model.includeSystem)
        ),{menu=false;it()}){ManagerMoreIcon("More")}
    },results={_->
        val found=if(query.isBlank())emptyList()else model.packages.filter{it.contains(query.trim(),true)}
        if(query.isNotBlank()&&found.isEmpty())item("none"){ToolkitEmptyMessage("No apps found")}
        packages(found)
    }) {
        if(model.packages.isEmpty()&&!model.busy)item("empty"){ToolkitEmptyMessage("No apps",Icons.Outlined.Apps)}
        packages(model.packages)
    }
}

/** The pickers and dialogs Apps opens. The app holds them, not the page, so a picked file still counts if the page closes. */
internal class AppPrompts(val install:()->Unit,val show:(String)->Unit)

@Composable internal fun rememberAppPrompts(model:ADBoxViewModel):AppPrompts {
    var selectedPackage by remember{mutableStateOf<String?>(null)}
    var uninstall by remember{mutableStateOf<String?>(null)}
    var installUri by remember{mutableStateOf<Uri?>(null)}
    var exportPackageName by rememberSaveable{mutableStateOf("")}
    val install=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->installUri=uri}
    val exportApk=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")){uri->if(uri!=null)model.exportPackage(exportPackageName,uri)}
    LaunchedEffect(model.connectionToken){selectedPackage=null;uninstall=null;installUri=null}
    val clipboard=LocalClipboardManager.current
    selectedPackage?.let {pkg->
        ToolkitDialog(onDismissRequest={selectedPackage=null},title=pkg.substringAfterLast('.'),confirm=confirmAction("Close"){selectedPackage=null}){
            Text(pkg,fontFamily=FontFamily.Monospace,fontSize=12.sp)
            ToolkitTonalButton(onClick={selectedPackage=null;model.launchApp(pkg)},modifier=Modifier.fillMaxWidth()){Text("Open")}
            ToolkitTonalButton(onClick={clipboard.setText(AnnotatedString(pkg));selectedPackage=null},modifier=Modifier.fillMaxWidth()){Text("Copy name")}
            ToolkitTonalButton(onClick={selectedPackage=null;exportPackageName=pkg;exportApk.launch("$pkg.apks")},modifier=Modifier.fillMaxWidth()){Text("Save as APKS")}
            ToolkitTonalButton(onClick={selectedPackage=null;uninstall=pkg},destructive=true,modifier=Modifier.fillMaxWidth()){Text("Uninstall")}
        }
    }
    uninstall?.let {pkg->
        ToolkitDialog(onDismissRequest={uninstall=null},title="Uninstall this app?",confirm=confirmAction("Uninstall",destructive=true){uninstall=null;model.uninstall(pkg)},dismiss=dismissAction("Cancel"){uninstall=null}){
            Text(pkg,fontFamily=FontFamily.Monospace,fontSize=12.sp);Text("Its data is deleted too.")
        }
    }
    installUri?.let {uri->
        ToolkitDialog(onDismissRequest={installUri=null},title="Install this app?",confirm=confirmAction("Install"){installUri=null;model.install(uri)},dismiss=dismissAction("Cancel"){installUri=null}){
            Text(remember(uri){model.displayName(uri)})
        }
    }
    return AppPrompts({install.launch(arrayOf("*/*"))}){selectedPackage=it}
}

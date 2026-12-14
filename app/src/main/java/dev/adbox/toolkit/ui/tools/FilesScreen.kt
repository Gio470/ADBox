package dev.adbox.toolkit.ui.tools

import dev.adbox.fina.ui.component.coui.ManagerTopBarButton
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.ui.text.input.ImeAction
import dev.adbox.fina.ui.component.coui.ManagerMoreIcon
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.adbox.toolkit.adb.SyncTransfer
import dev.adbox.toolkit.model.*
import dev.adbox.toolkit.ui.components.*

@Composable internal fun FilesScreen(model:ADBoxViewModel,onUpload:()->Unit,onActions:(SyncTransfer.Entry)->Unit,onDownload:(SyncTransfer.Entry)->Unit) {
    var path by remember(model.remotePath) { mutableStateOf(model.remotePath) }
    var query by rememberSaveable { mutableStateOf("") }
    val parent=model.remotePath.trimEnd('/').substringBeforeLast('/',"").ifBlank{"/"}
    fun LazyListScope.entries(entries:List<SyncTransfer.Entry>,close:()->Unit={})=itemsIndexed(entries,key={_,it->"file:${it.name}"},contentType={_,it->if(it.directory)"folder"else "file"}) { index,entry->
        ToolkitListRow(index,entries.size,if(entry.directory)Icons.Outlined.Folder else Icons.Outlined.Description,entry.name,if(entry.directory)null else formatBytes(entry.size),
            onClick={if(entry.directory){close();model.browse("${model.remotePath.trimEnd('/')}/${entry.name}")}else onDownload(entry)},enabled=!model.busy) {
            IconButton(onClick={onActions(entry)},enabled=!model.busy){ManagerMoreIcon("Actions for ${entry.name}")}
        }
    }
    // What was found for another name is not a result of this one.
    LaunchedEffect(query){if(model.searchResults.isNotEmpty())model.searchFiles("")}
    // Back goes up a folder first, and leaves the page from the top one.
    BackHandler(model.remotePath.trimEnd('/').count{it=='/'}>1&&!model.busy){model.browse(parent)}
    ToolkitSearchPage("Files","Search files",query,{query=it},actions={
        ManagerTopBarButton(onClick=onUpload,enabled=!model.busy){Icon(Icons.Outlined.FileUpload,"Upload a file")}
        ManagerTopBarButton(onClick={model.browse()},enabled=!model.busy){Icon(Icons.Outlined.Refresh,"Refresh folder")}
    },results={close->
        val here=if(query.isBlank())emptyList()else model.files.filter{it.name.contains(query.trim(),true)}
        if(query.isNotBlank())item("subfolders"){
            Column(Modifier.fillMaxWidth().padding(bottom=12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                ToolkitTonalButton(onClick={model.searchFiles(query.trim())},enabled=!model.busy,modifier=Modifier.fillMaxWidth()){Text("Search subfolders too")}
                if(here.isEmpty())ToolkitNote("Nothing found in this folder.")
            }
        }
        entries(here,close)
        val deep=if(query.isBlank())emptyList()else model.searchResults.distinct()
        if(deep.isNotEmpty())item("deep"){ToolkitGroupTitle("In subfolders")}
        itemsIndexed(deep,key={_,it->"search:$it"},contentType={_,_->"search"}) { index,result->
            ToolkitListRow(index,deep.size,Icons.Outlined.Description,result.substringAfterLast('/'),result.substringBeforeLast('/'),{close();model.browse(result.substringBeforeLast('/').ifBlank{"/"})},enabled=!model.busy)
        }
    }) {
        item("path"){
            Row(Modifier.padding(bottom=12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                ToolkitIconButton(onClick={model.browse(parent)},enabled=!model.busy){Icon(Icons.Outlined.ArrowUpward,"Parent folder")}
                ToolkitField(path,{path=it},Modifier.weight(1f),label="Folder",mono=true,keyboardOptions=KeyboardOptions(imeAction=ImeAction.Go),keyboardActions=KeyboardActions(onGo={if(path.isNotBlank()&&!model.busy)model.browse(path)}))
                ToolkitIconButton(onClick={model.browse(path)},enabled=!model.busy&&path.isNotBlank()){Icon(Icons.AutoMirrored.Outlined.ArrowForward,"Open folder")}
            }
        }
        if(model.files.isEmpty()&&!model.busy)item("empty"){ToolkitEmptyMessage("Empty folder",Icons.Outlined.FolderOpen)}
        entries(model.files)
    }
}

/** The pickers and dialogs Files opens. The app holds them, not the page, so a picked file still counts if the page closes. */
internal class FilePrompts(val upload:()->Unit,val show:(SyncTransfer.Entry)->Unit,val download:(SyncTransfer.Entry)->Unit)

@Composable internal fun rememberFilePrompts(model:ADBoxViewModel):FilePrompts {
    var selectedFile by remember{mutableStateOf<SyncTransfer.Entry?>(null)}
    var downloadPath by rememberSaveable{mutableStateOf("")}
    val pull=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")){uri->if(uri!=null)model.pull(downloadPath,uri)}
    val push=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){uri->if(uri!=null)model.push(uri)}
    val download={entry:SyncTransfer.Entry->downloadPath="${model.remotePath.trimEnd('/')}/${entry.name}";pull.launch(entry.name)}
    selectedFile?.let{entry->FileActionDialog(model,entry,{selectedFile=null}){selectedFile=null;download(entry)}}
    return FilePrompts({push.launch(arrayOf("*/*"))},{selectedFile=it},download)
}

@Composable private fun FileActionDialog(model:ADBoxViewModel,entry:SyncTransfer.Entry,onDismiss:()->Unit,onDownload:()->Unit){
    var name by rememberSaveable{mutableStateOf(entry.name)};var erase by remember{mutableStateOf(false)}
    ToolkitDialog(onDismissRequest=onDismiss,title=entry.name,confirm=confirmAction("Close"){onDismiss()}){
        if(!entry.directory)ToolkitTonalButton(onClick=onDownload,modifier=Modifier.fillMaxWidth()){Text("Download")}
        ToolkitField(name,{name=it},Modifier.fillMaxWidth(),label="Name")
        ToolkitTonalButton(onClick={onDismiss();model.renameFile(entry.name,name)},enabled=name.isNotBlank()&&name!=entry.name,modifier=Modifier.fillMaxWidth()){Text("Rename")}
        ToolkitTonalButton(onClick={erase=true},destructive=true,modifier=Modifier.fillMaxWidth()){Text("Delete")}
    }
    if(erase)ToolkitDialog(onDismissRequest={erase=false},title="Delete ${entry.name}?",confirm=confirmAction("Delete",destructive=true){erase=false;onDismiss();model.deleteFile(entry.name)},dismiss=dismissAction("Cancel"){erase=false}){
        Text(if(entry.directory)"Everything in this folder is deleted."else "It can't be restored.")
    }
}

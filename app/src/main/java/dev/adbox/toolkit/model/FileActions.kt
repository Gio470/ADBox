package dev.adbox.toolkit.model

import android.net.Uri
import dev.adbox.toolkit.adb.SyncTransfer
import kotlinx.coroutines.*
import java.io.*

// Browsing the target and moving files to and from it.

internal fun ADBoxViewModel.browse(path: String = remotePath) {
    val epoch=generation
    val key=epoch to path
    if(fileLoadKey==key)return
    fileLoadKey=key
    val request=++browseRequest
    work("Opening folder") {
        try {
            val s=requireSession();val result=withContext(Dispatchers.IO){SyncTransfer.list(s.open("sync:"),path)}
            if(epoch==generation&&request==browseRequest){remotePath=path;files=result;filesLoaded=true;searchResults=emptyList();status="${result.size} items"}
        } finally { if(request==browseRequest)fileLoadKey=null }
    }
}

internal fun ADBoxViewModel.pull(path: String, destination: Uri) = work("Saving file") {
    val s=requireSession()
    val count=withContext(Dispatchers.IO){writeTo(destination){SyncTransfer.pull(s.open("sync:"),path,it)}}
    notice="Saved ${formatBytes(count)}"
}

internal fun ADBoxViewModel.push(uri: Uri) = work("Uploading file") {
    val s=requireSession();val path=remotePath;val name=displayName(uri).replace(Regex("[/\\\\\\u0000]"),"_")
    withContext(Dispatchers.IO){context.contentResolver.openInputStream(uri)?.use{SyncTransfer.push(s.open("sync:"),"${path.trimEnd('/')}/$name",it)}?:throw IOException("Can't read the chosen file")}
    notice="Uploaded $name";browse(path)
}

internal fun ADBoxViewModel.searchFiles(query:String){val request=++searchRequest;if(query.isBlank()){searchResults=emptyList();return};val s=session?:return;val path=remotePath;val epoch=generation;work("Searching files"){val result=withContext(Dispatchers.IO){readText(s,"find ${quote(path)} -iname ${quote("*$query*")} 2>/dev/null | head -n 200",128000).lineSequence().filter{it.startsWith('/')}.take(200).distinct().toList()};if(epoch==generation&&path==remotePath&&request==searchRequest)searchResults=result}}
internal fun ADBoxViewModel.renameFile(name:String,newName:String){if(newName.isBlank()||newName in listOf(".","..")||newName.any{it=='/'||it=='\u0000'}){notice="A name can't contain a slash";return};val s=session?:return;val path=remotePath;work("Renaming file"){withContext(Dispatchers.IO){readText(s,"mv -- ${quote("${path.trimEnd('/')}/$name")} ${quote("${path.trimEnd('/')}/$newName")}")};browse(path)}}
internal fun ADBoxViewModel.deleteFile(name:String){if(name.isBlank()||name in listOf(".","..")||name.contains('/'))return;val s=session?:return;val path=remotePath;work("Deleting $name"){withContext(Dispatchers.IO){readText(s,"rm -rf -- ${quote("${path.trimEnd('/')}/$name")}")};browse(path)}}

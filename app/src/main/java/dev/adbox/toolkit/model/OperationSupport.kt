package dev.adbox.toolkit.model

import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.lifecycle.viewModelScope
import dev.adbox.toolkit.adb.AdbResponses
import dev.adbox.toolkit.usb.Session
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import java.io.*

// Helpers the feature files share.

internal fun ADBoxViewModel.work(label: String, action: suspend () -> Unit): Job = viewModelScope.launch {
    operations++; status = label
    val adb = session; val boot = fastboot
    try { action() } catch (e: CancellationException) { throw e } catch (e: Exception) {
        // What was being read when the cable came out says nothing to the person holding it.
        val dropped = adb?.connected() == false || boot?.isConnected == false
        notice = if (dropped) "The device disconnected" else e.message ?: "It didn't work"; status = if (dropped) "Disconnected" else "Failed"
        if (session?.connected() != true && device != null) { device = null; files = emptyList(); packages = emptyList(); stopLogs() }
        if(fastboot?.isConnected!=true&&fastbootDevice!=null)fastbootDevice=null
    } finally { operations-- }
}

internal fun ADBoxViewModel.requireSession(): Session = session?.takeIf(Session::connected) ?: throw IOException("Connect a device first")
internal fun ADBoxViewModel.requireFastboot()=fastboot?.takeIf{it.isConnected}?:throw IOException("Connect a Fastboot device first")
internal fun ADBoxViewModel.readText(s: Session, command: String, limit: Int = 256000): String {
    val marker=AdbResponses.marker()
    return s.open("shell:${AdbResponses.shell(command,marker)}").use { channel ->
    val result=AdbResponses.readShell(channel.input(),marker,limit,null)
    if (!s.connected()) throw IOException("The device disconnected")
    if(result.exitCode!=0&&!result.truncated)throw IOException(result.text.trim().ifBlank{"Command exited with status ${result.exitCode}"})
    result.text
    }
}

/** Retain only the latest full snapshot instead of scheduling one UI task per USB read. */
internal suspend fun <T> ADBoxViewModel.coalescedText(
    accepts: () -> Boolean,
    publish: (String) -> Unit,
    read: suspend ((String) -> Unit) -> T
): T = coroutineScope {
    val updates = Channel<String>(Channel.CONFLATED)
    val renderer = launch {
        for (text in updates) {
            if (accepts()) publish(text)
            delay(50)
        }
    }
    try {
        read { updates.trySend(it) }
    } finally {
        updates.close()
        renderer.cancelAndJoin()
        updates.tryReceive().getOrNull()?.let { if (accepts()) publish(it) }
    }
}

internal fun ADBoxViewModel.displayName(uri: Uri): String {
    context.contentResolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null)?.use { cursor -> if(cursor.moveToFirst())return cursor.getString(0) }
    return "upload.bin"
}

/** Writes the file the user chose. One that ends up half written is deleted, so it can't pass for a good backup. */
internal fun <T> ADBoxViewModel.writeTo(uri:Uri,write:(OutputStream)->T):T{
    val out=context.contentResolver.openOutputStream(uri)?:throw IOException("Can't write to the chosen file")
    try{return out.use(write)}catch(e:Exception){runCatching{DocumentsContract.deleteDocument(context.contentResolver,uri)};throw e}
}
internal fun ADBoxViewModel.saveBytes(uri:Uri,bytes:ByteArray) = work("Saving") {withContext(Dispatchers.IO){writeTo(uri){it.write(bytes)}};notice="Saved"}
/** No image or update is this large, but a damaged or made up ZIP can claim to be. */
internal fun copyTo(file:File,input:InputStream)=file.outputStream().use{out->val bytes=ByteArray(65536);var copied=0L;while(true){val n=input.read(bytes);if(n<0)break;copied+=n;if(copied>32L*1024*1024*1024)throw IOException("The file is larger than 32 GB");out.write(bytes,0,n)}}
internal suspend fun ADBoxViewModel.stage(uri:Uri,suffix:String=".bin"):File=withContext(Dispatchers.IO){
    val file=File.createTempFile("adbox-stage-",suffix,context.cacheDir)
    try{context.contentResolver.openInputStream(uri)?.use{input->copyTo(file,input)}?:throw IOException("Can't read the chosen file");if(file.length()==0L)throw IOException("The file is empty");file}catch(e:Exception){file.delete();throw e}
}

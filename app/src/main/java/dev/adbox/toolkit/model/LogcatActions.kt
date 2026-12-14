package dev.adbox.toolkit.model

import android.net.Uri
import androidx.lifecycle.viewModelScope
import dev.adbox.toolkit.FastbootOperationService
import dev.adbox.toolkit.adb.ShellV2
import kotlinx.coroutines.*
import java.io.*

// Reading, following and recording the target's log.

internal fun ADBoxViewModel.refreshLogs(background: Boolean = false): Job {
    logReadJob?.takeIf { it.isActive }?.let { return it }
    val epoch=generation
    val action: suspend () -> Unit = { val s=requireSession();val result=withContext(Dispatchers.IO){readText(s,"logcat -d -v threadtime -t 400",256000)};if(epoch==generation){logs=result;logsLoaded=true;if(!background)status="Logs updated"} }
    val job=if(background)viewModelScope.launch {
        try { action() } catch(e:CancellationException) { throw e } catch(e:Exception) { if(epoch==generation){notice=e.message;stopLogs()} }
    } else work("Reading the log",action)
    logReadJob=job
    return job
}

internal fun ADBoxViewModel.toggleLiveLogs() {
    if(liveLogs){stopLogs();return}
    if(device==null){notice="Connect a device first";return}
    liveLogs=true
    logJob=viewModelScope.launch { while(isActive&&session?.connected()==true){if(uiVisible&&screen==Screen.Logcat&&!recording&&!busy)refreshLogs(background=true).join();delay(3000)};liveLogs=false }
}

internal fun ADBoxViewModel.stopLogs(){liveLogs=false;logJob?.cancel();logJob=null;logReadJob?.cancel();logReadJob=null}

internal fun ADBoxViewModel.toggleRecording() {
    val id=activeConnectionId?:return
    if(id in recordingIds){recordJobs.remove(id)?.cancel();recordChannels.remove(id)?.let{c->viewModelScope.launch(Dispatchers.IO){runCatching{c.close()}}};return}
    val s=session?:return
    val initialText=logs
    val file=File(context.filesDir,"logcat-${device?.serial?.replace(Regex("[^A-Za-z0-9_.-]"),"_")?.take(32)}-${System.currentTimeMillis()}.txt")
    lastRecording=file;recordingIds=recordingIds+id
    recordJobs[id]=viewModelScope.launch {
        FastbootOperationService.retain(context,"log:$id","Recording the log")
        try {
            coalescedText({activeConnectionId==id},{logs=it;logsLoaded=true}) { update->withContext(Dispatchers.IO) {
                val c=s.open("shell,v2,raw:logcat -v threadtime");recordChannels[id]=c
                c.use { file.outputStream().buffered(65536).use { out->
                    val preview=StringBuilder(initialText);var written=0L;var lastPreview=0L;var lastFlush=System.nanoTime()
                    while(true) {
                        val packet=ShellV2.read(c.input());if(packet.id==3)break
                        if(packet.id==1||packet.id==2) {
                            if(written+packet.data.size>256L*1024*1024)throw IOException("The recording reached 256 MB")
                            out.write(packet.data);written+=packet.data.size
                            preview.append(String(packet.data,Charsets.UTF_8));if(preview.length>256000)preview.delete(0,preview.length-256000)
                            val now=System.nanoTime()
                            if(now-lastPreview>=50_000_000L){update(preview.toString());lastPreview=now}
                            if(now-lastFlush>=1_000_000_000L){out.flush();lastFlush=now}
                        }
                    }
                    update(preview.toString())
                } }
            } }
        } catch(e:CancellationException){throw e} catch(e:Exception){notice=e.message}
        finally {
            withContext(NonCancellable+Dispatchers.IO){runCatching{recordChannels.remove(id)?.close()}}
            recordingIds=recordingIds-id;recordJobs.remove(id);FastbootOperationService.release(context,"log:$id")
        }
    }
}

internal fun ADBoxViewModel.exportRecording(uri:Uri){val file=lastRecording?:run{notice="No recording yet";return};work("Saving the recording"){withContext(Dispatchers.IO){writeTo(uri){out->file.inputStream().use{it.copyTo(out)}}};notice="Recording saved"}}

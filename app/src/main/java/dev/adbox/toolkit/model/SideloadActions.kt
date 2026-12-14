package dev.adbox.toolkit.model

import android.net.Uri
import androidx.lifecycle.viewModelScope
import dev.adbox.toolkit.FastbootOperationService
import dev.adbox.toolkit.adb.SideloadClient
import kotlinx.coroutines.*
import java.io.*

// Serving an update ZIP to recovery.

internal fun ADBoxViewModel.adbSideload(uri:Uri){
    if(busy)return
    val s=session?.takeIf{it.connected()}?:run{notice="Select Apply update from ADB in recovery, then connect";return}
    val epoch=generation;val token=++sideloadToken
    work("Checking the ZIP"){
        var file:File?=null
        sideload=SideloadStatus(SideloadPhase.Preparing,displayName(uri),target="${device?.model} · ${device?.serial}")
        var latest=sideload
        try{
            FastbootOperationService.start(context,"ADB sideload")
            FastbootOperationService.update(context,"ADB sideload","Checking the ZIP",-2)
            val staged=stage(uri,".zip");file=staged
            withContext(Dispatchers.IO){java.util.zip.ZipFile(staged).use{if(!it.entries().hasMoreElements())throw IOException("The ZIP is empty")}}
            if(epoch!=generation||!s.connected())throw IOException("The device disconnected")
            latest=sideload.copy(phase=SideloadPhase.Serving,totalBytes=staged.length())
            sideload=latest;status="Sending the ZIP"
            withContext(Dispatchers.IO){
                var lastUpdate=0L;var lastPhase=SideloadPhase.Serving
                SideloadClient.serve(s.open(SideloadClient.service(staged.length())),staged){unique,total->
                    val phase=if(unique==total)SideloadPhase.Waiting else SideloadPhase.Serving
                    latest=latest.copy(phase=phase,uniqueBytes=unique,totalBytes=total)
                    val now=android.os.SystemClock.elapsedRealtime()
                    if(lastUpdate==0L||now-lastUpdate>=150L||phase!=lastPhase){
                        lastUpdate=now;lastPhase=phase;val snapshot=latest
                        viewModelScope.launch{if(token==sideloadToken&&sideload.running)sideload=snapshot}
                        FastbootOperationService.update(context,"ADB sideload",if(phase==SideloadPhase.Waiting)"Waiting for recovery"else "${snapshot.percent}%",if(phase==SideloadPhase.Waiting)-2 else snapshot.percent)
                    }
                }
            }
            sideload=latest.copy(phase=SideloadPhase.Complete,message="See recovery's screen for the result.")
            status="ZIP sent"
        }catch(e:CancellationException){
            sideload=latest.copy(phase=SideloadPhase.Failed,message="It was interrupted.");throw e
        }catch(e:Exception){
            sideload=latest.copy(phase=SideloadPhase.Failed,message=e.message?:"The transfer stopped.")
            if(!s.connected())disconnect(true)
            status="Sideload stopped"
        }finally{
            withContext(NonCancellable+Dispatchers.IO){file?.delete()}
            FastbootOperationService.stop(context)
        }
    }
}

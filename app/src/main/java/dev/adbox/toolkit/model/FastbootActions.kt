package dev.adbox.toolkit.model

import dev.adbox.toolkit.BuildConfig
import android.net.Uri
import androidx.lifecycle.viewModelScope
import dev.adbox.toolkit.FastbootOperationService
import dev.adbox.toolkit.fastboot.FastbootClient
import dev.adbox.toolkit.fastboot.FastbootDiagnostics
import dev.adbox.toolkit.fastboot.ImageFlasher
import dev.adbox.toolkit.fastboot.SparseImage
import kotlinx.coroutines.*
import java.io.*

// Bootloader diagnostics, commands and single-image flashing.

internal suspend fun ADBoxViewModel.loadFastbootInfo(client:FastbootClient,epoch:Int){
    val values=withContext(Dispatchers.IO){linkedMapOf<String,String>().apply{for(name in listOf("product","serialno","version","version-bootloader","unlocked","secure","current-slot","slot-count","is-userspace","max-download-size")){put(name,try{client.variable(name).ifBlank{"Unavailable"}}catch(e:FastbootClient.Rejected){"Unavailable"})}}}
    if(epoch==generation)fastbootDevice=FastbootInfo(values["product"]!!.takeUnless{it=="Unavailable"}?:"Fastboot device",values["serialno"]!!.takeUnless{it=="Unavailable"}?:"USB device",values["is-userspace"]?.lowercase() in listOf("yes","true","1"),values)
}

internal fun ADBoxViewModel.readFastbootDiagnostics(){if(busy)return;work("Reading the device"){
    val client=requireFastboot();val epoch=generation
    val result=withContext(Dispatchers.IO){FastbootDiagnostics.device(client)}
    if(epoch==generation){
        fastbootDiagnostics=result
        val values=result.variables
        fastbootDevice=FastbootInfo(values["product"]?.takeUnless{it==FastbootDiagnostics.UNAVAILABLE}?:"Fastboot device",values["serialno"]?.takeUnless{it==FastbootDiagnostics.UNAVAILABLE}?:"USB device",values["is-userspace"]?.lowercase() in listOf("yes","true","1"),values)
        updateFastbootProfile()
    }
}}

internal fun ADBoxViewModel.inspectFastbootPartition(name:String){if(busy)return;work("Reading $name"){
    val client=requireFastboot();val epoch=generation
    val result=withContext(Dispatchers.IO){FastbootDiagnostics.partition(client,name)}
    if(epoch==generation){fastbootPartition=result}
}}

internal fun ADBoxViewModel.fastbootReport():String=buildString{
    append("ADBox ${BuildConfig.VERSION_NAME}\n${java.time.Instant.now()}\n\n")
    fastbootDevice?.variables?.forEach{(name,value)->append("$name: $value\n")}
    fastbootDiagnostics?.slots?.forEach{(slot,values)->append("\nSlot ${slot.uppercase()}\n");values.forEach{(name,value)->append("$name: $value\n")}}
    fastbootPartition?.let{result->append("\nPartition ${result.name}\n");result.variables.forEach{(name,value)->append("$name: $value\n")}}
    if(fastbootOutput.isNotBlank())append("\n$fastbootOutput")
}

internal fun ADBoxViewModel.runFastboot(command:String,expectedToken:Int?=null){
    if(busy)return
    if(expectedToken!=null&&expectedToken!=generation){notice="The device changed. Try again.";return}
    val normalized=normalizeFastboot(command)
    if(normalized.isBlank())return
    if(normalized.length>4096||normalized.any{it.code<32||it.code>126}){notice="That isn't a Fastboot command";return}
    if(listOf("download:","download ","flash:","flash ","boot ","upload","fetch:","fetch ").any{normalized.startsWith(it)}||normalized=="boot"||normalized=="download"||normalized=="flash"){notice="Use the Flash or Partitions tab for files";return}
    work("Running $normalized"){
        val client=requireFastboot();val epoch=generation;fastbootOutput="$ $normalized\n\n";fastbootPhase="Sending $normalized"
        fastbootHistory=(listOf(normalized)+fastbootHistory.filter{it!=normalized}).take(20)
        preferences.edit().putString("fastbootHistory",fastbootHistory.joinToString("\n")).apply()
        val changesDevice=!FastbootDiagnostics.readOnlyCommand(normalized)
        try{
            if(changesDevice)FastbootOperationService.start(context,"Fastboot: $normalized")
            val reply=withContext(Dispatchers.IO){client.execute(normalized){message->fastbootLog(epoch,message)}}
            if(epoch==generation)fastbootOutput+="OKAY${if(reply.value.isBlank())""else " · ${reply.value}"}\n"
            status="Done"
            if(normalized=="continue"||normalized.startsWith("reboot")){disconnect();screen=Screen.Fastboot}
            else if(changesDevice&&client.isConnected){loadFastbootInfo(client,epoch);resetFastbootDiagnostics();updateFastbootProfile()}
        }catch(e:Exception){if(epoch==generation)fastbootOutput+="FAIL · ${e.message}\n";throw e}
        finally{if(changesDevice)FastbootOperationService.stop(context)}
    }
}

internal fun ADBoxViewModel.flashFastboot(uri:Uri,partition:String,bootImage:Boolean,expectedToken:Int?=null){
    if(busy)return
    if(expectedToken!=null&&expectedToken!=generation){notice="The device changed. Choose the image again.";return}
    if(!bootImage)try{FastbootClient.validatePartition(partition)}catch(e:IOException){notice=e.message;return}
    work(if(bootImage)"Reading the image"else "Flashing $partition"){
        val client=requireFastboot();val epoch=generation;val label=if(bootImage)"Booting image"else "Flashing $partition"
        val temp=File.createTempFile("adbox-fastboot-",".img",context.cacheDir)
        fastbootOutput="${if(bootImage)"Boot"else "Flash $partition"} · ${displayName(uri)}\n\n";fastbootProgress=-1f;fastbootPhase="Reading the image"
        try{
            FastbootOperationService.start(context,label)
            withContext(Dispatchers.IO){
                val max=try{FastbootClient.byteSize(client.variable("max-download-size"))}catch(e:FastbootClient.Rejected){null}
                val limit=32L*1024*1024*1024
                context.contentResolver.openInputStream(uri)?.use{source->temp.outputStream().use{out->val buffer=ByteArray(65536);var copied=0L;while(true){val n=source.read(buffer);if(n<0)break;copied+=n;if(copied>limit)throw IOException("The image is larger than ${formatBytes(limit)}");out.write(buffer,0,n)}}}?:throw IOException("Can't read the chosen file")
                if(!bootImage){val size=try{FastbootClient.byteSize(client.variable("partition-size:$partition"))}catch(e:FastbootClient.Rejected){null};if(size!=null&&SparseImage(temp).expandedSize>size)throw IOException("The image doesn't fit on $partition (${formatBytes(size)})")}
                var last=0L
                val progress=FastbootClient.Progress{sent,total->val now=System.nanoTime();if(now-last>150_000_000L||sent==total){last=now;viewModelScope.launch{if(epoch==generation){fastbootProgress=sent.toFloat()/total.toFloat();fastbootPhase="Sending ${formatBytes(sent)} of ${formatBytes(total)}"}};FastbootOperationService.update(context,label,"Sending",(sent*100/total).toInt())}}
                val log=java.util.function.Consumer<String>{message->fastbootLog(epoch,message);if(message.startsWith("Writing partition")||message.startsWith("Booting")){viewModelScope.launch{if(epoch==generation){fastbootProgress=-1f;fastbootPhase=message.trim()}};FastbootOperationService.update(context,label,message.trim())}}
                if(bootImage){if(max!=null&&temp.length()>max)throw IOException("The image is too large for this device");client.boot(temp,log,progress)}else flashPrepared(client,temp,partition,log,progress)
            }
            if(epoch==generation){fastbootOutput+="OKAY\n";fastbootPhase="Completed";fastbootProgress=-1f}
            status=if(bootImage)"Image started"else "Flashed $partition";notice=status
            if(bootImage){disconnect();screen=Screen.Fastboot}
        }catch(e:Exception){if(epoch==generation){fastbootOutput+="FAIL · ${e.message}\n";fastbootPhase="Failed"};throw e}
        finally{withContext(NonCancellable+Dispatchers.IO){temp.delete()};FastbootOperationService.stop(context);fastbootProgress=-1f}
    }
}

internal fun ADBoxViewModel.flashPrepared(client:FastbootClient,file:File,partition:String,log:java.util.function.Consumer<String>,progress:FastbootClient.Progress)=ImageFlasher.flash(client,file,partition,context.cacheDir,log,progress)

internal fun ADBoxViewModel.fastbootLog(epoch:Int,message:String){viewModelScope.launch{if(epoch==generation)fastbootOutput=(fastbootOutput+message).takeLast(256000)}}
internal fun ADBoxViewModel.resetFastbootDiagnostics(){fastbootDiagnostics=null;fastbootPartition=null}
private fun ADBoxViewModel.updateFastbootProfile(){activeConnectionId?.let{id->profiles[id]?.let{profiles[id]=it.copy(bootInfo=fastbootDevice)}}}

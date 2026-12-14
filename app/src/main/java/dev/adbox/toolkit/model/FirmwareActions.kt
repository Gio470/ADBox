package dev.adbox.toolkit.model

import android.net.Uri
import dev.adbox.toolkit.FastbootOperationService
import dev.adbox.toolkit.fastboot.FastbootClient
import dev.adbox.toolkit.fastboot.SparseImage
import kotlinx.coroutines.*
import java.io.*
import java.util.UUID

// Flash plans made from a firmware ZIP or several images.

internal fun ADBoxViewModel.prepareFirmware(uris:List<Uri>,zip:Boolean){if(busy||uris.isEmpty())return;work("Reading images"){
    discardFirmware();val dir=File(context.cacheDir,"firmware-${UUID.randomUUID()}").apply{mkdirs()};firmwareDir=dir
    try{val images=mutableListOf<FirmwareItem>();withContext(Dispatchers.IO){
        fun extract(archive:File,depth:Int){if(depth>2)throw IOException("The ZIP has too many ZIPs inside each other");java.util.zip.ZipFile(archive).use{zf->val entries=zf.entries();while(entries.hasMoreElements()){val e=entries.nextElement();if(e.isDirectory)continue;val image=e.name.endsWith(".img",true);val nested=e.name.endsWith(".zip",true);if(!image&&!nested)continue;if(images.size>=128)throw IOException("More than 128 images");val dest=File(dir,"${UUID.randomUUID()}.${if(image)"img"else "zip"}");zf.getInputStream(e).use{copyTo(dest,it)};if(nested){extract(dest,depth+1);dest.delete()}else{val name=e.name.substringAfterLast('/');images+=FirmwareItem(dest,name,name.substringBeforeLast('.'))}}}}
        for(uri in uris){val file=stage(uri,if(zip)".zip"else ".img");if(zip){try{extract(file,0)}finally{file.delete()}}else{val name=displayName(uri);val dest=File(dir,"${images.size}.img");if(!file.renameTo(dest)){file.copyTo(dest);file.delete()};images+=FirmwareItem(dest,name,name.substringBeforeLast('.'))}}
    };if(images.isEmpty())throw IOException("No .img files found");firmware=images;firmwareTarget=activeConnectionId}
    catch(e:Exception){discardFirmware();throw e}
}}

internal fun ADBoxViewModel.editFirmware(index:Int,partition:String){firmware=firmware.mapIndexed{i,item->if(i==index)item.copy(partition=partition)else item}}
internal fun ADBoxViewModel.removeFirmware(index:Int){firmware.getOrNull(index)?.file?.delete();firmware=firmware.filterIndexed{i,_->i!=index}}
internal fun ADBoxViewModel.discardFirmware(){firmware=emptyList();firmwareDir?.deleteRecursively();firmwareDir=null;firmwareTarget=null}

internal fun ADBoxViewModel.flashFirmware(){if(busy)return;if(activeConnectionId!=firmwareTarget){notice="The device changed. Choose the images again.";return};val plan=firmware.toList();work("Flashing images"){
    val client=requireFastboot();val epoch=generation;FastbootOperationService.start(context,"Flashing images")
    try{withContext(Dispatchers.IO){plan.forEach{FastbootClient.validatePartition(it.partition);val image=SparseImage(it.file);val size=try{FastbootClient.byteSize(client.variable("partition-size:${it.partition}"))}catch(_:FastbootClient.Rejected){null};if(size!=null&&image.expandedSize>size)throw IOException("${it.name} doesn't fit on ${it.partition}")};for((index,item)in plan.withIndex()){withContext(Dispatchers.Main){advancedProgress="${index+1}/${plan.size}: ${item.name} → ${item.partition}"};flashPrepared(client,item.file,item.partition,java.util.function.Consumer{fastbootLog(epoch,it)},FastbootClient.Progress{sent,total->FastbootOperationService.update(context,"Flashing ${item.partition}","${index+1}/${plan.size}",(sent*100/total).toInt())})}};advancedProgress="";notice="Images flashed";discardFirmware()}
    finally{FastbootOperationService.stop(context)}
}}

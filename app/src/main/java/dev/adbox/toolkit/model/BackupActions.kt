package dev.adbox.toolkit.model

import android.net.Uri
import androidx.lifecycle.viewModelScope
import dev.adbox.toolkit.FastbootOperationService
import dev.adbox.toolkit.adb.ShellV2
import dev.adbox.toolkit.adb.TarSafety
import dev.adbox.toolkit.fastboot.FastbootClient
import kotlinx.coroutines.*
import java.io.*

// Backing up and restoring folders and raw partitions.

internal fun ADBoxViewModel.backupAdb(path:String,partition:Boolean,root:Boolean,uri:Uri){val s=session?:return;work("Backing up $path"){
    FastbootOperationService.start(context,"Backing up")
    try{withContext(Dispatchers.IO){if(!path.startsWith('/')||path.contains('\u0000'))throw IOException("Enter a full path, such as /sdcard");val command=if(partition)"dd if=${quote(path)} bs=65536"else "tar -C ${quote(path)} -cf - .";writeTo(uri){out->val size=ShellV2.run(s.open("shell,v2,raw:${rootCommand(command,root)}"),null,out);if(size==0L)throw IOException("The device sent nothing. The path may need root.")}};notice="Backup saved"}
    finally{FastbootOperationService.stop(context)}
}}

internal fun ADBoxViewModel.restoreAdb(path:String,partition:Boolean,root:Boolean,uri:Uri){val s=session?:return;work("Restoring $path"){
    var file:File?=null;FastbootOperationService.start(context,"Restoring")
    try{val staged=stage(uri);file=staged;withContext(Dispatchers.IO){if(!path.startsWith('/')||path=="/"||path.contains('\u0000'))throw IOException("Enter a full path, such as /sdcard");if(partition){if(FastbootClient.isSparse(staged))throw IOException("This is a sparse image. Flash it in Fastboot.");val size=readText(s,rootCommand("blockdev --getsize64 ${quote(path)}",root)).trim().toLongOrNull()?:throw IOException("Can't read the partition's size. Root may be needed.");if(staged.length()>size)throw IOException("The image doesn't fit on the partition")}else TarSafety.validate(staged)
        val command=if(partition)"dd of=${quote(path)} bs=65536 conv=fsync"else "tar -C ${quote(path)} -xf -"
        staged.inputStream().use{input->val errors=ByteArrayOutputStream();ShellV2.run(s.open("shell,v2,raw:${rootCommand(command,root)}"),input,errors)}
    };notice="Backup restored"}finally{withContext(NonCancellable+Dispatchers.IO){file?.delete()};FastbootOperationService.stop(context)}
}}

internal fun ADBoxViewModel.fastbootBackup(partition:String,uri:Uri){if(busy)return;work("Backing up $partition"){
    val client=requireFastboot();val epoch=generation;FastbootOperationService.start(context,"Backing up $partition")
    try{withContext(Dispatchers.IO){val size=FastbootClient.byteSize(client.variable("partition-size:$partition"))?:throw IOException("The bootloader doesn't report the size of $partition");val max=try{FastbootClient.byteSize(client.variable("max-fetch-size"))}catch(_:FastbootClient.Rejected){null};val chunk=minOf(max?:64L*1024*1024,0xffffffffL)
        writeTo(uri){out->var offset=0L;while(offset<size){val n=minOf(chunk,size-offset);client.fetch(partition,offset,n,out,{message->fastbootLog(epoch,message)}){got,_->viewModelScope.launch{advancedProgress="${formatBytes(offset+got)} of ${formatBytes(size)}"}};offset+=n};out.flush()}
    };advancedProgress="";notice="Backup saved"}finally{FastbootOperationService.stop(context)}
}}

private fun ADBoxViewModel.rootCommand(command:String,root:Boolean)=if(root)"su -c ${quote(command)}"else command

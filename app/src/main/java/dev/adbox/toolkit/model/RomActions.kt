package dev.adbox.toolkit.model

import android.net.Uri
import android.os.ParcelFileDescriptor
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import androidx.lifecycle.viewModelScope
import dev.adbox.toolkit.FastbootOperationService
import dev.adbox.toolkit.rom.RomInstaller
import dev.adbox.toolkit.rom.RomPackage
import dev.adbox.toolkit.rom.RomPlan
import dev.adbox.toolkit.rom.RomSource
import kotlinx.coroutines.*
import org.tukaani.xz.XZInputStream
import java.io.*

// Opening, checking and installing a full ROM. The installation itself is in the `rom` package.

private fun ADBoxViewModel.romFolder()=File(context.cacheDir,"rom")

internal fun ADBoxViewModel.openRom(uri:Uri){if(busy)return;work("Opening ROM"){
    closeRom();val name=displayName(uri);rom=RomStatus(RomPhase.Reading,name)
    try{
        val opened=withContext(Dispatchers.IO){
            val folder=romFolder();folder.deleteRecursively();folder.mkdirs();val spare=File(folder,"inner")
            // An open file stays readable after it is deleted, so nothing is left behind.
            try{RomPackage.open(romSource(uri),name,spare)}finally{spare.delete()}.also{romFreeSpace=folder.usableSpace}
        }
        romPackage=opened;romErase=null
        // A factory ZIP's own script installs its bootloader and radio. Loose firmware in an OTA is for those who need it.
        romFirmware=opened.kind==RomPackage.Kind.FACTORY
        rom=RomStatus(RomPhase.Ready,name)
    }catch(e:CancellationException){rom=RomStatus();throw e}
    catch(e:Exception){rom=RomStatus(name=name,problem=e.message?:"The ROM could not be opened.",needsRecovery=e is RomPackage.NeedsRecovery);status="Failed"}
}}

/** Reads the chosen file in place. Cloud files that can only be streamed are copied first. */
private suspend fun ADBoxViewModel.romSource(uri:Uri):RomSource{
    val file=context.contentResolver.openFileDescriptor(uri,"r")?:throw IOException("Can't read the chosen file")
    val direct=file.statSize>0&&try{Os.lseek(file.fileDescriptor,0,OsConstants.SEEK_SET);true}catch(_:ErrnoException){false}
    if(direct)return RomSource(ParcelFileDescriptor.AutoCloseInputStream(file).channel)
    file.close()
    val copy=stage(uri,".zip")
    try{return RomSource(RandomAccessFile(copy,"r").channel)}finally{copy.delete()}
}

internal fun ADBoxViewModel.closeRom(){
    if(rom.running)return
    val old=romPackage;romPackage=null;rom=RomStatus();romLog="";romErase=null;romFirmware=false
    viewModelScope.launch(Dispatchers.IO){runCatching{old?.close()}}
}
/** Back to the review, keeping the ROM that is already open. */
internal fun ADBoxViewModel.reviewRom(){if(!rom.running&&romPackage!=null)rom=RomStatus(RomPhase.Ready,rom.name)}

/** The name the connected phone reports for itself, or null when it doesn't. */
internal fun ADBoxViewModel.romTargetName():String?=fastbootDevice?.variables?.get("product")?.takeUnless{it.isBlank()||it=="Unavailable"}
internal fun ADBoxViewModel.romMatchesPhone(opened:RomPackage):Boolean=romTargetName()?.let{name->opened.products.any{it.equals(name,true)}}==true

internal fun ADBoxViewModel.romChecks(opened:RomPackage):List<RomCheck> = buildList{
    val phone=fastbootDevice;val name=romTargetName();val made=opened.products.joinToString(" or ")
    add(if(romFreeSpace>=opened.spaceNeeded())RomCheck(RomCheckLevel.Good,"Enough space on this phone")
        else RomCheck(RomCheckLevel.Stop,"Not enough space on this phone","${formatBytes(opened.spaceNeeded())} needed, ${formatBytes(romFreeSpace)} free."))
    if(phone==null)return@buildList
    add(when{
        name!=null&&romMatchesPhone(opened)->RomCheck(RomCheckLevel.Good,"Made for this phone")
        opened.products.isEmpty()->RomCheck(RomCheckLevel.Warn,"The ROM doesn't say which phone it is for","Make sure it is for exactly this model.")
        name==null->RomCheck(RomCheckLevel.Warn,"The phone didn't give its name","The ROM is for $made.")
        else->RomCheck(RomCheckLevel.Warn,"The names don't match","The ROM is for $made. The phone calls itself $name.")
    })
    add(when(phone.variables["unlocked"]?.lowercase()){
        "yes","true","1"->RomCheck(RomCheckLevel.Good,"Bootloader unlocked")
        "no","false","0"->RomCheck(RomCheckLevel.Stop,"Bootloader locked","Unlock it in Fastboot first. That erases the phone.")
        else->RomCheck(RomCheckLevel.Warn,"Lock state unknown","A locked phone refuses the ROM.")
    })
}

internal fun ADBoxViewModel.installRom(expectedToken:Int){
    val opened=romPackage;val erase=romErase
    if(busy||opened==null||erase==null)return
    if(expectedToken!=generation){notice="The device changed. Try again.";return}
    work("Installing ROM"){
        romLog="";rom=RomStatus(RomPhase.Installing,rom.name);var installer:RomInstaller?=null
        try{
            val client=requireFastboot()
            FastbootOperationService.start(context,"Installing ROM")
            withContext(Dispatchers.IO){
                val folder=romFolder();folder.deleteRecursively();folder.mkdirs()
                if(folder.usableSpace<opened.spaceNeeded())throw IOException("This phone needs ${formatBytes(opened.spaceNeeded())} of free space and has ${formatBytes(folder.usableSpace)}.")
                val plan=RomPlan(opened,romFirmware,erase,RomInstaller.inspect(client))
                val link=object:RomInstaller.Link{
                    override fun client()=client
                    override fun reconnect(userspace:Boolean)=runBlocking(Dispatchers.Main){awaitRestartedPhone{romInstaller?.stopping()==true}}
                }
                val run=RomInstaller(plan,link,folder,{XZInputStream(it,131072)},RomProgress(this@installRom,plan));installer=run
                withContext(Dispatchers.Main){romInstaller=run;rom=rom.copy(steps=plan.steps)}
                run.run()
            }
            val restarted=installer?.restarted()==true
            rom=rom.copy(phase=RomPhase.Done,step=rom.steps.size,progress=-1f,detail="",stopping=false,changed=true,restarted=restarted)
            if(restarted)disconnect()
            status="ROM installed";notice="ROM installed"
        }catch(e:CancellationException){
            rom=rom.copy(phase=RomPhase.Failed,problem="The installation was interrupted.",stopping=false,changed=installer?.changed()==true);throw e
        }catch(e:Exception){
            val problem=if(e is RomInstaller.Stopped)"You stopped the installation."else e.message?:"The installation stopped."
            rom=rom.copy(phase=RomPhase.Failed,problem=problem,stopping=false,changed=installer?.changed()==true);romLog+="$problem\n"
            if(fastbootDevice!=null&&fastboot?.isConnected!=true)disconnect(true)
            status="ROM installation stopped"
        }finally{
            romInstaller=null
            withContext(NonCancellable+Dispatchers.IO){romFolder().deleteRecursively()}
            FastbootOperationService.stop(context)
        }
    }
}
/** Takes effect before the next write, or at once while waiting for the phone. */
internal fun ADBoxViewModel.stopRom(){romInstaller?.let{it.stop();rom=rom.copy(stopping=true)}}

/** Moves progress to the screen and the notification, a few times a second at most. */
private class RomProgress(private val model:ADBoxViewModel,private val plan:RomPlan):RomInstaller.Listener{
    private var index=0;private var shown=0L;private var notified=0L
    private fun show(change:(RomStatus)->RomStatus){model.viewModelScope.launch{if(model.rom.running)model.rom=change(model.rom)}}
    override fun step(index:Int){this.index=index;shown=0;notified=0;show{it.copy(step=index,progress=-1f,detail="")}}
    override fun progress(fraction:Double,detail:String){
        val now=android.os.SystemClock.elapsedRealtime()
        if(fraction>=0&&now-shown<100)return
        shown=now;show{it.copy(progress=fraction.toFloat(),detail=detail)}
        if(now-notified<500)return
        notified=now;FastbootOperationService.update(model.context,"Installing ROM","${index+1}/${plan.steps.size}: ${romStepTitle(plan.steps[index])}",if(fraction<0)-2 else (fraction*100).toInt())
    }
    override fun log(message:String){model.viewModelScope.launch{model.romLog=(model.romLog+message).takeLast(64000)}}
}

internal fun romStepTitle(step:RomPlan.Step):String=when(step.action){
    RomPlan.Action.VERIFY->"Check the ROM file"
    RomPlan.Action.RESTART_BOOTLOADER->"Restart the bootloader"
    RomPlan.Action.RESTART_FASTBOOTD->"Restart into fastbootd"
    RomPlan.Action.CHECK->"Check the phone"
    RomPlan.Action.UPDATE_SUPER->"Set up the system layout"
    RomPlan.Action.MAKE_ROOM->"Make room for the system"
    RomPlan.Action.FLASH->"Write ${step.partition}${if(step.otherSlot)" (other slot)"else ""}"
    RomPlan.Action.ERASE->if(step.partition=="userdata")"Erase apps and data"else "Erase ${step.partition}"
    RomPlan.Action.FINISH->"Restart the phone"
}

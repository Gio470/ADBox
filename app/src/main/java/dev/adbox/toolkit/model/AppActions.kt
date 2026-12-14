package dev.adbox.toolkit.model

import android.net.Uri
import dev.adbox.toolkit.adb.SyncTransfer
import kotlinx.coroutines.*
import java.io.*
import java.util.UUID
import java.util.zip.ZipInputStream

// Listing, installing, exporting and removing packages.

internal fun ADBoxViewModel.refreshApps() {
    val epoch=generation;val system=includeSystem
    val key=epoch to system
    if(appLoadKey==key)return
    appLoadKey=key
    val request=++appRequest
    work("Reading apps") {
        try {
            val s=requireSession();val result=withContext(Dispatchers.IO){readText(s,"pm list packages ${if(system)"" else "-3"}",512000)}
            if(epoch==generation&&request==appRequest){packages=result.lines().filter{it.startsWith("package:")}.map{it.removePrefix("package:").trim()}.filter(String::isNotEmpty).distinct().sorted();appsLoadedSystem=system;status="${packages.size} apps"}
        } finally { if(request==appRequest)appLoadKey=null }
    }
}

internal fun ADBoxViewModel.uninstall(packageName: String) = work("Uninstalling") {
    val s=requireSession();val result=withContext(Dispatchers.IO){readText(s,"pm uninstall ${quote(packageName)}")}
    if(!result.trim().startsWith("Success"))throw IOException(result.trim().ifBlank{"The app wasn't uninstalled"})
    notice="App uninstalled";refreshApps()
}

internal fun ADBoxViewModel.launchApp(packageName: String) = work("Opening app") {
    val s=requireSession()
    withContext(Dispatchers.IO){try{readText(s,"monkey -p ${quote(packageName)} -c android.intent.category.LAUNCHER 1")}catch(e:IOException){if(!s.connected())throw e;throw IOException("This app has nothing to open",e)}}
}

internal fun ADBoxViewModel.install(uri: Uri) = work("Installing") {
    val s=requireSession();val temp=File(context.cacheDir,"install-${UUID.randomUUID()}").apply{mkdirs()};val remote=mutableListOf<String>();var installSession:String?=null;var committed=false
    try {
        withContext(Dispatchers.IO) {
            val chosen=displayName(uri);val artifacts=mutableListOf<File>();var total=0L
            fun stage(input:InputStream):File {
                val file=File(temp,"part-${artifacts.size}.apk")
                file.outputStream().use { output -> val bytes=ByteArray(65536);while(true){val n=input.read(bytes);if(n<0)break;total+=n;if(total>1024L*1024*1024)throw IOException("The app is larger than 1 GB");output.write(bytes,0,n)} }
                artifacts+=file;return file
            }
            val source=context.contentResolver.openInputStream(uri)?:throw IOException("Can't read the chosen file")
            if(chosen.endsWith(".apk",true))source.use(::stage)
            else source.use { raw -> ZipInputStream(raw).use { zip -> while(true){val entry=zip.nextEntry?:break;if(!entry.isDirectory&&entry.name.endsWith(".apk",true)){if(artifacts.size>=256)throw IOException("Too many APKs in this file");stage(zip)};zip.closeEntry()} } }
            if(artifacts.isEmpty())throw IOException("No APK in this file")
            val create=readText(s,"pm install-create -r -S $total")
            installSession=Regex("\\[(\\d+)]").find(create)?.groupValues?.get(1)?:throw IOException(create.trim())
            for((index,file)in artifacts.withIndex()){
                val destination="/data/local/tmp/adbox-${UUID.randomUUID()}-$index.apk";remote+=destination
                file.inputStream().use { SyncTransfer.push(s.open("sync:"),destination,it) }
                val write=readText(s,"pm install-write -S ${file.length()} $installSession part$index.apk ${quote(destination)}")
                if(!write.trim().startsWith("Success"))throw IOException(write.trim())
            }
            val result=readText(s,"pm install-commit $installSession")
            if(!result.trim().startsWith("Success"))throw IOException(result.trim())
            committed=true
        }
        notice="App installed";refreshApps()
    } finally {
        withContext(NonCancellable+Dispatchers.IO){
            if(!committed&&installSession!=null)runCatching{readText(s,"pm install-abandon $installSession")}
            for(path in remote)runCatching{readText(s,"rm -f ${quote(path)}")}
            temp.deleteRecursively()
        }
    }
}

internal fun ADBoxViewModel.exportPackage(pkg:String,uri:Uri){val s=session?:return;work("Saving the app"){withContext(Dispatchers.IO){val paths=readText(s,"pm path ${quote(pkg)}").lines().filter{it.startsWith("package:")}.map{it.removePrefix("package:").trim()};if(paths.isEmpty())throw IOException("The device didn't say where this app is");writeTo(uri){raw->java.util.zip.ZipOutputStream(raw).use{zip->paths.forEachIndexed{i,path->zip.putNextEntry(java.util.zip.ZipEntry(if(i==0)"base.apk"else "split-$i.apk"));SyncTransfer.pull(s.open("sync:"),path,zip);zip.closeEntry()};zip.putNextEntry(java.util.zip.ZipEntry("adbox-export.json"));zip.write(org.json.JSONObject().put("package",pkg).put("device",device?.serial).toString().toByteArray());zip.closeEntry()}}};notice="App saved"}}

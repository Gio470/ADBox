package dev.adbox.toolkit.model

import androidx.lifecycle.viewModelScope
import dev.adbox.toolkit.FastbootOperationService
import dev.adbox.toolkit.adb.AdbChannel
import dev.adbox.toolkit.adb.AdbResponses
import kotlinx.coroutines.*
import java.io.*

// One-off shell commands and the saved scripts that run through them.

internal fun ADBoxViewModel.runShell(command: String, unlimited:Boolean=false) {
    if (shellRunning || command.isBlank()) return
    val s = try { requireSession() } catch (e: Exception) { notice=e.message;return }
    val epoch = generation
    history = (listOf(command.replace('\n',' ')) + history).distinct().take(20)
    preferences.edit().putString("history",history.joinToString("\n")).apply()
    output = "$ $command\n\n"; shellRunning = true; screen = Screen.Console
    shellJob = viewModelScope.launch {
        if(unlimited)FastbootOperationService.retain(context,"script:$epoch","Running script")
        var timeout: Job? = null
        var ownChannel:AdbChannel?=null
        val reason="script:$epoch"
        try {
            val marker=AdbResponses.marker()
            val channel = withContext(Dispatchers.IO) { s.open("shell:${AdbResponses.shell(command,marker)}").also{ownChannel=it} }; activeShell=channel
            if(!unlimited)timeout = launch { delay(60000); withContext(Dispatchers.IO) { channel.close() }; notice="Stopped after 60 seconds" }
            val result=coalescedText({epoch==generation}, {text->output="$ $command\n\n$text"}) { update ->
                withContext(Dispatchers.IO) {
                    val result=AdbResponses.readShell(channel.input(),marker,256000,{text->update(text)},unlimited,50)
                    channel.close()
                    if (!s.connected()) throw IOException("The device disconnected")
                    result
                }
            }
            if(epoch==generation){output="$ $command\n\n${result.text}";status=if(result.truncated&&unlimited)"Command finished · exit ${result.exitCode} · earlier output clipped"else if(result.truncated)"Output limit reached"else "Command finished · exit ${result.exitCode}"}
        } catch (e: CancellationException) { throw e } catch (e: Exception) { if(epoch==generation){output+="\n${e.message ?: "Command failed"}";notice=e.message} }
        finally { timeout?.cancel();withContext(NonCancellable+Dispatchers.IO){runCatching{ownChannel?.close()}};if(activeShell===ownChannel){activeShell=null;shellRunning=false};if(unlimited)FastbootOperationService.release(context,reason) }
    }
}

internal fun ADBoxViewModel.stopShell() { shellJob?.cancel();val channel=activeShell;viewModelScope.launch(Dispatchers.IO){runCatching{channel?.close()}} }
internal fun ADBoxViewModel.loadScripts(){try{val a=org.json.JSONArray(preferences.getString("scripts","[]"));scripts=(0 until a.length()).map{val o=a.getJSONObject(it);SavedScript(o.getString("name"),o.getString("body"))}}catch(_:Exception){scripts=emptyList()}}
internal fun ADBoxViewModel.saveScript(name:String,body:String){if(name.isBlank()||body.isBlank())return;scripts=(scripts.filter{it.name!=name}+SavedScript(name.trim(),body)).sortedBy{it.name};persistScripts()}
internal fun ADBoxViewModel.deleteScript(name:String){scripts=scripts.filter{it.name!=name};persistScripts()}
private fun ADBoxViewModel.persistScripts(){val a=org.json.JSONArray();scripts.forEach{a.put(org.json.JSONObject().put("name",it.name).put("body",it.body))};preferences.edit().putString("scripts",a.toString()).apply()}
internal fun ADBoxViewModel.runScript(script:SavedScript){runShell(script.body,true)}

package dev.adbox.toolkit.model

import androidx.lifecycle.viewModelScope
import dev.adbox.toolkit.FastbootOperationService
import dev.adbox.toolkit.adb.AdbChannel
import dev.adbox.toolkit.adb.ShellV2
import dev.adbox.toolkit.adb.TerminalBuffer
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import java.io.*

// The interactive shell.

internal fun ADBoxViewModel.startTerminal(){
    if(terminalRunning)return
    val s=try{requireSession()}catch(e:Exception){notice=e.message;return};val epoch=generation
    val token=++terminalToken;val reason="terminal:$epoch:$token"
    terminalRunning=true;terminalText="";screen=Screen.Terminal
    terminalJob=viewModelScope.launch{
        var channel:AdbChannel?=null
        try{
            channel=withContext(Dispatchers.IO){(try{terminalV2=true;s.open("shell,v2,TERM=xterm-256color,pty:")}catch(e:Exception){terminalV2=false;s.open("shell:")}).also{channel=it}}
            terminalChannel=channel;val c=channel;val buffer=TerminalBuffer(24,80)
            val inputs=Channel<String>(64);terminalInputs=inputs;val v2=terminalV2
            terminalInputJob=launch(Dispatchers.IO) {
                try {
                    for(text in inputs){val bytes=text.toByteArray();if(v2)ShellV2.write(c.output(),0,bytes)else{c.output().write(bytes);c.output().flush()}}
                } catch(e:CancellationException) { throw e } catch(e:Exception) {
                    withContext(Dispatchers.Main){if(epoch==generation&&token==terminalToken)notice=e.message}
                    runCatching{c.close()}
                }
            }
            FastbootOperationService.retain(context,reason,"Terminal open")
            coalescedText({epoch==generation&&token==terminalToken},{terminalText=it}) { update -> withContext(Dispatchers.IO){
                if(terminalV2)ShellV2.resize(c.output(),24,80)
                val input=if(!terminalV2)c.input()else object:InputStream(){var bytes=ByteArray(0);var offset=0;var ended=false
                    override fun read():Int{val one=ByteArray(1);return if(read(one,0,1)<0)-1 else one[0].toInt()and 255}
                    override fun read(out:ByteArray,start:Int,length:Int):Int{while(offset>=bytes.size){if(ended)return -1;val p=ShellV2.read(c.input());if(p.id==3){ended=true;return -1};if(p.id==1||p.id==2){bytes=p.data;offset=0}}
                        val n=minOf(length,bytes.size-offset);bytes.copyInto(out,start,offset,offset+n);offset+=n;return n}
                }
                val reader=InputStreamReader(input,Charsets.UTF_8);val chars=CharArray(2048)
                while(true){val n=reader.read(chars);if(n<0)break;buffer.feed(String(chars,0,n));update(buffer.snapshot())}
            } }
        }catch(e:CancellationException){throw e}catch(e:Exception){if(epoch==generation)notice=e.message}
        finally{if(terminalChannel===channel){terminalInputs?.close();terminalInputs=null;terminalInputJob?.cancel();terminalInputJob=null};withContext(NonCancellable+Dispatchers.IO){runCatching{channel?.close()}};if(terminalChannel===channel){terminalChannel=null;terminalRunning=false};FastbootOperationService.release(context,reason)}
    }
}

internal fun ADBoxViewModel.terminalInput(text:String){val inputs=terminalInputs?:return;if(inputs.trySend(text).isFailure)notice="The shell isn't responding"}
internal fun ADBoxViewModel.stopTerminal(){terminalToken++;terminalInputs?.close();terminalInputs=null;terminalInputJob?.cancel();terminalInputJob=null;terminalJob?.cancel();val c=terminalChannel;terminalChannel=null;terminalRunning=false;viewModelScope.launch(Dispatchers.IO){runCatching{c?.close()}}}

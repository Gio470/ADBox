package dev.adbox.toolkit.model

import android.graphics.BitmapFactory
import androidx.lifecycle.viewModelScope
import dev.adbox.toolkit.FastbootOperationService
import dev.adbox.toolkit.adb.AdbResponses
import kotlinx.coroutines.*
import java.io.*

// Screen control and screenshots.

internal fun ADBoxViewModel.startMirror(){
    if(mirrorRunning||busy)return
    val s=try{requireSession()}catch(e:Exception){notice=e.message;return}
    if(device?.mode=="Sideload"){notice="Start the device normally first";return}
    val epoch=generation;val token=++mirrorToken;val reason="mirror:$epoch:$token"
    mirrorRunning=true;mirrorReady=false;mirrorFps=0;mirrorStatus="Starting";screen=Screen.Mirror
    mirrorJob=viewModelScope.launch{
        try{
            FastbootOperationService.retain(context,reason,"Screen control")
            var count=0;var stamp=System.nanoTime()
            while(isActive&&epoch==generation&&token==mirrorToken){
                if(busy){delay(100);continue}
                val started=System.nanoTime()
                val frame=withContext(Dispatchers.IO){
                    val c=s.open("exec:screencap -p");mirrorChannel=c
                    try{c.use{val bytes=AdbResponses.readPng(it.input(),32*1024*1024)
                        val bounds=BitmapFactory.Options().apply{inJustDecodeBounds=true};BitmapFactory.decodeByteArray(bytes,0,bytes.size,bounds)
                        val bitmap=BitmapFactory.decodeByteArray(bytes,0,bytes.size,BitmapFactory.Options().apply{inSampleSize=2})?:throw IOException("The screenshot can't be read")
                        Triple(bitmap,bounds.outWidth,bounds.outHeight)
                    }}finally{if(mirrorChannel===c)mirrorChannel=null}
                }
                if(epoch==generation&&token==mirrorToken){mirrorFrame=frame.first;mirrorWidth=frame.second;mirrorHeight=frame.third;mirrorReady=true}
                count++;val now=System.nanoTime();if(now-stamp>=1_000_000_000L){if(token==mirrorToken)mirrorFps=count;count=0;stamp=now}
                val remaining=100-(System.nanoTime()-started)/1_000_000L;if(remaining>0)delay(remaining)
            }
        }catch(e:CancellationException){throw e}catch(e:Exception){if(epoch==generation&&token==mirrorToken){mirrorStatus=(e.message?:"Screen control stopped").take(300)}}
        finally{if(token==mirrorToken){mirrorRunning=false;mirrorReady=false;mirrorFps=0};FastbootOperationService.release(context,reason)}
    }
}

internal fun ADBoxViewModel.stopMirror(){
    mirrorToken++;mirrorJob?.cancel();mirrorJob=null;mirrorRunning=false;mirrorReady=false;mirrorFps=0;mirrorStatus=""
    val c=mirrorChannel;mirrorChannel=null
    viewModelScope.launch(Dispatchers.IO){runCatching{c?.close()}}
}

internal fun ADBoxViewModel.sendTouch(x1:Int,y1:Int,x2:Int=x1,y2:Int=y1,duration:Int=0){val command=if(duration<80&&kotlin.math.abs(x2-x1)+kotlin.math.abs(y2-y1)<12)"input tap $x1 $y1"else "input swipe $x1 $y1 $x2 $y2 ${duration.coerceIn(80,3000)}";deviceInput(command)}
internal fun ADBoxViewModel.sendKey(code:Int)=deviceInput("input keyevent $code")
private fun ADBoxViewModel.deviceInput(command:String){val s=session?:return;val epoch=generation;viewModelScope.launch{try{withContext(Dispatchers.IO){readText(s,command,64000)}}catch(e:Exception){if(epoch==generation)notice=e.message}}}
internal fun ADBoxViewModel.captureScreenshot() = work("Taking a screenshot") {
    val epoch=generation
    val s=requireSession()
    val bytes=withContext(Dispatchers.IO){s.open("exec:screencap -p").use{channel->AdbResponses.readPng(channel.input(),32*1024*1024)}}
    if(epoch==generation){screenshot=bytes}
}

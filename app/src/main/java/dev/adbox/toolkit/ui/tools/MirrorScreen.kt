package dev.adbox.toolkit.ui.tools

import dev.adbox.fina.ui.component.coui.ManagerTopBarButton
import com.itos.coui.theme.CouiTheme
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.adbox.toolkit.model.*
import dev.adbox.toolkit.ui.components.*
import dev.adbox.toolkit.ui.theme.ToolkitShapes

@Composable internal fun MirrorScreen(model:ADBoxViewModel){
    var viewSize by remember{mutableStateOf(IntSize.Zero)}
    val bitmap=model.mirrorFrame
    val width=model.mirrorWidth;val height=model.mirrorHeight
    DisposableEffect(model){onDispose{model.stopMirror()}}
    val hostView=LocalView.current
    DisposableEffect(model.mirrorRunning,hostView){val previous=hostView.keepScreenOn;if(model.mirrorRunning)hostView.keepScreenOn=true;onDispose{hostView.keepScreenOn=previous}}
    val ready=model.device!=null&&model.device?.mode!="Sideload"&&!model.busy
    val start:@Composable ()->Unit={Icon(if(model.mirrorRunning)Icons.Outlined.Pause else Icons.Outlined.PlayArrow,if(model.mirrorRunning)"Pause"else "Start")}
    val toggle={if(model.mirrorRunning)model.stopMirror()else model.startMirror()}
    ToolkitToolPage("Screen control",bare=model.mirrorFullscreen,actions={
        ManagerTopBarButton(onClick={model.mirrorFullscreen=true}){Icon(Icons.Outlined.Fullscreen,"Full screen")}
        ManagerTopBarButton(onClick=toggle,enabled=ready,content=start)
    }){
        if(model.mirrorFullscreen)Row(Modifier.align(Alignment.End),horizontalArrangement=Arrangement.spacedBy(8.dp)){
            ToolkitIconButton(onClick={model.mirrorFullscreen=false}){Icon(Icons.Outlined.FullscreenExit,"Exit full screen")}
            ToolkitIconButton(onClick=toggle,enabled=ready,content=start)
        }
        val line=if(model.mirrorReady)"${model.mirrorFps} fps · ${width}×$height"else model.mirrorStatus
        if(line.isNotBlank())Text(line,style=MaterialTheme.typography.bodySmall,maxLines=3)
        Box(Modifier.weight(1f).fillMaxWidth().background(if(CouiTheme.isDark)Color(0xFF1A1A1A)else Color.Black,ToolkitShapes.card).onSizeChanged{viewSize=it}.pointerInput(width,height,viewSize,model.mirrorReady){
            if(width<1||height<1||!model.mirrorReady||viewSize.width<1||viewSize.height<1)return@pointerInput
            val scale=minOf(viewSize.width.toFloat()/width,viewSize.height.toFloat()/height)
            val left=(viewSize.width-width*scale)/2;val top=(viewSize.height-height*scale)/2
            fun point(offset:Offset,clamp:Boolean=false):Pair<Int,Int>?{
                val x=((offset.x-left)/scale).toInt();val y=((offset.y-top)/scale).toInt()
                return if(clamp)x.coerceIn(0,width-1) to y.coerceIn(0,height-1) else if(offset.x>=left&&offset.y>=top&&offset.x<left+width*scale&&offset.y<top+height*scale)x.coerceIn(0,width-1) to y.coerceIn(0,height-1)else null
            }
            awaitEachGesture{
                val down=awaitFirstDown();val first=point(down.position)
                if(first!=null){
                    down.consume();var last:Pair<Int,Int> = first;var time=down.uptimeMillis;var pressed=true
                    do{
                        val change=awaitPointerEvent().changes.firstOrNull{it.id==down.id}?:break
                        last=point(change.position,true)!!;time=change.uptimeMillis;change.consume();pressed=change.pressed
                    }while(pressed)
                    if(!pressed)model.sendTouch(first.first,first.second,last.first,last.second,(time-down.uptimeMillis).toInt())
                }
            }
        },contentAlignment=Alignment.Center){
            if(bitmap!=null)Image(bitmap.asImageBitmap(),"Device screen",Modifier.fillMaxSize(),contentScale=ContentScale.Fit)
            if(!model.mirrorRunning)Text("Press play to start",color=Color.White,style=MaterialTheme.typography.bodySmall)
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) {
            listOf(Triple("Back",4,Icons.AutoMirrored.Outlined.ArrowBack),Triple("Home",3,Icons.Outlined.Home),Triple("Recent apps",187,Icons.Outlined.FilterNone),Triple("Power",26,Icons.Outlined.PowerSettingsNew)).forEach { (name,key,icon)->
                ToolkitIconButton(onClick={model.sendKey(key)},enabled=model.device!=null&&model.device?.mode!="Sideload"&&!model.busy){Icon(icon,name)}
            }
        }
    }
}

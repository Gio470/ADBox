package dev.adbox.toolkit.ui.tools

import dev.adbox.fina.ui.component.coui.ManagerTopBarButton
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardReturn
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.adbox.toolkit.model.*
import dev.adbox.toolkit.ui.components.*
import dev.adbox.toolkit.ui.theme.ToolkitShapes

@Composable internal fun TerminalScreen(model:ADBoxViewModel){
    var input by rememberSaveable{mutableStateOf("")}
    val vertical=rememberScrollState();val horizontal=rememberScrollState()
    // The empty rows below the prompt would push it out of view while the keyboard is open.
    val text=model.terminalText.trimEnd()
    LaunchedEffect(text,vertical.maxValue){vertical.scrollTo(vertical.maxValue)}
    ToolkitToolPage("Terminal",actions={ManagerTopBarButton(onClick={if(model.terminalRunning)model.stopTerminal()else model.startTerminal()},enabled=model.device!=null){Icon(if(model.terminalRunning)Icons.Outlined.Stop else Icons.Outlined.PlayArrow,if(model.terminalRunning)"Close shell"else "Open shell")}}){
        Surface(Modifier.weight(1f).fillMaxWidth(),shape=ToolkitShapes.card,color=Color(0xFF1E1E1E)){
            SelectionContainer{Text(text.ifBlank{if(model.terminalRunning)""else "Press play to start"},Modifier.fillMaxSize().verticalScroll(vertical).horizontalScroll(horizontal).padding(14.dp),fontFamily=FontFamily.Monospace,fontSize=12.sp,lineHeight=17.sp,color=Color(0xE6FFFFFF))}
        }
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(5.dp)){
            listOf("Tab" to "\t","Ctrl-C" to "\u0003","Ctrl-D" to "\u0004","Ctrl-Z" to "\u001a","Esc" to "\u001b","↑" to "\u001b[A","↓" to "\u001b[B","←" to "\u001b[D","→" to "\u001b[C").forEach{(label,key)->ToolkitActionChip(onClick={if(key=="\t"){model.terminalInput(input+key);input=""}else model.terminalInput(key)},enabled=model.terminalRunning,label=label)}
        }
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)){
            ToolkitField(input,{input=it},Modifier.weight(1f).onPreviewKeyEvent{event->if(event.type!=KeyEventType.KeyDown||!model.terminalRunning)false else when{event.isCtrlPressed->{val code=event.nativeKeyEvent.keyCode;val c=code-android.view.KeyEvent.KEYCODE_A+1;if(c in 1..26){model.terminalInput(c.toChar().toString());true}else false};event.key==Key.Tab->{model.terminalInput(input+"\t");input="";true};event.key==Key.Enter->{model.terminalInput(input+"\r");input="";true};else->false}},label="Input",enabled=model.terminalRunning,keyboardOptions=KeyboardOptions(imeAction=ImeAction.Send),keyboardActions=KeyboardActions(onSend={model.terminalInput(input+"\r");input=""}))
            ToolkitIconButton(onClick={model.terminalInput(input+"\r");input=""},enabled=model.terminalRunning){Icon(Icons.AutoMirrored.Outlined.KeyboardReturn,"Send input and Enter")}
        }
    }
}

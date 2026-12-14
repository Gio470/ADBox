package dev.adbox.toolkit.ui.home

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import dev.adbox.toolkit.model.*
import dev.adbox.toolkit.ui.components.*
import dev.adbox.toolkit.ui.theme.ToolkitShapes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Shows a new screenshot and saves it. */
@Composable internal fun ScreenshotPrompt(model:ADBoxViewModel) {
    val saveScreenshot=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")){uri->if(uri!=null)model.screenshot?.let{model.saveBytes(uri,it)}}
    model.screenshot?.let { bytes->ScreenshotDialog(bytes,{model.screenshot=null}){saveScreenshot.launch("adbox-screenshot.png")} }
}

@Composable private fun ScreenshotDialog(bytes:ByteArray,onDismiss:()->Unit,onSave:()->Unit) {
    var bitmap by remember(bytes) { mutableStateOf<Bitmap?>(null) }
    var loading by remember(bytes) { mutableStateOf(true) }
    LaunchedEffect(bytes) {
        bitmap=withContext(Dispatchers.IO) {
            val bounds=BitmapFactory.Options().apply { inJustDecodeBounds=true }
            BitmapFactory.decodeByteArray(bytes,0,bytes.size,bounds)
            var sample=1
            while(maxOf(bounds.outWidth,bounds.outHeight)/sample>1600)sample*=2
            BitmapFactory.decodeByteArray(bytes,0,bytes.size,BitmapFactory.Options().apply { inSampleSize=sample })
        }
        loading=false
    }
    ToolkitDialog(onDismissRequest=onDismiss,title="Screenshot",confirm=confirmAction("Save"){onSave()},dismiss=dismissAction("Close"){onDismiss()}){when {
            loading->CircularProgressIndicator()
            bitmap!=null->Image(bitmap!!.asImageBitmap(),"Screenshot of the target device",Modifier.fillMaxWidth().heightIn(max=430.dp).clip(ToolkitShapes.inner),contentScale=ContentScale.Fit)
            else->Text("No preview")
        }}
}

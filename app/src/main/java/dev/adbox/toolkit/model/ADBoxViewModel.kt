package dev.adbox.toolkit.model

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import dev.adbox.toolkit.adb.AdbChannel
import dev.adbox.toolkit.adb.SyncTransfer
import dev.adbox.toolkit.fastboot.FastbootClient
import dev.adbox.toolkit.fastboot.FastbootDiagnostics
import dev.adbox.toolkit.rom.RomInstaller
import dev.adbox.toolkit.rom.RomPackage
import dev.adbox.toolkit.usb.Session
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import java.io.*

/**
 * The app's state. What can be done with it lives beside this file, one `*Actions.kt` per feature,
 * as extension functions, which is why the state they change is internal and not private.
 */
class ADBoxViewModel(app: Application) : AndroidViewModel(app) {
    internal val context = app.applicationContext
    internal val preferences = app.getSharedPreferences("adbox",Context.MODE_PRIVATE)
    internal val usb = app.getSystemService(Context.USB_SERVICE) as UsbManager
    internal val permissionAction = "${app.packageName}.USB_PERMISSION"
    internal val permissionRequestExtra = "${app.packageName}.USB_PERMISSION_REQUEST"
    internal var pendingUsbPermission: UsbPermissionRequest? = null
    internal var session: Session? = null
    internal var fastboot: FastbootClient? = null
    internal var connectedUsbName: String? = null
    /** Changes with every connection. Observable, so a dialog opened for an earlier one can close itself. */
    internal var generation by mutableStateOf(0)
    internal var uiVisible = false
    /** False while a system dialog, such as the one for USB access, is over the window. */
    internal var uiResumed = false
    internal var filesLoaded = false
    internal var appsLoadedSystem: Boolean? = null
    internal var logsLoaded = false
    internal var fileLoadKey: Pair<Int, String>? = null
    internal var appLoadKey: Pair<Int, Boolean>? = null
    internal var logReadJob: Job? = null
    internal var browseRequest = 0
    internal var appRequest = 0
    internal var searchRequest = 0
    internal var activeShell: AdbChannel? = null
    internal var shellJob: Job? = null
    internal var logJob: Job? = null
    internal var connectionWatch: Job? = null
    internal var operations by mutableIntStateOf(0)
    val busy: Boolean get() = operations > 0
    fun setUiVisible(visible: Boolean) {
        uiVisible = visible
        if (!visible) stopMirror()
    }
    fun ensurePageData(page: Screen) {
        if (device == null || device?.mode == "Sideload") return
        when (page) {
            Screen.Files -> if (!filesLoaded) browse()
            Screen.Apps -> if (appsLoadedSystem != includeSystem) refreshApps()
            Screen.Logcat -> if (!logsLoaded && !recording) refreshLogs()
            else -> Unit
        }
    }
    var status by mutableStateOf("")
        internal set
    var notice by mutableStateOf<String?>(null)
    var screen by mutableStateOf(Screen.Home)
    var device by mutableStateOf<DeviceInfo?>(null)
        internal set
    var fastbootDevice by mutableStateOf<FastbootInfo?>(null)
        internal set
    var fastbootOutput by mutableStateOf("")
        internal set
    var fastbootProgress by mutableFloatStateOf(-1f)
        internal set
    var fastbootPhase by mutableStateOf("")
        internal set
    // An installation stays locked in while its phone restarts and nothing is connected.
    val fastbootBusy:Boolean get()=busy&&(fastboot!=null||rom.running)
    val fastbootConnectionToken:Int get()=generation
    val connectionToken:Int get()=generation
    var fastbootDiagnostics by mutableStateOf<FastbootDiagnostics.Snapshot?>(null);internal set
    var fastbootPartition by mutableStateOf<FastbootDiagnostics.Partition?>(null);internal set
    var fastbootHistory by mutableStateOf(preferences.getString("fastbootHistory", "")!!.split('\n').filter(String::isNotBlank).take(20));internal set
    var usbTargets by mutableStateOf<List<UsbTarget>>(emptyList())
        internal set
    var shellRunning by mutableStateOf(false)
        internal set
    var output by mutableStateOf("")
        internal set
    var history by mutableStateOf(preferences.getString("history", "")!!.split('\n').filter(String::isNotBlank).take(20))
        internal set
    var remotePath by mutableStateOf("/sdcard")
        internal set
    var files by mutableStateOf<List<SyncTransfer.Entry>>(emptyList())
        internal set
    var packages by mutableStateOf<List<String>>(emptyList())
        internal set
    var includeSystem by mutableStateOf(false)
    var logs by mutableStateOf("")
        internal set
    var liveLogs by mutableStateOf(false)
        internal set
    var screenshot by mutableStateOf<ByteArray?>(null)
    internal val profiles=linkedMapOf<String,Profile>()
    internal val lost=linkedMapOf<String,LostConnection>()
    var connections by mutableStateOf<List<ConnectionSummary>>(emptyList());internal set
    var activeConnectionId by mutableStateOf<String?>(null);internal set
    var autoReconnect by mutableStateOf(preferences.getBoolean("reconnect",true));internal set
    var backgroundConnections by mutableStateOf(preferences.getBoolean("background",true));internal set
    var queuedUsb by mutableStateOf(preferences.getBoolean("queuedUsb",true));internal set
    var terminalRunning by mutableStateOf(false);internal set
    var terminalText by mutableStateOf("");internal set
    internal var terminalJob:Job?=null
    internal var terminalChannel:AdbChannel?=null
    internal var terminalInputs:Channel<String>?=null
    internal var terminalInputJob:Job?=null
    internal var terminalV2=true
    internal var terminalToken=0
    internal var mirrorToken=0
    internal var mirrorChannel:AdbChannel?=null
    var mirrorRunning by mutableStateOf(false);internal set
    var mirrorFullscreen by mutableStateOf(false)
    var mirrorFrame by mutableStateOf<android.graphics.Bitmap?>(null);internal set
    internal var mirrorJob:Job?=null
    var mirrorWidth by mutableIntStateOf(0);internal set
    var mirrorHeight by mutableIntStateOf(0);internal set
    var mirrorFps by mutableIntStateOf(0);internal set
    var mirrorReady by mutableStateOf(false);internal set
    var mirrorStatus by mutableStateOf("");internal set
    var searchResults by mutableStateOf<List<String>>(emptyList());internal set
    var scripts by mutableStateOf<List<SavedScript>>(emptyList());internal set
    var firmware by mutableStateOf<List<FirmwareItem>>(emptyList());internal set
    internal var firmwareDir:File?=null
    internal var firmwareTarget:String?=null
    var recordingIds by mutableStateOf<Set<String>>(emptySet());internal set
    val recording:Boolean get()=activeConnectionId in recordingIds
    internal val recordJobs=mutableMapOf<String,Job>()
    internal val recordChannels=java.util.concurrent.ConcurrentHashMap<String,AdbChannel>()
    internal var lastRecording:File?=context.filesDir.listFiles()?.filter{it.name.startsWith("logcat-")&&it.name.endsWith(".txt")}?.maxByOrNull{it.lastModified()}
    var advancedProgress by mutableStateOf("");internal set
    var sideload by mutableStateOf(SideloadStatus());internal set
    internal var sideloadToken=0
    var rom by mutableStateOf(RomStatus());internal set
    var romPackage by mutableStateOf<RomPackage?>(null);internal set
    var romLog by mutableStateOf("");internal set
    var romFirmware by mutableStateOf(false)
    /** Whether to erase the phone's data. Null until the user decides. */
    var romErase by mutableStateOf<Boolean?>(null)
    internal var romFreeSpace=0L
    internal var romInstaller:RomInstaller?=null

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val target = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java) else @Suppress("DEPRECATION") intent.getParcelableExtra<UsbDevice>(UsbManager.EXTRA_DEVICE)
            if (intent.action == permissionAction) {
                handleUsbPermission(intent, target)
            } else if (intent.action == UsbManager.ACTION_USB_DEVICE_DETACHED) {
                if (target?.deviceName == pendingUsbPermission?.target?.deviceName) clearUsbPermissionRequest()
                if (target?.deviceName == connectedUsbName) disconnect(true)
            }
            refreshUsb()
        }
    }
    init {
        val filter = IntentFilter(permissionAction).apply { addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED); addAction(UsbManager.ACTION_USB_DEVICE_DETACHED) }
        androidx.core.content.ContextCompat.registerReceiver(context,receiver,filter,androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        refreshUsb(); loadScripts(); startConnectionWatch()
    }
}

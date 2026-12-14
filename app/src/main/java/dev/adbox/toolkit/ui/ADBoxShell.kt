package dev.adbox.toolkit.ui

import dev.adbox.fina.ui.theme.FinaTheme
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.navigation3.runtime.*
import androidx.navigation3.scene.SceneInfo
import androidx.navigation3.scene.SinglePaneSceneStrategy
import androidx.navigation3.scene.rememberSceneState
import androidx.navigation3.ui.NavDisplay
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.itos.coui.layout.Scaffold
import dev.adbox.fina.ui.MainScreen
import dev.adbox.fina.ui.component.bottombar.BottomBarDestination
import dev.adbox.fina.ui.component.bottombar.coui.CouiFloatingBarReservedHeight
import dev.adbox.fina.ui.component.bottombar.NavBarVisibilityConfig
import dev.adbox.fina.ui.component.bottombar.NavigationBadgeState
import dev.adbox.fina.ui.component.coui.CouiSnackBarHost
import dev.adbox.fina.ui.navigation3.*
import dev.adbox.fina.ui.screen.about.AboutScreen
import dev.adbox.fina.ui.screen.about.LicenseTextScreen
import dev.adbox.fina.ui.screen.about.LicensesScreen
import dev.adbox.fina.ui.screen.colorpalette.ColorPaletteScreen
import dev.adbox.fina.ui.screen.settings.CategorySettingsScreen
import dev.adbox.fina.ui.screen.settings.SettingPagerCoui
import dev.adbox.toolkit.model.*
import dev.adbox.toolkit.ui.components.*
import dev.adbox.toolkit.ui.connection.ConnectionDialog
import dev.adbox.toolkit.ui.connection.RebootDialog
import dev.adbox.toolkit.ui.fastboot.FastbootScreen
import dev.adbox.toolkit.ui.fastboot.rememberFastbootImagePicker
import dev.adbox.toolkit.ui.home.HomePage
import dev.adbox.toolkit.ui.home.ScreenshotPrompt
import dev.adbox.toolkit.ui.navigation.*
import dev.adbox.toolkit.ui.rom.RomScreen
import dev.adbox.toolkit.ui.sideload.SideloadScreen
import dev.adbox.toolkit.ui.tools.*
import kotlinx.coroutines.launch

private const val BUSY_NOTICE = "Wait until this is finished"

/** FinaSU's window with ADBox's pages in it: the tabs, the pages opened from them, messages, and what opens on top. */
@Composable internal fun ADBoxShell(model: ADBoxViewModel) {
    val navigator = rememberNavigator(Route.Main)
    var tab by rememberSaveable { mutableStateOf(BottomBarDestination.Home) }
    ScreenSync(model, navigator, tab) { tab = it }

    CompositionLocalProvider(LocalNavigator provides navigator) {
        FinaTheme {
            var connect by remember { mutableStateOf(false) }
            var reboot by remember { mutableStateOf<String?>(null) }
            val onConnect = {
                model.refreshUsb()
                // With one device and nothing connected there is nothing to choose.
                val only = model.usbTargets.singleOrNull()?.takeIf { model.connections.isEmpty() && !model.busy }
                if (only != null) model.requestUsb(only.device) else connect = true
            }
            val onBack = { if (model.fastbootBusy) model.notice = BUSY_NOTICE else navigator.pop() }

            // The app holds these, not the pages, so a picked file still counts if its page closes.
            val files = rememberFilePrompts(model)
            val apps = rememberAppPrompts(model)
            val logs = rememberLogPrompts(model)
            val pickImage = rememberFastbootImagePicker(model)

            val page: @Composable (Screen) -> Unit = { screen ->
                val offline = model.device == null || model.device?.mode == "Sideload"
                when (screen) {
                    Screen.Home -> HomePage(model, onConnect) { reboot = it }
                    Screen.Tools -> ToolsScreen { model.screen = it }
                    Screen.Fastboot -> FastbootScreen(model, onConnect, { reboot = "bootloader" }, pickImage)
                    Screen.Sideload -> SideloadScreen(model, onConnect) { reboot = "recovery" }
                    Screen.Settings -> SettingPagerCoui(LocalBottomSpace.current)
                    Screen.Rom -> RomScreen(model, onConnect) { reboot = "bootloader" }
                    Screen.Backup -> if (offline && model.fastbootDevice == null) EmptyTool(screen, model, onConnect) else BackupScreen(model)
                    Screen.Scripts -> ScriptsScreen(model)
                    Screen.Console -> if (offline) EmptyTool(screen, model, onConnect) else ConsoleScreen(model)
                    Screen.Terminal -> if (offline) EmptyTool(screen, model, onConnect) else TerminalScreen(model)
                    Screen.Files -> if (offline) EmptyTool(screen, model, onConnect) else FilesScreen(model, files.upload, files.show, files.download)
                    Screen.Apps -> if (offline) EmptyTool(screen, model, onConnect) else AppsScreen(model, apps.install, apps.show)
                    Screen.Mirror -> if (offline) EmptyTool(screen, model, onConnect) else MirrorScreen(model)
                    Screen.Logcat -> if (offline) EmptyTool(screen, model, onConnect) else LogcatScreen(model, logs.exportRecording, logs.export)
                }
            }
            val entries = entryProvider<NavKey> {
                entry<Route.Main> {
                    MainScreen(tab, { tab = it }, badges(model), model.fastbootBusy, { model.notice = BUSY_NOTICE }) { destination, bottom ->
                        CompositionLocalProvider(LocalBottomSpace provides bottom) { page(destination.screen) }
                    }
                }
                entry<Route.Page> { key ->
                    CompositionLocalProvider(LocalPageBack provides onBack, LocalBottomSpace provides WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()) { page(key.screen) }
                }
                entry<Route.SettingsCategory> { key -> CategorySettingsScreen(key.key) }
                entry<Route.ColorPalette> { ColorPaletteScreen() }
                entry<Route.About> { AboutScreen() }
                entry<Route.Licenses> { LicensesScreen() }
                entry<Route.LicenseText> { key -> LicenseTextScreen(key.file) }
            }

            Box(Modifier.fillMaxSize()) {
                Scaffold(containerColor = MaterialTheme.colorScheme.background) { Pages(navigator, onBack, entries) }
                Messages(model, overBar = navigator.current() is Route.Main)
            }
            BackHandler(enabled = model.fastbootBusy) { model.notice = BUSY_NOTICE }
            HostEffects(model)
            ScreenshotPrompt(model)
            if (connect) ConnectionDialog(model) { connect = false }
            reboot?.let { RebootDialog(model, it) { reboot = null } }
        }
    }
}

/**
 * ADBox's own code opens a page by setting `model.screen`, FinaSU's by changing the navigator or the tab. This keeps the two the same,
 * whichever one moved.
 */
@Composable private fun ScreenSync(model: ADBoxViewModel, navigator: Navigator, tab: BottomBarDestination, onTab: (BottomBarDestination) -> Unit) {
    val currentTab by rememberUpdatedState(tab)
    fun shown() = navigator.backStack.asReversed().firstNotNullOfOrNull { (it as? Route.Page)?.screen } ?: currentTab.screen
    fun show(screen: Screen) {
        val route = Route.Page(screen)
        val home = tabOf(screen).takeIf { it in NavBarVisibilityConfig.visibleDestinations() }
        when {
            home?.screen == screen -> { navigator.popUntil { it == Route.Main }; onTab(home) }
            route in navigator.backStack -> navigator.popUntil { it == route }
            // A tab that Settings hides still opens when something needs it, as a page.
            else -> { if (home != null) onTab(home); navigator.push(route) }
        }
    }
    LaunchedEffect(model, navigator) {
        // After the window was closed, its pages are gone but the work on them may still run. Go back to it.
        if (navigator.backStackSize() == 1 && currentTab == BottomBarDestination.Home && model.screen != Screen.Home) { show(model.screen); withFrameNanos { } }
        launch { snapshotFlow { shown() }.collect { model.screen = it } }
        launch { snapshotFlow { model.screen }.collect { if (it != shown()) show(it) } }
    }
}

@Composable private fun Pages(navigator: Navigator, onBack: () -> Unit, entries: (NavKey) -> NavEntry<NavKey>) {
    val direction = LocalLayoutDirection.current
    val states = rememberSaveableStateHolderNavEntryDecorator<NavKey>()
    val decorated = rememberDecoratedNavEntries(backStack = navigator.backStack, entryDecorators = remember(states) { listOf(states) }, entryProvider = entries)
    val scene = rememberSceneState(entries = decorated, sceneStrategies = remember { listOf(SinglePaneSceneStrategy<NavKey>()) }, onBack = onBack)
    val gesture = rememberNavigationEventState(currentInfo = SceneInfo(scene.currentScene), backInfo = scene.previousScenes.map { SceneInfo(it) })
    NavigationBackHandler(state = gesture, isBackEnabled = scene.currentScene.previousEntries.isNotEmpty(), onBackCompleted = onBack)
    NavDisplay(
        sceneState = scene, navigationEventState = gesture,
        transitionSpec = { pushTransform(direction) }, popTransitionSpec = { popTransform(direction) }, predictivePopTransitionSpec = { popTransform(direction) }
    )
}

private fun badges(model: ADBoxViewModel) = NavigationBadgeState(
    adb = model.connections.count { !it.fastboot }, fastboot = model.connections.count { it.fastboot }, sideload = if (model.device?.mode == "Sideload") 1 else 0
)

/** Notices, and what ADBox is busy with, over whichever page is open. */
@Composable private fun BoxScope.Messages(model: ADBoxViewModel, overBar: Boolean) {
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(model.notice) {
        val text = model.notice ?: return@LaunchedEffect
        snack.showSnackbar(text)
        if (model.notice == text) model.notice = null
    }
    // Pages that show their own progress don't need this one too.
    val shownOnPage = when (model.screen) {
        Screen.Rom -> model.rom.running
        Screen.Sideload -> model.sideload.running
        Screen.Fastboot -> model.fastbootBusy
        Screen.Backup -> true
        else -> false
    }
    Column(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().imePadding().navigationBarsPadding().padding(bottom = if (overBar) CouiFloatingBarReservedHeight else 0.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ToolkitBusy(if (model.busy && !shownOnPage && snack.currentSnackbarData == null) model.status else null)
        CouiSnackBarHost(hostState = snack)
    }
}

/** What the open page and the running work ask of the window and the phone. */
@Composable private fun HostEffects(model: ADBoxViewModel) {
    LaunchedEffect(model.screen, model.activeConnectionId) { model.ensurePageData(model.screen) }

    val view = LocalView.current
    val keepOn = model.sideload.running || model.rom.running
    DisposableEffect(keepOn, view) {
        val previous = view.keepScreenOn
        if (keepOn) view.keepScreenOn = true
        onDispose { view.keepScreenOn = previous }
    }

    LaunchedEffect(model.screen, model.device) { if (model.screen != Screen.Mirror || model.device == null) model.mirrorFullscreen = false }
    BackHandler(enabled = model.mirrorFullscreen) { model.mirrorFullscreen = false }
    val window = LocalActivity.current?.window
    DisposableEffect(model.mirrorFullscreen, window) {
        val bars = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        if (model.mirrorFullscreen) {
            bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            bars?.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { bars?.show(WindowInsetsCompat.Type.systemBars()) }
    }

    val context = LocalContext.current
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}

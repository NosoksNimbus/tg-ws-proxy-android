package org.flowseal.tgwsproxy

import org.flowseal.tgwsproxy.ui.motion
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedContent
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import org.flowseal.tgwsproxy.ui.Onboarding
import org.flowseal.tgwsproxy.ui.PowerSave
import android.content.BroadcastReceiver
import android.content.Context
import android.content.IntentFilter
import android.os.PowerManager
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.background
import org.flowseal.tgwsproxy.ui.AdvancedScreen
import org.flowseal.tgwsproxy.ui.LogScreen
import org.flowseal.tgwsproxy.ui.MoreScreen
import org.flowseal.tgwsproxy.ui.SystemScreen
import org.flowseal.tgwsproxy.ui.WarpStatesScreen
import org.flowseal.tgwsproxy.ui.WarpAppsScreen
import org.flowseal.tgwsproxy.ui.WarpSiteScreen
import org.flowseal.tgwsproxy.ui.CheckScreen
import org.flowseal.tgwsproxy.ui.TrafficScreen
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import org.flowseal.tgwsproxy.ui.AppTheme
import org.flowseal.tgwsproxy.ui.G
import org.flowseal.tgwsproxy.ui.Themes
import org.flowseal.tgwsproxy.ui.GlassBackground
import org.flowseal.tgwsproxy.ui.GlassNav
import org.flowseal.tgwsproxy.ui.HomeScreen
import org.flowseal.tgwsproxy.ui.NavItem
import org.flowseal.tgwsproxy.ui.SettingsScreen
import org.flowseal.tgwsproxy.ui.WarpScreen

class MainActivity : ComponentActivity() {

    companion object {
        /** Read by [InstallReceiver] to decide whether to post a notification. */
        @Volatile var visible = false
        private const val EXTRA_OPEN_WARP = "open_warp"
        /** Opens (or returns to) the app on the WARP tab; used by the home-screen widget. */
        fun warpTabIntent(ctx: Context): Intent = Intent(ctx, MainActivity::class.java)
            .putExtra(EXTRA_OPEN_WARP, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP)
        /** The permission dialog is shown at most once per process. */
        @Volatile private var notifAsked = false
    }

    /** Only after onboarding, and never more than twice in total (Android stops showing it then). */
    private fun maybeAskNotifications() {
        if (Build.VERSION.SDK_INT < 33 || notifAsked || !Settings.onboardingDone(this)) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            == PackageManager.PERMISSION_GRANTED || Settings.notifAsks(this) >= 2
        ) return
        notifAsked = true
        Settings.addNotifAsk(this)
        ActivityCompat.requestPermissions(
            this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
    }

    private val vm: MainViewModel by viewModels()

    private val powerReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            PowerSave.active = Settings.batterySaving(this@MainActivity)
        }
    }
    private var powerReceiverOn = false
    private var openWarpRequested by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb()),
            navigationBarStyle = SystemBarStyle.dark(Color.Transparent.toArgb()),
        )
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) CrashLog.showIfAny(this)

        maybeAskNotifications()
        Themes.current = AppTheme.of(Settings.theme(this))
        vm.autoCheckOnOpen()

        setContent {
            MaterialTheme(
                typography = org.flowseal.tgwsproxy.ui.AppTypography,
                colorScheme = (if (Themes.palette.dark) darkColorScheme() else lightColorScheme()).copy(
                    primary = G.cyan, background = G.bg, surface = G.surface, onSurface = G.text)
            ) {
                androidx.compose.runtime.CompositionLocalProvider(
                    androidx.compose.material3.LocalTextStyle provides androidx.compose.ui.text.TextStyle(
                        fontFamily = org.flowseal.tgwsproxy.ui.InterFamily, color = G.text)
                ) { App() }
            }
        }
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Composable
    private fun App() {
        val pager = rememberPagerState { 3 }
        val scope = rememberCoroutineScope()
        var showHelp by rememberSaveable { mutableStateOf(!Settings.onboardingDone(this@MainActivity)) }
        // Full-screen overlay: 0 none, 1 More, 2 Log, 3 Advanced, 4 System, 5 WARP states, 6 Check, 7 Traffic, 8 WARP apps, 9 config site
        var overlay by rememberSaveable { mutableIntStateOf(0) }
        LaunchedEffect(overlay) { vm.logVisible = overlay == 2 }
        LaunchedEffect(openWarpRequested) {
            if (openWarpRequested) {
                overlay = 0
                pager.scrollToPage(1)
                openWarpRequested = false
            }
        }
        val light = !Themes.palette.dark
        LaunchedEffect(light) {
            val bar = if (light) SystemBarStyle.light(Color.Transparent.toArgb(), Color.Transparent.toArgb())
            else SystemBarStyle.dark(Color.Transparent.toArgb())
            enableEdgeToEdge(statusBarStyle = bar, navigationBarStyle = bar)
        }

        val export = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/json")) { uri ->
            if (uri != null && vm.saveForm()) vm.exportTo(uri)
        }
        val import = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) vm.importFrom(uri)
        }

        val items = listOf(
            NavItem(stringResource(R.string.tab_home), R.drawable.ic_nav_home),
            NavItem(stringResource(R.string.tab_warp), R.drawable.ic_nav_warp),
            NavItem(stringResource(R.string.tab_settings), R.drawable.ic_nav_settings),
        )

        Box(Modifier.fillMaxSize()) {
            GlassBackground()
            HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxSize().statusBarsPadding(),
                beyondViewportPageCount = 1,
            ) { page ->
                Box(Modifier.fillMaxSize()) {
                    when (page) {
                        0 -> HomeScreen(vm, onOpenMenu = { overlay = 1 }, onOpenRoute = { overlay = 6 },
                            onOpenWarp = { scope.launch { pager.animateScrollToPage(1) } })
                        1 -> WarpScreen(vm, onOpenStates = { overlay = 5 }, onOpenApps = { overlay = 8 },
                            onOpenCheck = { overlay = 6 }, onOpenTraffic = { overlay = 7 },
                            onOpenSite = { overlay = 9 })
                        else -> SettingsScreen(vm,
                            onOpenAdvanced = { overlay = 3 }, onOpenSystem = { overlay = 4 })
                    }
                }
            }
            GlassNav(
                items, pager.currentPage + pager.currentPageOffsetFraction,
                { scope.launch { pager.animateScrollToPage(it) } },
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp).fillMaxWidth())
            // Sub-screens slide in over the tabs and slide back out.
            AnimatedContent(
                targetState = overlay,
                modifier = Modifier.fillMaxSize(),
                transitionSpec = {
                    if (targetState != 0) {
                        (fadeIn(motion()) + slideInHorizontally(motion()) { it / 8 }) togetherWith fadeOut(motion(120))
                    } else {
                        fadeIn(motion(120)) togetherWith
                            (fadeOut(motion(180)) + slideOutHorizontally(motion(180)) { it / 8 })
                    }
                },
                label = "overlay",
            ) { screen ->
                if (screen == 0) Box(Modifier.fillMaxSize())
                else Box(Modifier.fillMaxSize().background(G.bg).statusBarsPadding().navigationBarsPadding()) {
                    when (screen) {
                        1 -> MoreScreen(
                            vm, onBack = { overlay = 0 },
                            onExport = { export.launch("tg-ws-proxy-settings.json") },
                            onImport = { import.launch(arrayOf("*/*")) },
                            onOpenLog = { overlay = 2 },
                            onHelp = { showHelp = true })
                        2 -> LogScreen(vm, onBack = { overlay = 1 })
                        3 -> AdvancedScreen(vm, onBack = { overlay = 0 }, onOpenCheck = { overlay = 6 })
                        4 -> SystemScreen(vm, onBack = { overlay = 0 })
                        5 -> WarpStatesScreen(onBack = { overlay = 0 })
                        6 -> CheckScreen(vm, onBack = { overlay = 0 },
                            onOpenWarp = { overlay = 0; scope.launch { pager.animateScrollToPage(1) } })
                        7 -> TrafficScreen(vm, onBack = { overlay = 0 })
                        9 -> WarpSiteScreen(onBack = { overlay = 0 })
                        else -> WarpAppsScreen(onBack = { overlay = 0 })
                    }
                }
            }
            if (showHelp) {
                Onboarding(
                    onDone = {
                        Settings.setOnboardingDone(this@MainActivity, true)
                        showHelp = false
                        maybeAskNotifications()
                    })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent()
    }

    override fun onResume() {
        super.onResume()
        visible = true
        PowerSave.active = Settings.batterySaving(this)
        if (!powerReceiverOn) {
            registerReceiver(powerReceiver, IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED))
            powerReceiverOn = true
        }
        vm.setActive(true)
        handleIntent()
    }

    override fun onPause() {
        visible = false
        if (powerReceiverOn) {
            unregisterReceiver(powerReceiver)
            powerReceiverOn = false
        }
        vm.setActive(false)
        super.onPause()
    }

    private fun handleIntent() {
        if (intent.hasExtra(EXTRA_OPEN_WARP)) {
            intent.removeExtra(EXTRA_OPEN_WARP)
            openWarpRequested = true
        }
        if (intent.hasExtra(ProxyService.EXTRA_INSTALL_UPDATE)) {
            val wantInstall = intent.getBooleanExtra(ProxyService.EXTRA_INSTALL_UPDATE, false)
            intent.removeExtra(ProxyService.EXTRA_INSTALL_UPDATE)
            if (wantInstall) vm.installPending() else vm.renderUpdate()
        }
    }
}

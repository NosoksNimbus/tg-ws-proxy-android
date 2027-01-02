package org.flowseal.tgwsproxy.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.flowseal.tgwsproxy.MainViewModel
import org.flowseal.tgwsproxy.Net
import org.flowseal.tgwsproxy.R
import org.flowseal.tgwsproxy.RunState
import org.flowseal.tgwsproxy.WarpManager

/**
 * The WARP tab: header (network badge + help), status hero with the main on/off button, configs,
 * apps in the tunnel, the automatic switches, then "Связь" (route, connection check, traffic).
 */
@Composable
fun WarpScreen(
    vm: MainViewModel, onOpenStates: () -> Unit = {}, onOpenApps: () -> Unit = {},
    onOpenCheck: () -> Unit = {}, onOpenTraffic: () -> Unit = {}, onOpenSite: () -> Unit = {},
) {
    val ctx = LocalContext.current
    // Re-read when the switches change outside this screen (home-screen widget).
    val switches = WarpManager.switchVersion
    var mobile by remember(switches) { mutableStateOf(WarpManager.enabled(ctx)) }
    var wifi by remember(switches) { mutableStateOf(WarpManager.wifiEnabled(ctx)) }
    // The last check found no direct way to Telegram: say so in the (off) hero instead of a separate card.
    val suggest = remember(vm.checkHistory) {
        val last = vm.checkHistory.lastOrNull()
        last != null && ((last.ws == null && last.tcp == null) || (last.reachable < 3 && !WarpManager.hasConfig(ctx)))
    }

    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
    ) {
        ScreenHeader(stringResource(R.string.tab_warp), trailing = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NetworkBadge(vm)
                IconSquareButton(R.drawable.ic_help, stringResource(R.string.warp_help_desc), onOpenStates, size = 44.dp)
            }
        })
        GapH(8.dp)
        WarpHeroCard(
            on = mobile || wifi,
            proxyOn = vm.runState == RunState.ON || vm.runState == RunState.STARTING,
            suggest = suggest,
            onToggle = { on ->
                WarpManager.setMaster(ctx, on, Net.current(ctx) == Net.WIFI)
                mobile = WarpManager.enabled(ctx)
                wifi = WarpManager.wifiEnabled(ctx)
            })
        GapH(12.dp)
        WarpConfigsCard(onOpenSite)
        GapH(12.dp)
        WarpAppsCard(onOpenApps)
        GapH(12.dp)
        WarpSwitchesCard(
            mobile, wifi,
            onMobile = { mobile = it; WarpManager.setEnabled(ctx, it) },
            onWifi = { wifi = it; WarpManager.setWifiEnabled(ctx, it) })
        GapH(16.dp)
        LinkSection(vm, onOpenCheck, onOpenTraffic)
        GapH(120.dp)
    }
}

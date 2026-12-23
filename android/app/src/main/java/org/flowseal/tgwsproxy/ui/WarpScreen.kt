package org.flowseal.tgwsproxy.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.flowseal.tgwsproxy.MainViewModel
import org.flowseal.tgwsproxy.R

/** Warp.dc.html: header with the help button, status card, configs, apps, switches. */
@Composable
fun WarpScreen(vm: MainViewModel, onOpenStates: () -> Unit = {}, onOpenApps: () -> Unit = {}) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
    ) {
        ScreenHeader(stringResource(R.string.tab_warp), trailing = {
            IconSquareButton(R.drawable.ic_help, stringResource(R.string.warp_help_desc), onOpenStates, size = 44.dp)
        })
        GapH(8.dp)
        WarpStatusCard()
        GapH(12.dp)
        WarpConfigsCard()
        GapH(12.dp)
        WarpAppsCard(onOpenApps)
        GapH(12.dp)
        WarpSwitchesCard()
        GapH(120.dp)
    }
}

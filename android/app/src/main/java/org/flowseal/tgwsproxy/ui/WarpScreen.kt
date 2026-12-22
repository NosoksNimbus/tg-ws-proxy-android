package org.flowseal.tgwsproxy.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.flowseal.tgwsproxy.MainViewModel
import org.flowseal.tgwsproxy.R

/** WARP tab: status summary, configs, apps in the tunnel, switches, how-to. */
@Composable
fun WarpScreen(vm: MainViewModel, onOpenStates: () -> Unit = {}) {
    val ctx = LocalContext.current
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
    ) {
        ScreenTitle(stringResource(R.string.tab_warp))
        WarpStatusCard()
        GapH(16.dp)
        WarpConfigsCard()
        GapH(16.dp)
        WarpAppsCard()
        GapH(16.dp)
        WarpSwitchesCard()
        GapH(16.dp)
        GlassCard(Modifier.fillMaxWidth()) {
            SectionTitle(stringResource(R.string.warp_howto_title))
            Hint(stringResource(R.string.warp_howto_text))
            GapH(8.dp)
            GlassButton(stringResource(R.string.warp_states_open), onOpenStates, Modifier.fillMaxWidth())
            GapH(8.dp)
            GlassButton(
                stringResource(R.string.warp_open_site),
                {
                    ctx.startActivity(
                        android.content.Intent(
                            android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse("https://warp-generation.github.io/")))
                },
                Modifier.fillMaxWidth(),
            )
        }
        GapH(120.dp)
    }
}

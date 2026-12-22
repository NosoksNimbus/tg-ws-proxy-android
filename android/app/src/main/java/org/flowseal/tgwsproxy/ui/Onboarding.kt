package org.flowseal.tgwsproxy.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.BackHandler
import org.flowseal.tgwsproxy.R

/** Walkthrough (first launch and "How to use"): four numbered steps, Start / Skip. */
@Composable
fun Onboarding(onDone: () -> Unit) {
    BackHandler { onDone() }
    val steps = listOf(
        R.string.ob_t1 to R.string.ob_d1,
        R.string.ob_t2 to R.string.ob_d2,
        R.string.ob_t3 to R.string.ob_d3,
        R.string.ob_t4 to R.string.ob_d4,
    )
    Box(Modifier.fillMaxSize().background(G.bg).statusBarsPadding().navigationBarsPadding()) {
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 16.dp)) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                GapH(24.dp)
                Box(
                    Modifier.size(88.dp).clip(CircleShape).background(G.tint.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(R.drawable.ic_nav_home), null, tint = G.cyan, modifier = Modifier.size(40.dp))
                }
                GapH(20.dp)
                Text(stringResource(R.string.ob_head), color = G.text, fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
                Text(stringResource(R.string.ob_sub), color = G.textDim, fontSize = 15.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
                GapH(24.dp)
                steps.forEachIndexed { i, (t, d) ->
                    if (i > 0) GapH(10.dp)
                    GlassCard(Modifier.fillMaxWidth(), padding = 14.dp) {
                        Row(verticalAlignment = Alignment.Top) {
                            Box(
                                Modifier.size(32.dp).clip(CircleShape).background(G.chipBg),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("${i + 1}", color = G.chipText, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            }
                            GapW(12.dp)
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(t), color = G.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                                Text(stringResource(d), color = G.textDim, fontSize = 14.sp, lineHeight = 20.sp,
                                    modifier = Modifier.padding(top = 3.dp))
                            }
                        }
                    }
                }
                GapH(16.dp)
            }
            GlassButton(stringResource(R.string.ob_done), onDone, Modifier.fillMaxWidth(), primary = true)
            Text(
                stringResource(R.string.ob_skip), color = G.textDim, fontSize = 15.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp).clip(CircleShape)
                    .clickable(onClick = onDone).padding(vertical = 12.dp))
        }
    }
}

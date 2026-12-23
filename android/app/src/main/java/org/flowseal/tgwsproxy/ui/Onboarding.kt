package org.flowseal.tgwsproxy.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.flowseal.tgwsproxy.R

/** Onboarding.dc.html (first launch and "How to use"): logo tile, title, four step cards, Start / Skip. */
@Composable
fun Onboarding(onDone: () -> Unit) {
    BackHandler { onDone() }
    val steps = listOf(
        R.string.ob_t1 to R.string.ob_d1,
        R.string.ob_t2 to R.string.ob_d2,
        R.string.ob_t3 to R.string.ob_d3,
        R.string.ob_t4 to R.string.ob_d4,
    )
    Column(Modifier.fillMaxSize().background(G.bg).navigationBarsPadding()) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 56.dp)) {
                val tile = RoundedCornerShape(20.dp)
                Box(
                    Modifier.size(64.dp).clip(tile).background(Color(0xFF162A47))
                        .border(1.dp, Color(0xFF2B4A78), tile),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(R.drawable.ic_nav_warp), null, tint = G.cyan, modifier = Modifier.size(32.dp))
                }
                Heading(stringResource(R.string.ob_head), 28f, Modifier.padding(top = 20.dp),
                    weight = FontWeight.ExtraBold, lineHeight = 34f)
                Txt(stringResource(R.string.ob_sub), 14f, Modifier.padding(top = 8.dp), G.textDim, lineHeight = 21f)
            }
            Column(
                Modifier.padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                steps.forEachIndexed { i, (t, d) ->
                    GlassCard(Modifier.fillMaxWidth(), 18.dp, padding = 14.dp) {
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Box(
                                Modifier.size(32.dp).clip(CircleShape).background(G.chipBg),
                                contentAlignment = Alignment.Center,
                            ) { Txt("${i + 1}", 14f, color = G.chipText, weight = FontWeight.Bold) }
                            Column(Modifier.weight(1f)) {
                                Txt(stringResource(t), 15f, weight = FontWeight.SemiBold)
                                Txt(stringResource(d), 13f, Modifier.padding(top = 2.dp), G.textDim, lineHeight = 19f)
                            }
                        }
                    }
                }
            }
        }
        // Bottom block: left / right / bottom 24; Start 54 / r16 / 16px; Skip 44, margin-top 6, 14px / 600 dim.
        Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 24.dp)) {
            AccentButton(stringResource(R.string.ob_done), onDone, Modifier.fillMaxWidth(),
                height = 54.dp, radius = 16.dp, textSize = 16f)
            Box(
                Modifier.padding(top = 6.dp).fillMaxWidth().height(44.dp).clickable(onClick = onDone),
                contentAlignment = Alignment.Center,
            ) { Txt(stringResource(R.string.ob_skip), 14f, color = G.textDim, weight = FontWeight.SemiBold, align = TextAlign.Center) }
        }
    }
}

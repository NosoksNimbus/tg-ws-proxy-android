package org.flowseal.tgwsproxy.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.flowseal.tgwsproxy.MainViewModel
import org.flowseal.tgwsproxy.R
import org.flowseal.tgwsproxy.Settings

/** Settings.dc.html. Everything applies immediately (concept header "Применяются сразу"). */
@Composable
fun SettingsScreen(vm: MainViewModel, onOpenAdvanced: () -> Unit = {}, onOpenSystem: () -> Unit = {}) {
    val f = vm.form
    val ctx = LocalContext.current
    var reveal by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf("") }
    TabColumn {
        ScreenHeader(stringResource(R.string.tab_settings), trailing = {
            Txt(stringResource(R.string.settings_applied), 12f, color = G.textDim)
        })
        GapH(8.dp)

        // Theme card: padding 12/16, title, tiles gap 8 margin-top 10.
        GlassCard(Modifier.fillMaxWidth(), padding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
            Heading(stringResource(R.string.theme_title), 15f)
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeTile(AppTheme.GLASS, R.string.theme_glass, Color(0xFF14305A), false, ctx)
                ThemeTile(AppTheme.GTA, R.string.theme_gta, Color(0xFF2B1B4A), false, ctx)
                ThemeTile(AppTheme.AMOLED, R.string.theme_amoled, Color(0xFF000000), true, ctx)
                ThemeTile(AppTheme.LIGHT, R.string.theme_light, Color(0xFFEEF2F9), false, ctx)
            }
        }

        // Connection values: padding 4/16, rows min 52.
        GapH(12.dp)
        ListCard(Modifier.fillMaxWidth()) {
            ListRow(stringResource(R.string.port), minHeight = 52.dp, onClick = { editing = "port" },
                trailing = { MonoText(f.port) })
            ListRow(stringResource(R.string.secret), minHeight = 52.dp, onClick = { editing = "secret" },
                trailing = {
                    MonoText(if (reveal) f.secret else "\u2022\u2022\u2022\u2022 \u2022\u2022\u2022\u2022 " + f.secret.takeLast(4))
                    val shape = RoundedCornerShape(12.dp)
                    Box(
                        Modifier.requiredSize(40.dp).clip(shape).background(G.raised).clickable { reveal = !reveal },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(painterResource(R.drawable.ic_eye),
                            stringResource(if (reveal) R.string.secret_hide else R.string.secret_show),
                            tint = G.text, modifier = Modifier.size(18.dp))
                    }
                })
            ListRow(stringResource(R.string.fake_tls), subtitle = stringResource(R.string.fake_tls_sub),
                divider = false, minHeight = 52.dp, onClick = { editing = "fake" },
                trailing = { MonoText(f.fakeTls.ifBlank { "\u2014" }) })
        }

        GapH(12.dp)
        ListCard(Modifier.fillMaxWidth()) {
            GlassSwitchRow(stringResource(R.string.cfproxy), f.cfproxy, { f.cfproxy = it; vm.saveQuiet() },
                stringResource(R.string.cfproxy_sub), divider = true)
            GlassSwitchRow(stringResource(R.string.h2_media), f.h2Media, { f.h2Media = it; vm.saveQuiet() },
                stringResource(R.string.h2_media_sub), divider = true)
            GlassSwitchRow(stringResource(R.string.tls_fragment), f.tlsFragment, { f.tlsFragment = it; vm.saveQuiet() },
                stringResource(R.string.tls_fragment_sub), divider = false)
        }

        GapH(12.dp)
        ListCard(Modifier.fillMaxWidth(), verticalPadding = 2.dp) {
            ListRow(stringResource(R.string.link_advanced), subtitle = stringResource(R.string.link_advanced_sub),
                minHeight = 56.dp, onClick = onOpenAdvanced, trailing = { ChevronIcon() })
            ListRow(stringResource(R.string.link_system), subtitle = stringResource(R.string.link_system_sub),
                divider = false, minHeight = 56.dp, onClick = onOpenSystem, trailing = { ChevronIcon() })
        }
    }

    if (editing.isNotEmpty()) {
        val close = { editing = ""; vm.loadForm() }
        AlertDialog(
            onDismissRequest = close,
            containerColor = G.surface,
            title = {
                Heading(stringResource(when (editing) {
                    "port" -> R.string.port; "secret" -> R.string.secret; else -> R.string.fake_tls }), 17f)
            },
            text = {
                Column {
                    when (editing) {
                        "port" -> GlassField(f.port, { f.port = it; f.portError = null },
                            stringResource(R.string.port), number = true, error = f.portError, mono = true)
                        "secret" -> {
                            GlassField(f.secret, { f.secret = it; f.secretError = null },
                                stringResource(R.string.secret), error = f.secretError, mono = true)
                            SecondaryButton(stringResource(R.string.secret_new), { vm.newSecret() },
                                Modifier.fillMaxWidth().padding(top = 6.dp))
                        }
                        else -> GlassField(f.fakeTls, { f.fakeTls = it },
                            stringResource(R.string.fake_tls), mono = true)
                    }
                }
            },
            confirmButton = {
                TextButton({ if (vm.saveForm()) editing = "" }) {
                    Txt(stringResource(R.string.edit_ok), 14f, color = G.cyan, weight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(close) { Txt(stringResource(R.string.edit_cancel), 14f, color = G.textDim, weight = FontWeight.SemiBold) }
            },
        )
    }
}

/** Theme tile: border 2 (accent when selected), radius 14; swatch margin 4 / h34 / r9; label 12/600 padding-bottom 6. */
@Composable
private fun RowScope.ThemeTile(theme: AppTheme, label: Int, swatch: Color, swatchBorder: Boolean, ctx: android.content.Context) {
    val on = Themes.current == theme
    val shape = RoundedCornerShape(14.dp)
    val sw = RoundedCornerShape(9.dp)
    Column(
        Modifier.weight(1f).clip(shape).border(2.dp, if (on) G.cyan else G.border, shape)
            .clickable { Themes.current = theme; Settings.setTheme(ctx, theme.key) }.padding(2.dp),
    ) {
        Box(
            Modifier.padding(4.dp).fillMaxWidth().height(34.dp).clip(sw).background(swatch)
                .then(if (swatchBorder) Modifier.border(1.dp, Color(0xFF2A3856), sw) else Modifier))
        Txt(stringResource(label), 12f, Modifier.fillMaxWidth().padding(bottom = 6.dp), G.text,
            FontWeight.SemiBold, align = TextAlign.Center)
    }
}

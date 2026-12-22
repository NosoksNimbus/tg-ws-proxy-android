package org.flowseal.tgwsproxy.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.flowseal.tgwsproxy.MainViewModel
import org.flowseal.tgwsproxy.R
import org.flowseal.tgwsproxy.qr.QrCode

/** "Add to Telegram" bottom sheet: QR code, masked link, open / copy / share, change secret. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareSheet(vm: MainViewModel, onDismiss: () -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var confirm by remember { mutableStateOf(false) }
    val link = vm.shareLinkText
    val qr = remember(link) { QrCode.encode(link) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        containerColor = G.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.share_sheet_title), color = G.text, fontSize = 22.sp,
                    fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.share_sheet_close), color = G.textDim)
                }
            }
            Hint(stringResource(R.string.share_sheet_sub), Modifier.padding(top = 2.dp))
            GapH(14.dp)
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                QrView(qr, stringResource(R.string.share_sheet_qr_desc), Modifier.size(220.dp))
            }
            GapH(14.dp)
            val boxShape = RoundedCornerShape(12.dp)
            Text(
                vm.shareLinkMasked,
                Modifier.fillMaxWidth().clip12().background(G.bg).border(1.dp, G.border, boxShape)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                color = G.cyan, fontSize = 12.sp, lineHeight = 18.sp, fontFamily = FontFamily.Monospace)
            GapH(14.dp)
            GlassButton(
                stringResource(R.string.share_sheet_open), { vm.openInTelegram() },
                Modifier.fillMaxWidth().height(52.dp), primary = true)
            GapH(10.dp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassButton(stringResource(R.string.share_sheet_copy), { vm.copyLink() }, Modifier.weight(1f))
                GlassButton(stringResource(R.string.share_sheet_share), { vm.shareLink() }, Modifier.weight(1f))
            }
            GapH(6.dp)
            TextButton(onClick = { confirm = true }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.share_sheet_new_secret), color = G.pink,
                    fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
            Hint(stringResource(R.string.share_sheet_hint), Modifier.fillMaxWidth(), center = true)
        }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.share_sheet_confirm_title)) },
            text = { Text(stringResource(R.string.share_sheet_confirm_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    vm.regenerateSecret()
                }) { Text(stringResource(R.string.share_sheet_new_secret), color = G.pink) }
            },
            dismissButton = {
                TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.warp_cancel)) }
            },
        )
    }
}

private fun Modifier.clip12(): Modifier = this.then(Modifier.clip(RoundedCornerShape(12.dp)))

/** Draws [qr] dark-on-white with a 4-module quiet zone inside a rounded white card. */
@Composable
private fun QrView(qr: QrCode?, description: String, modifier: Modifier = Modifier) {
    val cardShape = RoundedCornerShape(20.dp)
    Box(
        modifier.clip(cardShape).background(Color.White).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        if (qr != null) {
            Canvas(Modifier.fillMaxWidth().padding(10.dp).aspectSquare()) {
                val quiet = 4
                val total = qr.size + quiet * 2
                val cell = size.width / total
                for (y in 0 until qr.size) for (x in 0 until qr.size) {
                    if (qr.get(x, y)) {
                        drawRect(
                            Color(0xFF0B1220),
                            topLeft = Offset((x + quiet) * cell, (y + quiet) * cell),
                            size = Size(cell + 0.5f, cell + 0.5f),
                        )
                    }
                }
            }
        }
    }
}

private fun Modifier.aspectSquare(): Modifier = this.then(Modifier.aspectRatio(1f))

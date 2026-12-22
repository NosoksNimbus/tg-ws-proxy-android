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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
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

    // Sheet: 694dp tall, top radius 28, 1dp top border, padding 12 20 20 20, page behind = #070C16.
    val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val borderColor = G.border
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = state,
        modifier = Modifier.drawWithContent {
            drawContent()
            val r = 28.dp.toPx()
            val h = 0.5.dp.toPx()
            val top = Path().apply {
                moveTo(h, r)
                arcTo(Rect(h, h, h + 2 * (r - h), h + 2 * (r - h)), 180f, 90f, false)
                lineTo(size.width - r, h)
                arcTo(Rect(size.width - h - 2 * (r - h), h, size.width - h, h + 2 * (r - h)), 270f, 90f, false)
            }
            drawPath(top, borderColor, style = Stroke(width = 1.dp.toPx()))
        },
        containerColor = G.surface,
        scrimColor = G.scrim,
        shape = sheetShape,
        tonalElevation = 0.dp,
        dragHandle = null,
    ) {
        Column(
            Modifier.fillMaxWidth().height(694.dp).verticalScroll(rememberScrollState())
                .padding(start = 20.dp, top = 12.dp, end = 20.dp, bottom = 20.dp),
        ) {
            // Handle 40x4, radius 2, #2A3856, centred, margin-bottom 14.
            Box(
                Modifier.align(Alignment.CenterHorizontally).padding(bottom = 14.dp)
                    .size(width = 40.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(G.toggleOff))
            Row(
                Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Heading(stringResource(R.string.share_sheet_title), 22f, weight = FontWeight.ExtraBold)
                IconGhostButton(R.drawable.ic_close, stringResource(R.string.share_sheet_close), onDismiss)
            }
            Txt(stringResource(R.string.share_sheet_sub), 13f, Modifier.padding(top = 2.dp), G.textDim, lineHeight = 19f)
            Box(Modifier.fillMaxWidth().padding(top = 14.dp), contentAlignment = Alignment.Center) {
                QrView(qr, stringResource(R.string.share_sheet_qr_desc))
            }
            val boxShape = RoundedCornerShape(12.dp)
            MonoText(
                vm.shareLinkMasked,
                Modifier.padding(top = 14.dp).fillMaxWidth().clip(boxShape).background(G.bg)
                    .border(1.dp, G.border, boxShape).padding(horizontal = 12.dp, vertical = 10.dp),
                size = 12f, lineHeight = 18f)
            PrimaryButton(
                stringResource(R.string.share_sheet_open), { vm.openInTelegram() },
                Modifier.padding(top = 14.dp).fillMaxWidth())
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton(stringResource(R.string.share_sheet_copy), { vm.copyLink() }, Modifier.weight(1f))
                SecondaryButton(stringResource(R.string.share_sheet_share), { vm.shareLink() }, Modifier.weight(1f))
            }
            DangerButton(
                stringResource(R.string.share_sheet_new_secret), { confirm = true },
                Modifier.padding(top = 10.dp).fillMaxWidth())
            Txt(stringResource(R.string.share_sheet_hint), 12f, Modifier.fillMaxWidth(), G.textDim,
                lineHeight = 17f, align = TextAlign.Center)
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

/**
 * QR card: padding 14, radius 20, fill #F4F8FF, the code is 188x188 (modules #0B1220, no extra quiet
 * zone: the 14dp padding is the margin, as in the concept).
 */
@Composable
private fun QrView(qr: QrCode?, description: String, modifier: Modifier = Modifier) {
    val cardShape = RoundedCornerShape(20.dp)
    Box(
        modifier.clip(cardShape).background(G.qrCard).padding(14.dp).size(188.dp)
            .semantics { contentDescription = description },
    ) {
        if (qr != null) {
            Canvas(Modifier.size(188.dp)) {
                val cell = size.width / qr.size
                for (y in 0 until qr.size) for (x in 0 until qr.size) {
                    if (qr.get(x, y)) {
                        val l = Math.round(x * cell).toFloat()
                        val t = Math.round(y * cell).toFloat()
                        val r = Math.round((x + 1) * cell).toFloat()
                        val b = Math.round((y + 1) * cell).toFloat()
                        drawRect(Color(0xFF0B1220), topLeft = Offset(l, t), size = Size(r - l, b - t))
                    }
                }
            }
        }
    }
}

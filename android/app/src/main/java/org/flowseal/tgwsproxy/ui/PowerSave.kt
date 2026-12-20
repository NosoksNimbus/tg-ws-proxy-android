package org.flowseal.tgwsproxy.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Compose-readable "battery saving mode is effective" flag; updated by MainActivity. */
object PowerSave {
    var active by mutableStateOf(false)
}

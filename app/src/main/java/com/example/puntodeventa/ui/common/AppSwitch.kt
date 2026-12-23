package com.example.puntodeventa.ui.common

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** A switch that is also easy to see when it is off, in every color of the app. */
@Composable
fun AppSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val off = MaterialTheme.colorScheme.onSurfaceVariant
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            uncheckedThumbColor = off,
            uncheckedBorderColor = off,
            uncheckedTrackColor = MaterialTheme.colorScheme.surface
        )
    )
}

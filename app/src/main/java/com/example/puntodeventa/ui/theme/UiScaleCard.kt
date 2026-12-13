package com.example.puntodeventa.ui.theme

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.puntodeventa.data.repository.UiScaleRepository
import com.example.puntodeventa.ui.common.IconBadge

/** Makes the whole app bigger or smaller, and puts it back to normal. */
@Composable
internal fun UiScaleCard(percent: Int, onPercentChange: (Int) -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            IconBadge(Icons.Rounded.FormatSize)
            Column(Modifier.weight(1f)) {
                Text("Tamaño de la app", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Hazla más grande o más chica",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (percent != UiScaleRepository.NORMAL) {
                TextButton(onClick = { onPercentChange(UiScaleRepository.NORMAL) }) { Text("Quitar zoom") }
            }
            FilledTonalIconButton(
                onClick = { onPercentChange(percent - UiScaleRepository.STEP) },
                enabled = percent > UiScaleRepository.MIN,
                modifier = Modifier.size(56.dp)
            ) { Icon(Icons.Rounded.Remove, contentDescription = "Más chica") }
            Text(
                "$percent%",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(min = 72.dp)
            )
            FilledTonalIconButton(
                onClick = { onPercentChange(percent + UiScaleRepository.STEP) },
                enabled = percent < UiScaleRepository.MAX,
                modifier = Modifier.size(56.dp)
            ) { Icon(Icons.Rounded.Add, contentDescription = "Más grande") }
        }
    }
}

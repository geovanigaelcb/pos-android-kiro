package com.example.puntodeventa.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.puntodeventa.ui.common.AppDialog
import com.example.puntodeventa.ui.common.DialogHeader
import com.example.puntodeventa.ui.navigation.ProductsIcon

/** Chooses the picture of the Productos button. Saved on each tap. (spec 30, Req 4.1) */
@Composable
fun ProductsIconDialog(chosen: ProductsIcon, onChoose: (ProductsIcon) -> Unit, onDismiss: () -> Unit) {
    AppDialog(onDismiss = onDismiss, wide = 640) {
        DialogHeader(Icons.Rounded.Category, "Icono de Productos", "Elige el que se parezca a lo que vendes", onDismiss)
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f, fill = false)
        ) {
            items(ProductsIcon.entries) { option ->
                val selected = option == chosen
                val colors = MaterialTheme.colorScheme
                Surface(
                    selected = selected,
                    onClick = { onChoose(option) },
                    shape = RoundedCornerShape(16.dp),
                    color = if (selected) colors.primaryContainer else colors.surfaceVariant,
                    contentColor = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                    border = if (selected) BorderStroke(2.dp, colors.primary) else null
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(option.icon, contentDescription = null, modifier = Modifier.size(34.dp))
                        Text(option.label, maxLines = 1)
                    }
                }
            }
        }
    }
}

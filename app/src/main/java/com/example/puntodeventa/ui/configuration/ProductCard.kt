package com.example.puntodeventa.ui.configuration

import com.example.puntodeventa.ui.common.EmojiText
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import com.example.puntodeventa.ui.common.AppSwitch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.puntodeventa.data.model.Product
import androidx.compose.material3.MaterialTheme

@Composable
fun ProductCard(
    product: Product,
    isMenuExpanded: Boolean,
    onToggleActive: (Product) -> Unit,
    onMenuOpen: () -> Unit,
    onMenuDismiss: () -> Unit,
    onEditar: (Product) -> Unit,
    onDuplicar: (Product) -> Unit,
    onEliminar: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EmojiText(product.emoji, fontSize = 40.sp, modifier = Modifier.padding(end = 12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = product.name,
                        color = colors.onSurface,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = formatPrice(product.basePrice),
                        color = colors.primary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                Box {
                    IconButton(onClick = onMenuOpen) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "Opciones de ${product.name}",
                            tint = colors.onSurface
                        )
                    }
                    ProductActionMenu(
                        expanded = isMenuExpanded,
                        onDismiss = onMenuDismiss,
                        onDuplicar = { onDuplicar(product) },
                        onEliminar = { onEliminar(product.id) }
                    )
                }
            }
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                AppSwitch(checked = product.isActive, onCheckedChange = { onToggleActive(product) })
                Text(
                    text = if (product.isActive) "A la venta" else "Oculto",
                    color = if (product.isActive) colors.onSurface else colors.error,
                    fontSize = 14.sp,
                    modifier = Modifier.weight(1f).padding(start = 10.dp)
                )
                FilledTonalButton(onClick = { onEditar(product) }) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("Editar", modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
    }
}

@Composable
private fun ProductActionMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    onDuplicar: () -> Unit,
    onEliminar: () -> Unit
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(text = { Text("Duplicar") }, onClick = { onDuplicar(); onDismiss() })
        DropdownMenuItem(
            text = { Text("Eliminar", color = MaterialTheme.colorScheme.error) },
            onClick = { onEliminar(); onDismiss() }
        )
    }
}

internal fun formatPrice(price: Double): String =
    "$" + "%.2f".format(price)

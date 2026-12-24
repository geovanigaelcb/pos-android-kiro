package com.example.puntodeventa.ui.pos

import com.example.puntodeventa.data.model.Gives
import com.example.puntodeventa.ui.common.EmojiText
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.puntodeventa.data.model.MAX_QUANTITY_SOLD
import com.example.puntodeventa.data.model.RentPer
import com.example.puntodeventa.data.model.quantityLabel
import com.example.puntodeventa.data.model.isSaidExactly
import androidx.compose.ui.unit.sp
import java.util.Locale

internal fun money(value: Double): String =
    if (value % 1.0 == 0.0) String.format(Locale.US, "$%,.0f", value) else String.format(Locale.US, "$%,.2f", value)

/** Everything chosen for this line: options, extras with their price and the note. */
internal fun itemDetails(item: CartItem): String = buildList {
    item.selectedCustomizations.forEach {
        add(if (it.extraPrice > 0) "${it.optionName} +${money(it.extraPrice)}" else it.optionName)
    }
    RentPer.of(item.rentPer)?.let { add("Renta por ${it.text(item.rentTimes)}") }
    item.ownPrice?.let { add("Precio cambiado a ${money(it)}") }
    if (item.extraNotes.isNotBlank()) add("Nota: ${item.extraNotes}")
}.joinToString(" · ")

/** The order being taken, with quantity and edit buttons on every line. */
@Composable
fun CartPanel(
    cartItems: List<CartItem>,
    cartTotal: Double,
    onRemoveItem: (String) -> Unit,
    onEditItem: (CartItem) -> Unit,
    onChangeQuantity: (String, Int) -> Unit,
    onToggleDivider: () -> Unit,
    onCheckout: () -> Unit,
    modifier: Modifier = Modifier,
    discount: Double = 0.0,
    /** Set when it is not charged now but added to an order already made. (spec 30, Req 3) */
    adding: AddingTo? = null,
    gives: Map<String, Gives> = emptyMap()
) {
    val count = cartItems.filterNot { it.isDivider }.sumOf { if (isSaidExactly(it.quantity)) it.quantity else 1.0 }
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .padding(12.dp)
    ) {
        Text(if (adding == null) "Pedido" else "Lo que se agrega", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(8.dp))
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (cartItems.isEmpty()) {
                item {
                    Text(
                        "Toca un producto para agregarlo",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(top = 40.dp)
                    )
                }
            }
            items(cartItems, key = { it.id }) { item ->
                if (item.isDivider) {
                    DividerRow { onRemoveItem(item.id) }
                } else {
                    CartLine(
                        item = item,
                        gives = gives[item.productId],
                        onRemove = { onRemoveItem(item.id) },
                        onEdit = { onEditItem(item) },
                        onChangeQuantity = { onChangeQuantity(item.id, it) }
                    )
                }
            }
        }
        if (cartItems.isNotEmpty() && adding == null) {
            TextButton(onClick = onToggleDivider) {
                Icon(Icons.Rounded.ContentCut, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("Separar pedido (otra persona)")
            }
        }
        if (discount > 0) {
            Text("Descuento: -${money(discount)}", color = PayGreen, fontWeight = FontWeight.Bold)
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("${quantityLabel(count)} producto(s)", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Text(money(cartTotal), fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface)
        }
        Button(
            onClick = onCheckout,
            enabled = count > 0 && adding?.busy != true,
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = PayGreen, contentColor = Color.White),
            modifier = Modifier.fillMaxWidth().height(68.dp)
        ) {
            Icon(if (adding == null) Icons.Rounded.Payments else Icons.Rounded.Add, contentDescription = null)
            Spacer(Modifier.width(10.dp))
            Text("${if (adding == null) "Cobrar" else "Agregar"} ${money(cartTotal)}", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** One product of the order with its buttons; [compact] fits them in the narrow column of the payment screen. */
@Composable
internal fun CartLine(
    item: CartItem,
    onRemove: () -> Unit,
    onEdit: () -> Unit,
    onChangeQuantity: (Int) -> Unit,
    compact: Boolean = false,
    enabled: Boolean = true,
    gives: Gives? = null
) {
    val editButton = @Composable {
        IconButton(onClick = onEdit, enabled = enabled) {
            Icon(Icons.Rounded.Edit, contentDescription = "Editar ${item.productName}", tint = MaterialTheme.colorScheme.primary)
        }
    }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                EmojiText(
                    "${item.emoji} ${item.productName}",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                Text(money(item.totalPrice), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                if (!compact) editButton()
            }
            // (spec 31, Req 1.3)
            if (gives != null) {
                Text(gives.text(item.quantity), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val details = itemDetails(item)
            if (details.isNotEmpty()) {
                Text(details, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f))
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                // 2.036 trips says nothing: the measure above does, and the pencil changes it. (spec 33, Req 2.2)
                if (gives == null || isSaidExactly(item.quantity)) {
                FilledTonalIconButton(onClick = { onChangeQuantity(-1) }, enabled = enabled && canTakeOne(item.quantity)) {
                    Icon(Icons.Rounded.Remove, contentDescription = "Quitar uno")
                }
                Box(Modifier.width(if (compact) 46.dp else 60.dp), contentAlignment = Alignment.Center) {
                    Text(quantityLabel(item.quantity), fontSize = 20.sp, maxLines = 1, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                FilledTonalIconButton(onClick = { onChangeQuantity(1) }, enabled = enabled && item.quantity < MAX_QUANTITY_SOLD) {
                    Icon(Icons.Rounded.Add, contentDescription = "Agregar uno")
                }
                }
                Spacer(Modifier.weight(1f))
                if (compact) {
                    editButton()
                    IconButton(onClick = onRemove, enabled = enabled) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Borrar ${item.productName}",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                } else {
                    TextButton(onClick = onRemove, enabled = enabled, contentPadding = PaddingValues(horizontal = 8.dp)) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Spacer(Modifier.width(4.dp))
                        Text("Borrar", color = MaterialTheme.colorScheme.error, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

@Composable
private fun DividerRow(onRemove: () -> Unit) {
    val color = MaterialTheme.colorScheme.outline
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.weight(1f).height(2.dp)) {
            drawLine(
                color = color,
                start = Offset(0f, size.height / 2),
                end = Offset(size.width, size.height / 2),
                strokeWidth = 2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)
            )
        }
        IconButton(onClick = onRemove) {
            Icon(Icons.Rounded.Close, contentDescription = "Quitar separador")
        }
    }
}

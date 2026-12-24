package com.example.puntodeventa.ui.pos

import com.example.puntodeventa.data.model.Gives
import com.example.puntodeventa.ui.common.EmojiText
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.defaultMinSize
import com.example.puntodeventa.data.model.NOTHING_LEFT
import com.example.puntodeventa.data.model.quantityLabel
import com.example.puntodeventa.data.model.isSaidExactly
import kotlin.math.floor
import androidx.compose.ui.unit.sp
import com.example.puntodeventa.data.model.Product
import java.util.Locale

internal val PayGreen = Color(0xFF2E8B57)

/** Almost gone; readable over the light and the dark cards. */
internal val LowStockColor = Color(0xFFC96A12)

/** Product cards; a badge and a highlighted border show what is already in the order. */
@Composable
fun ProductGrid(
    products: List<Product>,
    onProductTapped: (Product) -> Unit,
    modifier: Modifier = Modifier,
    cartQuantities: Map<String, Double> = emptyMap(),
    stockLeft: Map<String, Double> = emptyMap(),
    lowStock: Set<String> = emptySet(),
    gives: Map<String, Gives> = emptyMap()
) {
    if (products.isEmpty()) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = "No hay productos disponibles",
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                fontSize = 16.sp,
                textAlign = TextAlign.Center
            )
        }
    } else {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 190.dp),
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(products, key = { it.id }) { product ->
                val inCart = cartQuantities[product.id] ?: 0.0
                // Half of one is only something left when half of one can be sold.
                val left = stockLeft[product.id]?.minus(inCart)?.let { if (product.sellsParts) it else floor(it + NOTHING_LEFT) }
                ProductCard(product, inCart, left, product.id in lowStock, gives[product.id]) { onProductTapped(product) }
            }
        }
    }
}

@Composable
private fun ProductCard(product: Product, inCart: Double, left: Double?, low: Boolean, gives: Gives?, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = if (inCart > 0) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth().height(216.dp)
    ) {
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().padding(14.dp)) {
                EmojiText(
                    text = product.emoji,
                    fontSize = 52.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = product.name,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(top = 4.dp)
                )
                // (spec 31, Req 1.3)
                if (gives != null) {
                    Text(
                        gives.text(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                // Only a warning: it can still be sold. (spec 21, Req 2.2, 2.3)
                if (left != null) {
                    Text(
                        text = if (left < NOTHING_LEFT) "Agotado" else if (low) "Casi se acaba: ${quantityLabel(left)}" else "Quedan ${quantityLabel(left)}",
                        color = when {
                            left < NOTHING_LEFT -> MaterialTheme.colorScheme.error
                            low -> LowStockColor
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        fontSize = 13.sp,
                        fontWeight = if (left > 0 && !low) FontWeight.Normal else FontWeight.Bold
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = String.format(Locale.US, "$%.2f", product.basePrice) + (product.rentPer?.let { " / ${it.one}" } ?: ""),
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.weight(1f)
                    )
                    Box(
                        Modifier.size(46.dp).background(MaterialTheme.colorScheme.primary, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Agregar", tint = MaterialTheme.colorScheme.onPrimary)
                    }
                }
            }
            if (inCart > 0) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(10.dp).defaultMinSize(36.dp, 36.dp)
                        .background(PayGreen, CircleShape).padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val said = if (isSaidExactly(inCart)) null else gives?.ticketText(inCart, short = true, pieces = true)
                    Text(said ?: quantityLabel(inCart), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            }
        }
    }
}

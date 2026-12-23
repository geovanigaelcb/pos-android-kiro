package com.example.puntodeventa.ui.pos

import com.example.puntodeventa.data.model.Gives
import com.example.puntodeventa.ui.common.EmojiText
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.puntodeventa.data.model.Category
import com.example.puntodeventa.data.model.MenuItem
import com.example.puntodeventa.data.model.Product

private const val TOP_SELLERS = 12

/** Catalog side of the sales screen: search, big category chips and the product cards. */
@Composable
fun CatalogPanel(
    categories: List<Category>,
    selectedCategory: Category?,
    products: List<Product>,
    allProducts: List<Product>,
    topProductNames: List<String>,
    cartQuantities: Map<String, Double>,
    menuItems: List<MenuItem>,
    selectedMenuId: String?,
    searchQuery: String,
    onCategorySelected: (Category?) -> Unit,
    onProductTapped: (Product) -> Unit,
    onMenuSelected: (String) -> Unit,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    stockLeft: Map<String, Double> = emptyMap(),
    lowStock: Set<String> = emptySet(),
    gives: Map<String, Gives> = emptyMap()
) {
    var showTop by remember { mutableStateOf(false) }
    val top = topProductNames.mapNotNull { name -> allProducts.firstOrNull { it.name == name } }.take(TOP_SELLERS)
    val counts = allProducts.groupingBy { it.categoryId }.eachCount()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (menuItems.size > 1) {
            MenuFilterBar(
                menuItems = menuItems,
                selectedMenuId = selectedMenuId,
                onMenuSelected = { id -> if (id != null) onMenuSelected(id) },
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            )
        }
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onQueryChange,
            placeholder = { Text("Buscar producto…") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onQueryChange("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Borrar búsqueda")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(50),
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedBorderColor = Color.Transparent
            ),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (top.isNotEmpty()) {
                item {
                    CategoryChip("🔥 Más vendidos", showTop) {
                        showTop = true
                        onCategorySelected(null)
                    }
                }
            }
            item {
                CategoryChip("Todo · ${allProducts.size}", !showTop && selectedCategory == null) {
                    showTop = false
                    onCategorySelected(null)
                }
            }
            items(categories.sortedBy { it.name.lowercase() }, key = { it.id }) { category ->
                CategoryChip(
                    "${category.label} · ${counts[category.id] ?: 0}",
                    !showTop && selectedCategory?.id == category.id
                ) {
                    showTop = false
                    onCategorySelected(category)
                }
            }
        }
        ProductGrid(
            products = if (showTop && searchQuery.isBlank()) top else products,
            onProductTapped = onProductTapped,
            cartQuantities = cartQuantities,
            stockLeft = stockLeft,
            lowStock = lowStock,
            gives = gives,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
internal fun CategoryChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        selected = selected,
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.height(52.dp)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 22.dp)) {
            EmojiText(label, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

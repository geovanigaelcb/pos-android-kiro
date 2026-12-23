package com.example.puntodeventa.ui.inventory

import com.example.puntodeventa.ui.common.EmojiText
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.puntodeventa.data.local.SupplyRow
import com.example.puntodeventa.data.model.InventoryDraft
import com.example.puntodeventa.data.model.Pantry
import com.example.puntodeventa.data.model.StockMode
import com.example.puntodeventa.data.model.StockUnit
import com.example.puntodeventa.data.model.compatibleWith
import com.example.puntodeventa.data.model.parseQuantity
import com.example.puntodeventa.data.model.quantityText
import com.example.puntodeventa.data.repository.NewUnit
import com.example.puntodeventa.data.repository.ProductStock
import com.example.puntodeventa.ui.common.AppDialog
import com.example.puntodeventa.ui.common.ConfirmDialog
import com.example.puntodeventa.ui.common.DialogHeader
import com.example.puntodeventa.ui.common.ScreenHeader
import com.example.puntodeventa.ui.pos.CategoryChip
import com.example.puntodeventa.ui.pos.LowStockColor

private enum class Tab(val label: String) { PRODUCTS("Productos"), SUPPLIES("Ingredientes"), UNITS("Medidas") }

private sealed interface Open {
    data object NewSupply : Open
    data object NewUnit : Open
    data class Arrived(val item: Counted) : Open
    data class Count(val item: Counted) : Open
    data class Limits(val row: SupplyRow, val unit: StockUnit) : Open
    data class Rename(val row: SupplyRow) : Open
    data class Users(val supplyId: String, val name: String, val unit: StockUnit) : Open
    data class Delete(val row: SupplyRow) : Open
    data class Forget(val product: ProductStock) : Open
    data class DeleteUnit(val unit: StockUnit) : Open
    data class Setup(val product: ProductStock) : Open
}

/** Something with a stock of its own: an ingredient, or a product counted as it is. */
private data class Counted(val id: String, val name: String, val stock: Double, val unit: StockUnit)

/** Everything that is counted, and the units it is counted in. (spec 21 Req 3, spec 24 Req 1.5) */
@Composable
fun InventoryScreen(viewModel: InventoryViewModel) {
    val rows by viewModel.rows.collectAsStateWithLifecycle()
    val products by viewModel.products.collectAsStateWithLifecycle()
    val pantry by viewModel.pantry.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var tab by rememberSaveable { mutableStateOf(Tab.PRODUCTS) }
    var open by remember { mutableStateOf<Open?>(null) }

    LaunchedEffect(error) {
        error?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            viewModel.clearError()
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ScreenHeader("Inventario", "Lo que compras se suma y lo que vendes se descuenta solo") {
            if (tab != Tab.PRODUCTS) {
                Button(onClick = { open = if (tab == Tab.UNITS) Open.NewUnit else Open.NewSupply }) {
                    Icon(Icons.Rounded.Add, contentDescription = null)
                    Text(if (tab == Tab.UNITS) "Medida nueva" else "Ingrediente nuevo", Modifier.padding(start = 8.dp))
                }
            }
        }
        val allRows = rows ?: return@Column
        val allProducts = products ?: return@Column
        val supplies = allRows.filter { it.productId == null }.sortedBy { if (it.isOut) 0 else if (it.isLow) 1 else 2 }
        val suppliesOut = supplies.count { it.isOut || it.isLow }
        val productsOut = allProducts.count { it.isOut || it.low }
        Row(Modifier.padding(16.dp, 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tab.entries.forEach { option ->
                val out = when (option) {
                    Tab.PRODUCTS -> productsOut
                    Tab.SUPPLIES -> suppliesOut
                    Tab.UNITS -> 0
                }
                CategoryChip(option.label + if (out > 0) " · $out por surtir" else "", tab == option) { tab = option }
            }
        }
        Text(
            when (tab) {
                Tab.PRODUCTS -> "Lo que vendes. Toca «Contar» para que la caja avise cuántos quedan."
                Tab.SUPPLIES -> "Lo que compras para preparar, como carne o bolillos. Varios productos pueden gastar el mismo."
                Tab.UNITS -> "Cómo cuentas las cosas. Si falta una, como cubeta o bulto, créala aquí."
            },
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp)
        )
        val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        // Each tab starts at the top of its own list.
        key(tab) {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(300.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottom + 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                when (tab) {
                    Tab.PRODUCTS -> {
                        val (counted, free) = allProducts.partition { it.inventory.mode != StockMode.NONE }
                        if (allProducts.isEmpty()) title("Todavía no tienes productos. Créalos en Productos.")
                        if (counted.isNotEmpty()) title("Con inventario")
                        items(counted.sortedBy { if (it.isOut) 0 else if (it.low) 1 else 2 }, key = { it.id }) { product ->
                            ProductStockCard(product, allRows.firstOrNull { it.id == product.supplyId }) { open = it }
                        }
                        if (free.isNotEmpty()) title("Sin contar")
                        items(free, key = { it.id }) { product -> FreeProductCard(product) { open = Open.Setup(product) } }
                    }
                    Tab.SUPPLIES -> {
                        if (supplies.isEmpty()) title("Todavía no hay ingredientes. Toca «Ingrediente nuevo» para empezar.")
                        items(supplies, key = { it.id }) { row ->
                            SupplyCard(row, StockUnit.of(row.unit, pantry.units)) { open = it }
                        }
                    }
                    Tab.UNITS -> items(pantry.units.sortedByDescending { it.isCustom }, key = { it.id }) { unit ->
                        UnitCard(unit) { open = Open.DeleteUnit(unit) }
                    }
                }
            }
        }
    }

    val close = { open = null }
    when (val current = open) {
        null -> Unit
        Open.NewSupply -> NewSupplyDialog(pantry.units, viewModel::addUnit, close) { name, unit, stock ->
            close()
            viewModel.create(name, unit, stock) { id -> open = Open.Users(id, name.trim(), unit) }
        }
        Open.NewUnit -> NewUnitDialog(pantry.units, close) { viewModel.addUnit(it); close() }
        is Open.Arrived -> QuantityDialog(
            item = current.item, units = pantry.units, title = "¿Cuánto compraste?", field = "Compré",
            confirm = "Sumar", onDismiss = close, valid = { it > 0 }, result = { current.item.stock + it }
        ) { viewModel.add(current.item.id, it); close() }
        is Open.Count -> QuantityDialog(
            item = current.item, units = pantry.units, title = "¿Cuánto hay en realidad?", field = "Hay",
            confirm = "Guardar", onDismiss = close, valid = { true }, result = { it }
        ) { viewModel.count(current.item.id, it); close() }
        is Open.Limits -> LimitsDialog(current.row, current.unit, close) { min, cost ->
            viewModel.setLimits(current.row.id, min, cost)
            close()
        }
        is Open.Users -> SupplyUsersDialog(
            current.supplyId, current.name, current.unit, pantry.units, products.orEmpty(), close
        ) { viewModel.setUsers(current.supplyId, it); close() }
        is Open.Rename -> RenameDialog(current.row, close) { viewModel.rename(current.row.id, it); close() }
        is Open.Delete -> ConfirmDialog(
            icon = Icons.Rounded.DeleteOutline,
            title = "¿Borrar ${current.row.name}?",
            message = if (current.row.uses == 0) "Se borra para siempre."
            else "Lo usan ${current.row.uses} producto(s). Se seguirán vendiendo, pero ya no lo descontarán.",
            confirmText = "Sí, borrar",
            onConfirm = { viewModel.delete(current.row.id); close() },
            onDismiss = close,
            destructive = true
        )
        // (spec 31, Req 2)
        is Open.Forget -> ConfirmDialog(
            icon = Icons.Rounded.DeleteOutline,
            title = "¿Borrar el inventario de ${current.product.name}?",
            message = if (current.product.inventory.mode == StockMode.RECIPE) "Se borra su receta. El producto se sigue vendiendo y sus ingredientes no se borran."
            else "Se borra lo que hay contado. El producto se sigue vendiendo, pero ya no se descuenta.",
            confirmText = "Sí, borrar",
            onConfirm = { viewModel.saveProduct(current.product.id, InventoryDraft()); close() },
            onDismiss = close,
            destructive = true
        )
        is Open.DeleteUnit -> ConfirmDialog(
            icon = Icons.Rounded.DeleteOutline,
            title = "¿Borrar la medida ${current.unit.label}?",
            message = "Solo se puede si no hay nada contado con ella.",
            confirmText = "Sí, borrar",
            onConfirm = { viewModel.deleteUnit(current.unit.id); close() },
            onDismiss = close,
            destructive = true
        )
        is Open.Setup -> SetupDialog(current.product, pantry, viewModel::addUnit, close) {
            viewModel.saveProduct(current.product.id, it)
            close()
        }
    }
}

private val ProductStock.isOut get() = left != null && left <= 0

private fun LazyGridScope.title(text: String) = item(span = { GridItemSpan(maxLineSpan) }) {
    Text(
        text,
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
    )
}

@Composable
private fun StockCard(
    name: String,
    detail: String,
    amount: String,
    out: Boolean,
    low: Boolean,
    icons: @Composable () -> Unit,
    buttons: @Composable RowScope.() -> Unit
) {
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    EmojiText(name, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        detail,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                icons()
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    amount,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (out) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (out) Text("Agotado", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                else if (low) Text("Casi se acaba", color = LowStockColor, fontWeight = FontWeight.Bold)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), content = buttons)
        }
    }
}

@Composable
private fun RowScope.CountButtons(item: Counted, onOpen: (Open) -> Unit) {
    Button(onClick = { onOpen(Open.Arrived(item)) }, modifier = Modifier.weight(1f)) { Text("Sumar compra") }
    OutlinedButton(onClick = { onOpen(Open.Count(item)) }, modifier = Modifier.weight(1f)) { Text("Corregir") }
}

@Composable
private fun SupplyCard(row: SupplyRow, unit: StockUnit, onOpen: (Open) -> Unit) {
    StockCard(
        name = row.name,
        detail = if (row.uses == 0) "Ningún producto lo usa" else "Lo usan ${row.uses} producto(s)",
        amount = "${quantityText(row.stock)} ${unit.short}",
        out = row.isOut,
        low = row.isLow,
        icons = {
            LimitsButton { onOpen(Open.Limits(row, unit)) }
            IconButton(onClick = { onOpen(Open.Rename(row)) }) {
                Icon(
                    Icons.Rounded.Edit,
                    contentDescription = "Cambiar nombre",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = { onOpen(Open.Delete(row)) }) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Borrar", tint = MaterialTheme.colorScheme.error)
            }
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CountButtons(Counted(row.id, row.name, row.stock, unit), onOpen)
            }
            OutlinedButton(onClick = { onOpen(Open.Users(row.id, row.name, unit)) }, modifier = Modifier.fillMaxWidth()) {
                Text(if (row.uses == 0) "Elegir qué productos lo gastan" else "Ver o cambiar qué productos lo gastan")
            }
        }
    }
}

@Composable
private fun ProductStockCard(product: ProductStock, own: SupplyRow?, onOpen: (Open) -> Unit) {
    val unit = product.inventory.unit
    val setup = { onOpen(Open.Setup(product)) }
    StockCard(
        name = "${product.emoji} ${product.name}".trim(),
        detail = if (own != null) "Por producto" else "Receta: ${product.inventory.summary}",
        amount = if (own != null) "${quantityText(own.stock)} ${unit.short}" else "Alcanza para ${(product.left ?: 0).coerceAtLeast(0)}",
        out = own?.isOut ?: product.isOut,
        low = own?.isLow ?: product.low,
        icons = {
            if (own != null) LimitsButton { onOpen(Open.Limits(own, unit)) }
            if (own != null) IconButton(onClick = setup) {
                Icon(
                    Icons.Rounded.Edit,
                    contentDescription = "Cambiar inventario",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = { onOpen(Open.Forget(product)) }) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Borrar inventario", tint = MaterialTheme.colorScheme.error)
            }
        }
    ) {
        if (own != null) CountButtons(Counted(own.id, product.name, own.stock, unit), onOpen)
        else OutlinedButton(onClick = setup, modifier = Modifier.weight(1f)) { Text("Ver o cambiar receta") }
    }
}

@Composable
private fun FreeProductCard(product: ProductStock, onCount: () -> Unit) {
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
        Row(Modifier.padding(start = 16.dp, end = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            EmojiText(
                "${product.emoji} ${product.name}".trim(),
                Modifier.weight(1f),
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            OutlinedButton(onClick = onCount) { Text("Contar") }
        }
    }
}

@Composable
private fun UnitCard(unit: StockUnit, onDelete: () -> Unit) {
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
        Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(unit.label, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(
                    when {
                        unit.equals != null && unit.isCustom -> "1 ${unit.label} = ${unit.equals}"
                        unit.equals != null -> "1 ${unit.short} = ${unit.equals}"
                        unit.isCustom -> "Tuya · no se convierte"
                        else -> "Viene con la app"
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (unit.isCustom) IconButton(onClick = onDelete) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Borrar medida", tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

/** Counts a product, or gives it a recipe, without leaving the inventory. */
@Composable
private fun SetupDialog(
    product: ProductStock,
    pantry: Pantry,
    onNewUnit: (NewUnit) -> Unit,
    onDismiss: () -> Unit,
    onSave: (InventoryDraft) -> Unit
) {
    var draft by remember { mutableStateOf(product.inventory) }
    AppDialog(onDismiss = onDismiss, wide = 760, dismissOnOutside = false) {
        DialogHeader(
            Icons.Rounded.Inventory2,
            "${product.emoji} ${product.name}".trim(),
            "Elige cómo se descuenta cuando lo vendes",
            onDismiss
        )
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            InventoryEditor(draft, pantry, { draft = it }, onNewUnit)
        }
        draft.error?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        DialogActions("Guardar", draft.error == null, onDismiss) { onSave(draft) }
    }
}

@Composable
private fun QuantityDialog(
    item: Counted,
    units: List<StockUnit>,
    title: String,
    field: String,
    confirm: String,
    onDismiss: () -> Unit,
    valid: (Double) -> Boolean,
    result: (Double) -> Double,
    onConfirm: (Double) -> Unit
) {
    var text by remember { mutableStateOf("") }
    var typedIn by remember { mutableStateOf(item.unit) }
    val amount = parseQuantity(text)?.takeIf(valid)?.let { typedIn.convert(it, item.unit) }
    AppDialog(onDismiss = onDismiss, wide = 520) {
        DialogHeader(Icons.Rounded.Inventory2, title, "${item.name} · ahora: ${quantityText(item.stock)} ${item.unit.short}", onDismiss)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuantityField(field, text, Modifier.weight(1f)) { text = it }
            UnitMenu(typedIn, units.compatibleWith(item.unit)) { typedIn = it }
        }
        if (amount != null) {
            Text(
                "Quedará en ${quantityText(result(amount))} ${item.unit.short}",
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
        }
        DialogActions(confirm, amount != null, onDismiss) { amount?.let(onConfirm) }
    }
}

@Composable
private fun NewSupplyDialog(
    units: List<StockUnit>,
    onNewUnit: (NewUnit) -> Unit,
    onDismiss: () -> Unit,
    onCreate: (String, StockUnit, Double) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf(StockUnit.KILO) }
    var stock by remember { mutableStateOf("") }
    val amount = if (stock.isBlank()) 0.0 else parseQuantity(stock)
    AppDialog(onDismiss = onDismiss, wide = 640, dismissOnOutside = false) {
        DialogHeader(Icons.Rounded.Inventory2, "Ingrediente nuevo", "Algo que compras para preparar lo que vendes", onDismiss)
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(60) },
                label = { Text("Nombre (ej. Carne, Tortilla)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Text("¿Cómo lo cuentas? (después no se puede cambiar)")
            UnitChooser(unit, units, { unit = it }, onNewUnit)
            QuantityField("¿Cuánto hay ahora? (${unit.short})", stock, Modifier.fillMaxWidth()) { stock = it }
        }
        DialogActions("Crear ingrediente", name.isNotBlank() && amount != null, onDismiss) { onCreate(name, unit, amount ?: 0.0) }
    }
}

@Composable
private fun LimitsButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            Icons.Rounded.NotificationsActive,
            contentDescription = "Aviso y costo",
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** When to warn, and what an ingredient costs; what a product costs is in the product. (spec 27, Req 1.1, 3.1) */
@Composable
private fun LimitsDialog(row: SupplyRow, unit: StockUnit, onDismiss: () -> Unit, onSave: (Double?, Double?) -> Unit) {
    var min by remember { mutableStateOf(row.minStock?.let(::quantityText).orEmpty()) }
    var cost by remember { mutableStateOf(row.cost?.let(::quantityText).orEmpty()) }
    val hasCost = row.productId == null
    val valid = (min.isBlank() || parseQuantity(min) != null) && (cost.isBlank() || parseQuantity(cost) != null)
    AppDialog(onDismiss = onDismiss, wide = 560) {
        DialogHeader(
            Icons.Rounded.NotificationsActive, if (hasCost) "Aviso y costo" else "Aviso",
            "${row.name} · hay ${quantityText(row.stock)} ${unit.short}", onDismiss
        )
        QuantityField("Avísame cuando queden (${unit.short})", min, Modifier.fillMaxWidth()) { min = it }
        Hint("Vacío = no avisar. Nunca te impide vender.")
        if (hasCost) {
            QuantityField("¿Cuánto te cuesta 1 ${unit.short}? ($)", cost, Modifier.fillMaxWidth()) { cost = it }
            Hint("Opcional: con esto se calcula tu ganancia en Estadísticas")
        }
        DialogActions("Guardar", valid, onDismiss) {
            onSave(parseQuantity(min), if (hasCost) parseQuantity(cost) else row.cost)
        }
    }
}

@Composable
private fun RenameDialog(row: SupplyRow, onDismiss: () -> Unit, onRename: (String) -> Unit) {
    var name by remember { mutableStateOf(row.name) }
    AppDialog(onDismiss = onDismiss, wide = 480) {
        DialogHeader(Icons.Rounded.Edit, "Cambiar nombre", "Las recetas que lo usan siguen igual", onDismiss)
        OutlinedTextField(name, { name = it.take(60) }, Modifier.fillMaxWidth(), label = { Text("Nombre") }, singleLine = true)
        DialogActions("Guardar", name.isNotBlank(), onDismiss) { onRename(name) }
    }
}

@Composable
internal fun DialogActions(confirm: String, enabled: Boolean, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).height(56.dp)) { Text("Cancelar") }
        Button(onClick = onConfirm, enabled = enabled, modifier = Modifier.weight(2f).height(56.dp)) { Text(confirm) }
    }
}

package com.example.puntodeventa.ui.promotions

import androidx.compose.material.icons.rounded.PriceChange
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import com.example.puntodeventa.ui.common.AppSwitch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.puntodeventa.data.model.PromoKind
import com.example.puntodeventa.data.model.PromoScope
import com.example.puntodeventa.data.model.Promotion
import com.example.puntodeventa.data.model.Service
import com.example.puntodeventa.data.model.parseQuantity
import com.example.puntodeventa.data.model.quantityText
import com.example.puntodeventa.data.repository.PromotionRepository
import com.example.puntodeventa.data.repository.SaleOptionsRepository
import com.example.puntodeventa.ui.common.AppDialog
import com.example.puntodeventa.ui.common.ConfirmDialog
import com.example.puntodeventa.ui.common.DialogHeader
import com.example.puntodeventa.ui.inventory.DialogActions
import com.example.puntodeventa.ui.inventory.QuantityField
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** Something a promotion can be limited to. */
data class PromoTarget(val id: String, val name: String)

private val DAYS = listOf("Lun", "Mar", "Mié", "Jue", "Vie", "Sáb", "Dom")

/** Every promotion, on or off. (spec 26, Req 1.1) */
@Composable
fun PromotionsDialog(
    promotions: PromotionRepository,
    categories: Flow<List<PromoTarget>>,
    products: Flow<List<PromoTarget>>,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val list by promotions.all.collectAsStateWithLifecycle(null)
    val allCategories by categories.collectAsStateWithLifecycle(emptyList())
    val allProducts by products.collectAsStateWithLifecycle(emptyList())
    var editing by remember { mutableStateOf<Promotion?>(null) }
    var deleting by remember { mutableStateOf<Promotion?>(null) }

    AppDialog(onDismiss = onDismiss, wide = 720) {
        DialogHeader(Icons.Rounded.LocalOffer, "Promociones", "Se descuentan solas al cobrar", onDismiss)
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (list?.isEmpty() == true) Text("Todavía no tienes. Por ejemplo: 2x1 en tacos los martes, o 10% en bebidas.")
            list.orEmpty().forEach { promo ->
                val target = when (promo.scope) {
                    PromoScope.ALL -> "en todo"
                    PromoScope.CATEGORY -> "en ${allCategories.firstOrNull { it.id == promo.targetId }?.name ?: "una categoría borrada"}"
                    PromoScope.PRODUCT -> "en ${allProducts.firstOrNull { it.id == promo.targetId }?.name ?: "un producto borrado"}"
                }
                val days = if (promo.days.isEmpty()) "todos los días" else promo.days.sorted().joinToString { DAYS[it - 1] }
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                    Row(Modifier.padding(14.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(promo.name, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            Text("${promo.offer} $target · $days")
                        }
                        IconButton(onClick = { editing = promo }) { Icon(Icons.Rounded.Edit, "Cambiar ${promo.name}") }
                        IconButton(onClick = { deleting = promo }) {
                            Icon(Icons.Rounded.DeleteOutline, "Borrar ${promo.name}", tint = MaterialTheme.colorScheme.error)
                        }
                        AppSwitch(
                            promo.active,
                            { scope.launch { promotions.save(promo.copy(active = it)) } },
                            Modifier.semantics { contentDescription = "${promo.name} encendida" }
                        )
                    }
                }
            }
        }
        Button(
            onClick = { editing = Promotion(UUID.randomUUID().toString(), "", PromoKind.BUNDLE) },
            modifier = Modifier.fillMaxWidth().height(56.dp)
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null)
            Text("Nueva promoción", Modifier.padding(start = 8.dp))
        }
    }
    editing?.let { promo ->
        PromotionEditor(promo, allCategories, allProducts, { editing = null }) {
            scope.launch { promotions.save(it) }
            editing = null
        }
    }
    deleting?.let { promo ->
        ConfirmDialog(
            icon = Icons.Rounded.DeleteOutline,
            title = "¿Borrar ${promo.name}?",
            message = "Las ventas que ya la usaron no cambian. Si solo quieres pausarla, mejor apágala.",
            confirmText = "Sí, borrar",
            onConfirm = {
                scope.launch { promotions.delete(promo.id) }
                deleting = null
            },
            onDismiss = { deleting = null },
            destructive = true
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PromotionEditor(
    start: Promotion,
    categories: List<PromoTarget>,
    products: List<PromoTarget>,
    onDismiss: () -> Unit,
    onSave: (Promotion) -> Unit
) {
    var promo by remember { mutableStateOf(start) }
    var value by remember { mutableStateOf(if (start.value > 0) quantityText(start.value) else "") }
    var buy by remember { mutableStateOf("${start.buy}") }
    var pay by remember { mutableStateOf("${start.pay}") }
    var search by remember { mutableStateOf("") }
    val typed = promo.copy(
        value = parseQuantity(value) ?: 0.0, buy = buy.toIntOrNull() ?: 0, pay = pay.toIntOrNull() ?: 0
    )
    AppDialog(onDismiss = onDismiss, wide = 720, dismissOnOutside = false) {
        DialogHeader(Icons.Rounded.LocalOffer, if (start.name.isEmpty()) "Nueva promoción" else start.name, "Dile cuánto y en qué", onDismiss)
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                promo.name, { promo = promo.copy(name = it.take(30)) }, Modifier.fillMaxWidth(),
                label = { Text("Nombre (sale en el ticket)") }, singleLine = true
            )
            Text("¿Qué descuento es?", fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PromoKind.entries.forEach { FilterChip(promo.kind == it, { promo = promo.copy(kind = it) }, { Text(it.label) }) }
            }
            when (promo.kind) {
                PromoKind.BUNDLE -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        QuantityField("Lleva", buy, Modifier.weight(1f)) { text -> buy = text.filter { it.isDigit() }.take(2) }
                        QuantityField("Paga", pay, Modifier.weight(1f)) { text -> pay = text.filter { it.isDigit() }.take(2) }
                    }
                    Text("Sale gratis el más barato. Los extras se cobran.", style = MaterialTheme.typography.bodySmall)
                }
                PromoKind.PERCENT -> QuantityField("Porcentaje (1 a 100)", value, Modifier.fillMaxWidth()) { value = it }
                PromoKind.AMOUNT -> QuantityField("Pesos menos por pieza", value, Modifier.fillMaxWidth()) { value = it }
            }
            Text("¿En qué?", fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PromoScope.entries.forEach {
                    FilterChip(promo.scope == it, {
                        promo = promo.copy(scope = it, targetId = null)
                        search = ""
                    }, { Text(it.label) })
                }
            }
            if (promo.scope != PromoScope.ALL) {
                val all = if (promo.scope == PromoScope.CATEGORY) categories else products
                if (all.size > 12) OutlinedTextField(
                    search, { search = it.take(40) }, Modifier.fillMaxWidth(), label = { Text("Buscar") }, singleLine = true
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    all.filter { it.id == promo.targetId || it.name.contains(search.trim(), ignoreCase = true) }.take(30).forEach {
                        FilterChip(promo.targetId == it.id, { promo = promo.copy(targetId = it.id) }, { Text(it.name) })
                    }
                }
            }
            Text("¿Qué días? (ninguno marcado = todos)", fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DAYS.forEachIndexed { index, label ->
                    val day = index + 1
                    FilterChip(day in promo.days, {
                        promo = promo.copy(days = if (day in promo.days) promo.days - day else promo.days + day)
                    }, { Text(label) })
                }
            }
        }
        typed.error?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        DialogActions("Guardar promoción", typed.error == null, onDismiss) { onSave(typed) }
    }
}

/** Turns on the question of where the order is eaten. (spec 26, Req 2) */
@Composable
fun ServiceDialog(options: SaleOptionsRepository, onDismiss: () -> Unit) {
    var chosen by remember { mutableStateOf(options.services) }
    AppDialog(onDismiss = onDismiss, wide = 560) {
        DialogHeader(
            Icons.Rounded.Restaurant, "Aquí o para llevar", "Enciende solo las que use tu negocio", onDismiss
        )
        Service.entries.forEach { service ->
            Row(
                Modifier.fillMaxWidth().toggleable(service in chosen, role = Role.Switch) {
                    chosen = Service.entries.filter { other -> if (other == service) it else other in chosen }
                    options.services = chosen
                }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(service.label, Modifier.weight(1f), fontSize = 18.sp)
                AppSwitch(service in chosen, onCheckedChange = null)
            }
        }
        Text(
            if (chosen.isEmpty()) "Todo apagado: al cobrar no se pregunta nada."
            else "Al cobrar se elige, empieza en «${chosen.first().label}» y sale en los dos tickets.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Lets the price be written for one sale. (spec 34, Req 4.1) */
@Composable
fun PriceChangeDialog(options: SaleOptionsRepository, onDismiss: () -> Unit) {
    var on by remember { mutableStateOf(options.changesPrice) }
    AppDialog(onDismiss = onDismiss, wide = 560) {
        DialogHeader(Icons.Rounded.PriceChange, "Cambiar el precio al vender", "Para dar otro precio sin tocar el producto", onDismiss)
        Row(
            Modifier.fillMaxWidth().toggleable(on, role = Role.Switch) {
                on = it
                options.changesPrice = it
            }.padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Se puede cambiar", Modifier.weight(1f), fontSize = 18.sp)
            AppSwitch(on, onCheckedChange = null)
        }
        Text(
            if (on) "Al tocar un producto en Vender sale «Cambiar el precio». Pide la contraseña si la pides para hacer descuentos."
            else "Apagado: siempre se cobra el precio del producto.",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

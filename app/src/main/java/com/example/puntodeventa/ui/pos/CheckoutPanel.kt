package com.example.puntodeventa.ui.pos

import com.example.puntodeventa.data.model.Gives
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material.icons.rounded.Person
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import com.example.puntodeventa.ui.common.AppDialog
import com.example.puntodeventa.ui.common.DialogHeader
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.puntodeventa.data.model.ManualDiscount
import com.example.puntodeventa.data.model.OrderPrice
import com.example.puntodeventa.data.model.PaymentMethod
import com.example.puntodeventa.data.model.PrintOptions
import com.example.puntodeventa.data.model.Service
import com.example.puntodeventa.data.model.cents
import com.example.puntodeventa.ui.debts.DiscountDialog
import androidx.compose.material3.TextButton
import kotlin.math.abs

private val BILL_COLORS = mapOf(
    20 to Color(0xFF2F7FC1), 50 to Color(0xFF8E3F99), 100 to Color(0xFFC63B32),
    200 to Color(0xFF2E8B57), 500 to Color(0xFF2457A6), 1000 to Color(0xFF66676F)
)

private fun coinColor(value: Int) = if (value == 10) Color(0xFFD4AF5A) else Color(0xFFB9BAC2)

/** Payment screen: tap the bills and coins received and see what is missing or the change. */
@Composable
fun CheckoutPanel(
    checkoutState: CheckoutState,
    cartItems: List<CartItem>,
    cartTotal: Double,
    isCompletarEnabled: Boolean,
    buttonText: String,
    onCustomerNameChange: (String) -> Unit,
    onPaymentStatusSelected: (PaymentStatus) -> Unit,
    onPaymentMethodSelected: (PaymentMethod) -> Unit,
    onDenominationPressed: (Int) -> Unit,
    onDenominationRemoved: (Int) -> Unit,
    onExactCash: () -> Unit,
    onAmountTyped: (Double) -> Unit,
    onClearCashReceived: () -> Unit,
    onConfirm: () -> Unit,
    onBack: () -> Unit,
    onRemoveItem: (String) -> Unit,
    onEditItem: (CartItem) -> Unit,
    onChangeQuantity: (String, Int) -> Unit,
    modifier: Modifier = Modifier,
    price: OrderPrice = OrderPrice(),
    services: List<Service> = emptyList(),
    onServiceSelected: (Service) -> Unit = {},
    onSplit: (Map<PaymentMethod, Double>) -> Unit = {},
    onDiscount: (ManualDiscount?) -> Unit = {},
    onSkipPromotion: (String) -> Unit = {},
    /** Runs the action, after the password if discounts need it. */
    requestDiscount: (() -> Unit) -> Unit = { it() },
    gives: Map<String, Gives> = emptyMap(),
    printing: PrintOptions = PrintOptions(),
    onConfirmWithoutTicket: () -> Unit = {}
) {
    var splitting by remember { mutableStateOf(false) }
    var discounting by remember { mutableStateOf(false) }
    if (splitting) {
        SplitDialog(cartTotal, checkoutState.split, { splitting = false }) {
            onSplit(it)
            splitting = false
        }
    }
    if (discounting) {
        val beforeDiscount = cents(cartTotal + price.manual)
        DiscountDialog(beforeDiscount, checkoutState.discount != null, { discounting = false }) {
            onDiscount(it)
            discounting = false
        }
    }
    val isSplit = checkoutState.split.isNotEmpty()
    val isCash = checkoutState.paymentMethod == PaymentMethod.CASH
    val paysNow = checkoutState.paymentStatus == PaymentStatus.PAGADO
    var typing by remember { mutableStateOf(false) }
    if (typing) {
        AmountDialog(
            total = cartTotal,
            onAccept = {
                typing = false
                onAmountTyped(it)
            },
            onDismiss = { typing = false }
        )
    }
    FitWidth(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Regresar al catálogo")
                }
                Text("Cobrar pedido", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
            }
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                OrderSummary(
                    cartItems = cartItems,
                    cartTotal = cartTotal,
                    enabled = !checkoutState.isPrinting,
                    onRemoveItem = onRemoveItem,
                    onEditItem = onEditItem,
                    onChangeQuantity = onChangeQuantity,
                    onAddMore = onBack,
                    price = price,
                    onDiscount = { requestDiscount { discounting = true } },
                    onRemoveDiscount = { onDiscount(null) },
                    onSkipPromotion = onSkipPromotion,
                    gives = gives,
                    modifier = Modifier.width(300.dp)
                )

                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // At the top so the on-screen keyboard never covers it.
                    OutlinedTextField(
                        value = checkoutState.customerName,
                        onValueChange = { onCustomerNameChange(it.take(40)) },
                        label = { Text(if (cartItems.any { it.rentPer != null }) "¿Quién lo renta? Escribe su nombre" else "Nombre del cliente (opcional)") },
                        leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = MaterialTheme.colorScheme.onBackground,
                            unfocusedTextColor = MaterialTheme.colorScheme.onBackground,
                            focusedLabelColor = MaterialTheme.colorScheme.onBackground,
                            unfocusedLabelColor = MaterialTheme.colorScheme.onBackground,
                            focusedLeadingIconColor = MaterialTheme.colorScheme.onBackground,
                            unfocusedLeadingIconColor = MaterialTheme.colorScheme.onBackground
                        ),
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Words,
                            imeAction = ImeAction.Done
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    // (spec 26, Req 2)
                    if (services.isNotEmpty()) {
                        val service = checkoutState.service?.takeIf { it in services } ?: services.first()
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            services.forEach { CategoryChip(it.label, it == service) { onServiceSelected(it) } }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PaymentMethod.entries.forEach { method ->
                            MethodButton(method, if (isSplit) method in checkoutState.split else method == checkoutState.paymentMethod, Modifier.weight(1f)) {
                                onPaymentMethodSelected(method)
                            }
                        }
                    }
                    if (isSplit) {
                        SplitSummary(
                            cartTotal, checkoutState.split, checkoutState.customerName.isNotBlank(),
                            onChange = { splitting = true }, onRemove = { onSplit(emptyMap()) }
                        )
                    } else OutlinedButton(
                        onClick = { splitting = true },
                        colors = onScreenColor(),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) { Text("Dividir el pago o dejar un abono", fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                    if (isSplit) Unit else if (isCash && paysNow) {
                        Text("Toca lo que te den", color = MaterialTheme.colorScheme.onBackground)
                        BILLS.chunked(3).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                row.forEach { value ->
                                    Bill(value, checkoutState.denominationCounts[value] ?: 0, Modifier.weight(1f)) {
                                        onDenominationPressed(value)
                                    }
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            COINS.reversed().forEach { value ->
                                Coin(value, checkoutState.denominationCounts[value] ?: 0) { onDenominationPressed(value) }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = onExactCash, colors = onScreenColor(), contentPadding = PaddingValues(horizontal = 8.dp), modifier = Modifier.weight(1f).height(52.dp)) {
                                Text("Exacto ${money(cartTotal)}", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(onClick = onClearCashReceived, colors = onScreenColor(), contentPadding = PaddingValues(horizontal = 8.dp), modifier = Modifier.weight(1f).height(52.dp)) {
                                Text("Borrar y volver a contar", fontSize = 16.sp)
                            }
                        }
                        OutlinedButton(onClick = { typing = true }, colors = onScreenColor(), modifier = Modifier.fillMaxWidth().height(52.dp)) {
                            Icon(Icons.Rounded.Keyboard, contentDescription = null)
                            Spacer(Modifier.width(10.dp))
                            Text("Escribir la cantidad que te dio", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Text(
                            if (paysNow) "Cobra ${money(cartTotal)} con ${checkoutState.paymentMethod.displayName.lowercase()}"
                            else "El pedido queda sin cobrar",
                            fontSize = 22.sp,
                            textAlign = TextAlign.Center,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 60.dp)
                        )
                    }
                }

                Column(Modifier.width(320.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column(
                        Modifier.weight(1f).verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (isCash && paysNow && !isSplit) {
                            CashStatus(cartTotal, checkoutState.cashReceived) {
                                ReceivedPieces(checkoutState.denominationCounts, onRemove = onDenominationRemoved)
                            }
                        }
                    }
                    if (!isSplit) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PaymentStatus.entries.forEach { status ->
                            FilterChip(
                                selected = status == checkoutState.paymentStatus,
                                onClick = { onPaymentStatusSelected(status) },
                                label = {
                                    Text(
                                        status.displayText,
                                        fontSize = 13.sp,
                                        color = if (status == checkoutState.paymentStatus) Color.Unspecified
                                        else MaterialTheme.colorScheme.onBackground
                                    )
                                }
                            )
                        }
                    }
                    val action = if (!paysNow && !isSplit) "Guardar" else "Cobrar"
                    // (spec 28, Req 1.2)
                    if (printing.asks) {
                        FilledTonalButton(
                            onClick = onConfirmWithoutTicket,
                            enabled = isCompletarEnabled && !checkoutState.isPrinting,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth().height(56.dp)
                        ) { Text("$action sin ticket", fontSize = 17.sp, fontWeight = FontWeight.Bold) }
                    }
                    Button(
                        onClick = onConfirm,
                        enabled = isCompletarEnabled && !checkoutState.isPrinting,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = PayGreen, contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth().height(72.dp)
                    ) {
                        if (checkoutState.isPrinting) {
                            CircularProgressIndicator(Modifier.size(24.dp), color = Color.White)
                        } else {
                            Icon(if (printing.prints) Icons.Rounded.Print else Icons.Rounded.Check, contentDescription = null)
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            when {
                                checkoutState.isPrinting -> if (printing.prints) "Imprimiendo…" else "Guardando…"
                                !printing.prints -> action
                                buttonText == "Reintentar" -> "Reintentar impresión"
                                else -> "$action e imprimir"
                            },
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

/** Narrower than this, the amounts on the bills no longer fit in one line. */
private val MIN_CHECKOUT_WIDTH = 1110.dp

/** Draws [content] smaller when the app is so big that the payment screen would not fit. */
@Composable
private fun FitWidth(modifier: Modifier, content: @Composable () -> Unit) {
    BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        val scale = (maxWidth / MIN_CHECKOUT_WIDTH).coerceAtMost(1f)
        CompositionLocalProvider(LocalDensity provides Density(density.density * scale, density.fontScale), content = content)
    }
}

/** Typing what was handed over, with the change shown while writing. */
@Composable
private fun AmountDialog(total: Double, onAccept: (Double) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val amount = typedAmount(text)
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }

    AppDialog(onDismiss = onDismiss, wide = 460) {
        DialogHeader(
            icon = Icons.Rounded.Keyboard,
            title = "¿Cuánto te dio?",
            subtitle = "Total a cobrar: ${money(total)}",
            onClose = onDismiss
        )
        OutlinedTextField(
            value = text,
            onValueChange = { if (it.length <= 9) text = it },
            prefix = { Text("$ ") },
            textStyle = TextStyle(fontSize = 32.sp, fontWeight = FontWeight.Bold),
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { amount?.let(onAccept) }),
            modifier = Modifier.fillMaxWidth().focusRequester(focus)
        )
        if (amount != null) {
            val difference = Math.round((amount - total) * 100) / 100.0
            Text(
                when {
                    difference < 0 -> "Le faltan ${money(-difference)}"
                    difference > 0 -> "Cambio ${money(difference)}"
                    else -> "Pago exacto"
                },
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Button(
            onClick = { amount?.let(onAccept) },
            enabled = amount != null,
            modifier = Modifier.fillMaxWidth().height(56.dp)
        ) { Text("Usar esta cantidad", fontSize = 17.sp) }
    }
}

/** What is being charged, still editable: the customer often changes something at the last moment. */
@Composable
private fun OrderSummary(
    cartItems: List<CartItem>,
    cartTotal: Double,
    enabled: Boolean,
    onRemoveItem: (String) -> Unit,
    onEditItem: (CartItem) -> Unit,
    onChangeQuantity: (String, Int) -> Unit,
    onAddMore: () -> Unit,
    price: OrderPrice,
    onDiscount: () -> Unit,
    onRemoveDiscount: () -> Unit,
    onSkipPromotion: (String) -> Unit,
    gives: Map<String, Gives>,
    modifier: Modifier
) {
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, modifier = modifier.fillMaxSize()) {
        Column(Modifier.padding(14.dp)) {
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(cartItems.filterNot { it.isDivider }, key = { it.id }) { item ->
                    CartLine(
                        item = item,
                        gives = gives[item.productId],
                        onRemove = { onRemoveItem(item.id) },
                        onEdit = { onEditItem(item) },
                        onChangeQuantity = { onChangeQuantity(item.id, it) },
                        compact = true,
                        enabled = enabled
                    )
                }
            }
            OutlinedButton(
                onClick = onAddMore,
                enabled = enabled,
                contentPadding = PaddingValues(horizontal = 8.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Agregar otro producto", maxLines = 1)
            }
            // (spec 26, Req 1.4)
            price.promos.forEach { promo ->
                DiscountRow(promo.promotion.name, promo.total, enabled) { onSkipPromotion(promo.promotion.id) }
            }
            if (price.manual > 0) DiscountRow("Descuento", price.manual, enabled, onRemoveDiscount)
            TextButton(onClick = onDiscount, enabled = enabled, modifier = Modifier.fillMaxWidth()) { Text("Hacer un descuento") }
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Total", fontSize = 18.sp, modifier = Modifier.weight(1f))
                Text(money(cartTotal), fontSize = 38.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
    }
}

@Composable
private fun DiscountRow(name: String, amount: Double, enabled: Boolean, onRemove: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f), fontSize = 14.sp, color = PayGreen, fontWeight = FontWeight.SemiBold)
        Text("-${money(amount)}", color = PayGreen, fontWeight = FontWeight.Bold)
        IconButton(onClick = onRemove, enabled = enabled) { Icon(Icons.Rounded.Close, contentDescription = "Quitar $name") }
    }
}

@Composable
private fun MethodButton(method: PaymentMethod, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val icon = when (method) {
        PaymentMethod.CASH -> Icons.Rounded.Payments
        PaymentMethod.CARD -> Icons.Rounded.CreditCard
        PaymentMethod.TRANSFER -> Icons.Rounded.AccountBalance
    }
    Surface(
        selected = selected,
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
        border = if (selected) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = modifier.height(88.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(34.dp))
            Text(method.displayName, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** A banknote: coloured paper with an inner frame, a round seal and its value. */
@Composable
internal fun Bill(value: Int, count: Int, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(8.dp), color = BILL_COLORS.getValue(value), modifier = modifier.height(86.dp)) {
        Box(Modifier.padding(5.dp).border(1.dp, Color.White.copy(alpha = 0.6f), RoundedCornerShape(5.dp))) {
            Box(
                Modifier.align(Alignment.CenterEnd).padding(end = 10.dp).size(48.dp)
                    .background(Color.White.copy(alpha = 0.22f), CircleShape)
            )
            Column(Modifier.align(Alignment.CenterStart).padding(start = 10.dp)) {
                Text("$$value", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Black)
                Text("PESOS", color = Color.White.copy(alpha = 0.85f), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
            if (count > 0) CountBadge(count, Modifier.align(Alignment.TopEnd))
        }
    }
}

@Composable
internal fun Coin(value: Int, count: Int, onClick: () -> Unit) {
    Box {
        Surface(onClick = onClick, shape = CircleShape, color = coinColor(value), modifier = Modifier.size(82.dp)) {
            Box(
                Modifier.padding(8.dp).border(2.dp, Color.White.copy(alpha = 0.7f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text("$$value", color = Color(0xFF2B2B2B), fontSize = 22.sp, fontWeight = FontWeight.Black)
            }
        }
        if (count > 0) CountBadge(count, Modifier.align(Alignment.TopEnd))
    }
}

@Composable
private fun CountBadge(count: Int, modifier: Modifier) {
    Box(modifier.size(30.dp).background(Color.White, CircleShape), contentAlignment = Alignment.Center) {
        Text("×$count", color = Color.Black, fontSize = 13.sp, fontWeight = FontWeight.Black)
    }
}

/** These buttons sit on the screen color, where the usual gray letters can hardly be read. */
@Composable
private fun onScreenColor() = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onBackground)

@Composable
private fun CashStatus(total: Double, received: Double, receivedDetail: @Composable () -> Unit) {
    val difference = Math.round((received - total) * 100) / 100.0
    val (title, color) = when {
        difference < 0 -> "Le faltan" to Color(0xFFA6521B)
        difference > 0 -> "Cambio" to PayGreen
        else -> "Pago exacto" to PayGreen
    }
    Text("Recibido", color = MaterialTheme.colorScheme.onBackground)
    Text(money(received), fontSize = 40.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
    receivedDetail()
    Surface(shape = RoundedCornerShape(20.dp), color = color, contentColor = Color.White, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
            Text(money(abs(difference)), fontSize = 56.sp, fontWeight = FontWeight.ExtraBold)
        }
    }
    if (difference > 0) ChangePicture(difference)
}

/** What the customer handed over, piece by piece; tapping one takes only that one back. */
@Composable
internal fun ReceivedPieces(counts: Map<Int, Int>, ink: Color = MaterialTheme.colorScheme.onBackground, onRemove: (Int) -> Unit) {
    val pieces = receivedPieces(counts)
    if (pieces.isEmpty()) return
    Text(
        "Te dio (toca uno para quitarlo)",
        fontSize = 13.sp,
        color = ink
    )
    pieces.chunked(3).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            row.forEach { value ->
                val isBill = value in BILLS
                val shape = if (isBill) RoundedCornerShape(6.dp) else CircleShape
                Box(
                    Modifier
                        .size(width = if (isBill) 96.dp else 52.dp, height = if (isBill) 48.dp else 52.dp)
                        .clip(shape)
                        .background(if (isBill) BILL_COLORS.getValue(value) else coinColor(value))
                        .clickable(onClickLabel = "Quitar $$value") { onRemove(value) },
                    contentAlignment = Alignment.Center
                ) {
                    val pieceInk = if (isBill) Color.White else Color(0xFF2B2B2B)
                    Text("$$value", color = pieceInk, fontWeight = FontWeight.Black, fontSize = if (isBill) 19.sp else 14.sp)
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Quitar $$value",
                        tint = pieceInk.copy(alpha = 0.8f),
                        modifier = Modifier.align(if (isBill) Alignment.TopEnd else Alignment.TopCenter).padding(2.dp)
                            .size(if (isBill) 16.dp else 11.dp)
                    )
                }
            }
        }
    }
}

/** The bills and coins to hand back, each one drawn on its own. */
@Composable
internal fun ChangePicture(change: Double) {
    val pieces = changePieces(change).flatMap { (value, count) -> List(count) { value } }
    pieces.chunked(3).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            row.forEach { value ->
                val isBill = value in BILLS
                Box(
                    Modifier
                        .size(width = if (isBill) 92.dp else 50.dp, height = 50.dp)
                        .background(
                            if (isBill) BILL_COLORS.getValue(value) else coinColor(value),
                            if (isBill) RoundedCornerShape(6.dp) else CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "$$value",
                        color = if (isBill) Color.White else Color(0xFF2B2B2B),
                        fontWeight = FontWeight.Black,
                        fontSize = if (isBill) 18.sp else 13.sp
                    )
                }
            }
        }
    }
}

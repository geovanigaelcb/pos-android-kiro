package com.example.puntodeventa.ui.pos

import com.example.puntodeventa.data.repository.notesFor
import androidx.activity.compose.BackHandler
import androidx.compose.ui.platform.LocalContext
import com.example.puntodeventa.data.repository.QuickNotesRepository
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import com.example.puntodeventa.ui.common.AppDialog
import com.example.puntodeventa.ui.common.DialogHeader
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.puntodeventa.data.local.CustomizationGroupDao
import com.example.puntodeventa.data.local.CustomizationGroupEntity
import com.example.puntodeventa.data.local.CustomizationOptionDao
import com.example.puntodeventa.data.local.CustomizationOptionEntity
import com.example.puntodeventa.data.model.MenuItem
import com.example.puntodeventa.data.model.Product

/**
 * Main POS screen composable containing the two-panel layout:
 * CatalogPanel (70% width) + CartPanel (30% width).
 *
 * This composable is placed as a sibling NEXT to the AppNavRail in the parent Row
 * (in MainActivity), so it does NOT include its own navigation rail.
 *
 * Modal state for the product detail dialog is managed locally. When a product
 * is tapped, customization groups and options are loaded from the provided DAOs
 * via a LaunchedEffect, and the ProductModal is displayed.
 *
 * Satisfies Requirements: 1.1, 2.1, 2.2, 2.3, 2.4, 2.6, 3.1, 6.5, 6.6
 */
@Composable
fun PosScreen(
    viewModel: PosViewModel,
    customizationGroupDao: CustomizationGroupDao,
    customizationOptionDao: CustomizationOptionDao,
    menuItems: List<MenuItem> = emptyList(),
    topProductNames: List<String> = emptyList(),
    onMenuChange: (String) -> Unit = {},
    requestDiscount: (() -> Unit) -> Unit = { it() },
    modifier: Modifier = Modifier,
    adding: AddingTo? = null
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val editingCartItem by viewModel.editingCartItem.collectAsStateWithLifecycle()

    // ── Local modal state ─────────────────────────────────────────────────────
    var selectedProduct by remember { mutableStateOf<Product?>(null) }
    var customizationGroups by remember { mutableStateOf<List<CustomizationGroupEntity>>(emptyList()) }
    var customizationOptions by remember { mutableStateOf<Map<String, List<CustomizationOptionEntity>>>(emptyMap()) }

    // ── Edit mode: resolve the product for the editing cart item ──────────────
    val allProducts by viewModel.allProducts.collectAsStateWithLifecycle()
    val completedOrder by viewModel.completedOrder.collectAsStateWithLifecycle()
    val printProblem by viewModel.printProblem.collectAsStateWithLifecycle()
    val stockLeft by viewModel.stockLeft.collectAsStateWithLifecycle()
    val gives by viewModel.gives.collectAsStateWithLifecycle()
    val units by viewModel.units.collectAsStateWithLifecycle()
    val lowStock by viewModel.lowStock.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val quickNotesRepository = remember { QuickNotesRepository(context) }
    val allQuickNotes by quickNotesRepository.notes.collectAsStateWithLifecycle(emptyList())
    val editingProduct = remember(editingCartItem, allProducts) {
        val item = editingCartItem
        if (item != null) {
            allProducts.find { it.id == item.productId } ?: viewModel.knownProduct(item.productId)
        } else null
    }
    var editLoadedFor by remember { mutableStateOf<String?>(null) }
    var editCustomizationGroups by remember { mutableStateOf<List<CustomizationGroupEntity>>(emptyList()) }
    var editCustomizationOptions by remember { mutableStateOf<Map<String, List<CustomizationOptionEntity>>>(emptyMap()) }

    // ── Load customization data when editing a cart item ──────────────────────
    LaunchedEffect(editingProduct) {
        val product = editingProduct
        if (product != null) {
            val groups = customizationGroupDao.getGroupsByProductOnce(product.id)
            val optionsMap = groups.associate { group ->
                group.id to customizationOptionDao.getOptionsByGroupOnce(group.id)
            }
            editCustomizationGroups = groups
            editCustomizationOptions = optionsMap
            editLoadedFor = product.id
        } else {
            editLoadedFor = null
            editCustomizationGroups = emptyList()
            editCustomizationOptions = emptyMap()
        }
    }

    // ── Load customization data when a product is selected ────────────────────
    LaunchedEffect(selectedProduct) {
        val product = selectedProduct
        if (product != null) {
            val groups = customizationGroupDao.getGroupsByProductOnce(product.id)
            val optionsMap = groups.associate { group ->
                group.id to customizationOptionDao.getOptionsByGroupOnce(group.id)
            }
            customizationGroups = groups
            customizationOptions = optionsMap
        } else {
            customizationGroups = emptyList()
            customizationOptions = emptyMap()
        }
    }

    // ── Snackbar for error display ────────────────────────────────────────────
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.error) {
        val errorMessage = uiState.error
        if (errorMessage != null) {
            snackbarHostState.showSnackbar(errorMessage)
            viewModel.clearError()
        }
    }

    // Back undoes one step; while a sale is printing it does nothing.
    BackHandler(enabled = completedOrder != null || uiState.isCheckoutVisible) {
        if (completedOrder != null) viewModel.dismissCompletedOrder() else viewModel.hideCheckout()
    }

    BackHandler(enabled = adding != null) { adding?.onClose?.invoke() }

    // (spec 28, Req 2.2)
    printProblem?.let { problem ->
        AppDialog(onDismiss = viewModel::dismissPrintProblem, wide = 520, dismissOnOutside = false) {
            DialogHeader(Icons.Rounded.Print, "No salió el ticket", problem.replaceFirstChar { it.uppercase() }, viewModel::dismissPrintProblem)
            Text("La venta todavía no se guarda. ¿Qué hacemos?")
            Button({ viewModel.confirmPayment() }, Modifier.fillMaxWidth()) { Text("Intentar otra vez") }
            OutlinedButton({ viewModel.confirmPayment(withTicket = false) }, Modifier.fillMaxWidth()) { Text("Seguir sin ticket") }
        }
    }

    // ── Layout ────────────────────────────────────────────────────────────────
    Scaffold(
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(snackbarData = data)
            }
        },
        modifier = modifier
    ) { innerPadding ->
        val order = completedOrder
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when {
                order != null -> OrderDoneScreen(
                    order = order,
                    onReprint = viewModel::reprintCompletedOrder,
                    onNewOrder = viewModel::dismissCompletedOrder
                )
                uiState.isCheckoutVisible -> CheckoutPanel(
                    checkoutState = uiState.checkoutState,
                    cartItems = uiState.cartItems,
                    cartTotal = uiState.cartTotal,
                    isCompletarEnabled = viewModel.isCompletarOrdenEnabled(),
                    buttonText = uiState.confirmButtonText,
                    onCustomerNameChange = viewModel::updateCustomerName,
                    onPaymentStatusSelected = viewModel::selectPaymentStatus,
                    onPaymentMethodSelected = viewModel::selectPaymentMethod,
                    onDenominationPressed = viewModel::addDenomination,
                    onDenominationRemoved = viewModel::removeDenomination,
                    onExactCash = {
                        viewModel.clearCashReceived()
                        viewModel.addCustomAmount(uiState.cartTotal.toString())
                    },
                    onAmountTyped = {
                        viewModel.clearCashReceived()
                        viewModel.addCustomAmount(it.toString())
                    },
                    onClearCashReceived = viewModel::clearCashReceived,
                    onConfirm = { viewModel.confirmPayment() },
                    printing = viewModel.printOptions,
                    onConfirmWithoutTicket = { viewModel.confirmPayment(withTicket = false) },
                    onBack = viewModel::hideCheckout,
                    onRemoveItem = viewModel::removeFromCart,
                    onEditItem = viewModel::editLine,
                    onChangeQuantity = viewModel::changeQuantity,
                    price = uiState.price,
                    services = viewModel.services,
                    onServiceSelected = viewModel::selectService,
                    onSplit = viewModel::setSplit,
                    onDiscount = viewModel::setDiscount,
                    onSkipPromotion = viewModel::skipPromotion,
                    requestDiscount = requestDiscount,
                    gives = gives
                )
                else -> Column(Modifier.fillMaxSize()) {
                    adding?.let { AddingHeader(it) }
                    Row(Modifier.weight(1f)) {
                    CatalogPanel(
                        categories = uiState.categories,
                        selectedCategory = uiState.selectedCategory,
                        products = uiState.products,
                        allProducts = allProducts,
                        topProductNames = topProductNames,
                        stockLeft = stockLeft,
                        lowStock = lowStock,
                        gives = gives,
                        cartQuantities = uiState.cartItems.filterNot { it.isDivider }
                            .groupBy { it.productId }
                            .mapValues { entry -> entry.value.sumOf { it.quantity } },
                        menuItems = menuItems,
                        selectedMenuId = uiState.selectedMenuId,
                        searchQuery = uiState.searchQuery,
                        onCategorySelected = viewModel::selectCategory,
                        onProductTapped = { selectedProduct = it },
                        onMenuSelected = onMenuChange,
                        onQueryChange = viewModel::updateSearchQuery,
                        modifier = Modifier.weight(0.68f)
                    )
                    CartPanel(
                        cartItems = uiState.cartItems,
                        cartTotal = uiState.cartTotal,
                        onRemoveItem = viewModel::removeFromCart,
                        onEditItem = viewModel::editLine,
                        onChangeQuantity = viewModel::changeQuantity,
                        onToggleDivider = viewModel::toggleDivider,
                        onCheckout = {
                            if (adding == null) viewModel.showCheckout() else adding.onDone(uiState.cartItems)
                        },
                        discount = uiState.price.discount,
                        adding = adding,
                        gives = gives,
                        modifier = Modifier.weight(0.32f)
                    )
                    }
                }
            }
        }
    }
    if (selectedProduct != null) {
        ProductModal(
            quickNotes = notesFor(allQuickNotes, selectedProduct!!.categoryId, selectedProduct!!.id),
            product = selectedProduct!!,
            gives = gives[selectedProduct!!.id],
            units = units,
            askPrice = requestDiscount.takeIf { viewModel.changesPrice },
            customizationGroups = customizationGroups,
            customizationOptions = customizationOptions,
            onAddToCart = { cartItem ->
                // A second tap can arrive before the window closes.
                if (selectedProduct != null) viewModel.addToCart(cartItem)
                selectedProduct = null
            },
            onDismiss = { selectedProduct = null }
        )
    }

    // ── Product Modal (edit mode) ─────────────────────────────────────────────
    // Only once its options are loaded: updating before that would drop the chosen ones.
    if (editingCartItem != null && editingProduct != null && editLoadedFor == editingProduct.id) {
        ProductModal(
            quickNotes = notesFor(allQuickNotes, editingProduct.categoryId, editingProduct.id),
            product = editingProduct!!,
            gives = gives[editingProduct.id],
            units = units,
            askPrice = requestDiscount.takeIf { viewModel.changesPrice },
            customizationGroups = editCustomizationGroups,
            customizationOptions = editCustomizationOptions,
            onAddToCart = { updatedItem ->
                viewModel.updateCartItem(updatedItem)
            },
            onDismiss = {
                // Cancel editing: reset editingCartItem without modifying the cart
                viewModel.cancelEditing()
            },
            editingCartItem = editingCartItem
        )
    }
}

package com.example.puntodeventa.ui.pos

import com.example.puntodeventa.data.model.Gives
import com.example.puntodeventa.data.model.StockUnit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.puntodeventa.data.local.OrderEntity
import com.example.puntodeventa.data.local.OrderItemCustomizationEntity
import com.example.puntodeventa.data.local.OrderItemEntity
import com.example.puntodeventa.data.model.Category
import com.example.puntodeventa.data.model.PaymentMethod
import com.example.puntodeventa.data.model.Product
import com.example.puntodeventa.data.model.ManualDiscount
import com.example.puntodeventa.data.model.OrderPrice
import com.example.puntodeventa.data.model.PriceLine
import com.example.puntodeventa.data.model.Promotion
import com.example.puntodeventa.data.model.IfPrinterFails
import com.example.puntodeventa.data.model.PrintOptions
import com.example.puntodeventa.data.model.PrinterConfig
import com.example.puntodeventa.data.model.Service
import com.example.puntodeventa.data.model.TicketResult
import com.example.puntodeventa.data.model.priceOf
import com.example.puntodeventa.data.model.settle
import com.example.puntodeventa.data.repository.SaleOptionsRepository
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import com.example.puntodeventa.data.printer.EscPosPrinterLan
import com.example.puntodeventa.data.model.TicketStyle
import com.example.puntodeventa.data.repository.CartDraftRepository
import com.example.puntodeventa.data.repository.CategoryRepository
import com.example.puntodeventa.data.repository.InventoryRepository
import com.example.puntodeventa.data.repository.OrderRepository
import com.example.puntodeventa.data.repository.PrinterPreferencesRepository
import com.example.puntodeventa.data.repository.ProductRepository
import com.example.puntodeventa.data.repository.TicketNumberRepository
import com.example.puntodeventa.data.repository.TicketStyleRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/** What the confirmation screen shows after a sale. */
data class CompletedOrder(
    val folio: String,
    val total: Double,
    val change: Double,
    val paid: Boolean,
    val clientTicketText: String,
    /** What is left to pay after a part payment. */
    val owed: Double = 0.0,
    val ticket: TicketResult = TicketResult.PRINTED
)

data class PosUiState(
    val categories: List<Category> = emptyList(),
    val selectedCategory: Category? = null,   // null = "TODO" tab
    val selectedMenuId: String? = null,        // null = no menu filter
    val products: List<Product> = emptyList(),
    val cartItems: List<CartItem> = emptyList(),
    val cartTotal: Double = 0.0,
    val isLoading: Boolean = true,
    val error: String? = null,
    val isModalOpen: Boolean = false,
    val selectedProduct: Product? = null,
    val isCheckoutVisible: Boolean = false,
    val checkoutState: CheckoutState = CheckoutState(),
    val isConfirmationModalVisible: Boolean = false,
    val confirmButtonText: String = "Confirmar Pago",
    val searchQuery: String = "",
    val isSearchVisible: Boolean = false,
    /** The order with its promotions and discounts; [cartTotal] is already its total. (spec 26) */
    val price: OrderPrice = OrderPrice()
)

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class PosViewModel(
    private val categoryRepository: CategoryRepository,
    private val productRepository: ProductRepository,
    private val orderRepository: OrderRepository,
    private val menuId: String,
    private val printerPreferencesRepository: PrinterPreferencesRepository? = null,
    private val ticketNumbers: TicketNumberRepository? = null,
    private val cartDraft: CartDraftRepository? = null,
    private val ticketStyles: TicketStyleRepository? = null,
    inventory: InventoryRepository? = null,
    promotions: Flow<List<Promotion>>? = null,
    private val saleOptions: SaleOptionsRepository? = null
) : ViewModel() {

    // ── Internal mutable state ────────────────────────────────────────────────

    private val _selectedMenu = MutableStateFlow<String?>(null)
    private val _selectedCategory = MutableStateFlow<Category?>(null)
    // Starts with the order left unfinished if the app was closed in the middle of it.
    private val _cartItems = MutableStateFlow(cartDraft?.load().orEmpty())
    private val _isLoading = MutableStateFlow(true)
    private val _promotions = MutableStateFlow<List<Promotion>>(emptyList())
    private val _error = MutableStateFlow<String?>(null)
    private val _isModalOpen = MutableStateFlow(false)
    private val _selectedProduct = MutableStateFlow<Product?>(null)
    private val _checkoutState = MutableStateFlow(CheckoutState())
    private val _isCheckoutVisible = MutableStateFlow(false)
    private val _isConfirmationModalVisible = MutableStateFlow(false)
    private val _confirmButtonText = MutableStateFlow("Confirmar Pago")
    private val _editingCartItem = MutableStateFlow<CartItem?>(null)
    val editingCartItem: StateFlow<CartItem?> = _editingCartItem
    // Tracks successful destinations during manual retries so already printed tickets are not duplicated.
    private val printedPrinterIds = mutableSetOf<String>()
    // What those tickets say: if the order or the payment changes, they have to be printed again.
    private var printedContent: Triple<List<CartItem>, CheckoutState, OrderPrice>? = null

    // ── Search state ──────────────────────────────────────────────────────────
    private val _searchQuery = MutableStateFlow("")
    private val _isSearchVisible = MutableStateFlow(false)

    // ── Reactive pipeline ─────────────────────────────────────────────────────

    // Step 1 — Share categories Flow (single DB subscription). It follows the chosen menu, so the
    // same ViewModel, and therefore the same order, serves every menu.
    private val categoriesFlow = _selectedMenu
        .map { it ?: menuId }
        .distinctUntilChanged()
        .flatMapLatest { categoryRepository.getCategoriesByMenu(it) }
        .shareIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            replay = 1
        )

    init {
        // Auto-select "TODO" tab (null) on init. Mark loading as false once
        // categories are first emitted.
        categoriesFlow
            .onEach { cats ->
                _isLoading.value = false
                // The chosen category may have been deleted or replaced by an import.
                val chosen = _selectedCategory.value
                if (chosen != null && cats.none { it.id == chosen.id }) _selectedCategory.value = null
            }
            .launchIn(viewModelScope)
        if (cartDraft != null) _cartItems.drop(1).onEach(cartDraft::save).launchIn(viewModelScope)
        promotions?.onEach { _promotions.value = it }?.launchIn(viewModelScope)
    }

    // Step 2 — flatMapLatest: when selectedCategory or selectedMenu changes, load products.
    // _selectedMenu non-null → only categories whose associatedMenuId matches.
    // _selectedCategory null (TODO tab) → load ALL products from visible categories.
    // _selectedCategory specific → load products for that category only (if it passes menu filter).
    // Then apply debounced search filter by name (case-insensitive).
    private val debouncedSearchQuery = _searchQuery.debounce(300)

    private val productsFlow = combine(
        combine(_selectedCategory, _selectedMenu) { category, selectedMenu ->
            Pair(category, selectedMenu)
        }.flatMapLatest { (category, selectedMenu) ->
            if (category != null) {
                // Specific category selected — check if it passes the menu filter
                if (selectedMenu != null && category.associatedMenuId != selectedMenu) {
                    // Category doesn't belong to the selected menu → empty
                    flowOf(emptyList())
                } else {
                    productRepository.getActiveProductsByCategory(category.id)
                        .map { products -> products.sortedBy { it.name.lowercase() } }
                }
            } else {
                // "TODO" tab (null category) — all products from filtered categories
                categoriesFlow.flatMapLatest { cats ->
                    val filteredCats = if (selectedMenu != null) {
                        cats.filter { it.associatedMenuId == selectedMenu }
                    } else {
                        cats
                    }
                    if (filteredCats.isEmpty()) {
                        flowOf(emptyList())
                    } else {
                        val productFlows = filteredCats.map { cat ->
                            productRepository.getActiveProductsByCategory(cat.id)
                        }
                        combine(productFlows) { arrays ->
                            arrays.toList().flatten().sortedBy { it.name.lowercase() }
                        }
                    }
                }
            }
        },
        debouncedSearchQuery
    ) { products, query ->
        if (query.isBlank()) {
            products
        } else {
            products.filter { it.name.contains(query, ignoreCase = true) }
        }
    }

    private val knownProducts = mutableMapOf<String, Product>()

    /** A product already shown, even when its menu is no longer the one on screen. */
    fun knownProduct(id: String): Product? = knownProducts[id]

    /** Every active product of the menu, for category counts, best sellers and editing a line. */
    val allProducts: StateFlow<List<Product>> = categoriesFlow
        .flatMapLatest { cats ->
            if (cats.isEmpty()) flowOf(emptyList())
            else combine(cats.map { productRepository.getActiveProductsByCategory(it.id) }) { lists ->
                lists.toList().flatten()
            }
        }
        .onEach { list -> list.forEach { knownProducts[it.id] = it } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Units left of each product that has an inventory, without counting this order. (spec 21, Req 2.2) */
    val stockLeft: StateFlow<Map<String, Double>> = (inventory?.left() ?: flowOf(emptyMap()))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** What one of each product is. (spec 31, Req 1.3) */
    val gives: StateFlow<Map<String, Gives>> = (inventory?.gives() ?: flowOf(emptyMap()))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** To write how much is sold in any unit, the user's own included. (spec 33, Req 1.2) */
    val units: StateFlow<List<StockUnit>> = (inventory?.units() ?: flowOf(StockUnit.entries))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StockUnit.entries)

    private val _completedOrder = MutableStateFlow<CompletedOrder?>(null)
    val completedOrder: StateFlow<CompletedOrder?> = _completedOrder

    fun dismissCompletedOrder() {
        _completedOrder.value = null
    }

    private fun ticketStyle() = ticketStyles?.load() ?: TicketStyle()

    private var isReprinting = false

    /** Prints what did not come out of the last sale, without repeating what did. (spec 28, Req 2.3) */
    private var printPending: (suspend () -> Unit)? = null

    /** (spec 34, Req 4.1) */
    val changesPrice: Boolean get() = saleOptions?.changesPrice ?: false

    val printOptions: PrintOptions get() = saleOptions?.printing ?: PrintOptions()

    private val _printProblem = MutableStateFlow<String?>(null)
    /** Why the ticket did not come out, while the cashier decides what to do. (spec 28, Req 2.2) */
    val printProblem: StateFlow<String?> = _printProblem

    fun dismissPrintProblem() { _printProblem.value = null }

    private fun activePrinters(): List<PrinterConfig> =
        printerPreferencesRepository?.getPrinters().orEmpty().filter { it.isActive }

    fun reprintCompletedOrder() {
        val order = _completedOrder.value ?: return
        if (isReprinting) return
        isReprinting = true
        viewModelScope.launch {
            try {
                val pending = printPending
                if (order.ticket == TicketResult.FAILED && pending != null) {
                    pending()
                } else {
                    activePrinters().ifEmpty { error(NO_PRINTERS) }.forEach {
                        EscPosPrinterLan.printTicket(it.ipAddress, order.clientTicketText, it.port, it.paperSize, it.autoCut, ticketStyle().client)
                    }
                }
                if (_completedOrder.value == order) _completedOrder.value = order.copy(ticket = TicketResult.PRINTED)
            } catch (e: Exception) {
                _error.value = "Error de impresión: ${e.message}"
            } finally {
                isReprinting = false
            }
        }
    }

    private val isSelling: Boolean get() = _checkoutState.value.isPrinting

    /** Changes the quantity of one line and recalculates its total. */
    fun changeQuantity(cartItemId: String, delta: Int) {
        if (isSelling) return
        _cartItems.value = _cartItems.value.map { item ->
            if (item.id != cartItemId || item.isDivider) return@map item
            val quantity = clampQuantity(item.quantity, delta)
            item.copy(
                quantity = quantity,
                totalPrice = calculateItemTotal(item.basePrice, item.selectedCustomizations.map { it.extraPrice }, quantity)
            )
        }
    }

    /** Today's promotions and the discount typed by the cashier, over this order. (spec 26, Req 1) */
    private fun priceNow(
        items: List<CartItem> = _cartItems.value,
        state: CheckoutState = _checkoutState.value,
        promotions: List<Promotion> = _promotions.value
    ): OrderPrice {
        val today = LocalDate.now().dayOfWeek.value
        return priceOf(
            items.filterNot { it.isDivider }.map {
                val category = it.categoryId ?: knownProducts[it.productId]?.categoryId
                PriceLine(it.id, it.productId, category, it.basePrice, it.quantity, it.totalPrice)
            },
            promotions.filter { it.appliesOn(today) && it.id !in state.skippedPromos },
            state.discount
        )
    }

    // Step 3 — Derive the price from cart items (excluding dividers)
    private val priceFlow = combine(_cartItems, _checkoutState, _promotions, ::priceNow)

    /** Units almost gone, by product. (spec 27, Req 1.2) */
    val lowStock: StateFlow<Set<String>> = (inventory?.low() ?: flowOf(emptySet()))
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    /** Empty when the business does not ask where the order is eaten. (spec 26, Req 2.1) */
    val services: List<Service> get() = saleOptions?.services.orEmpty()

    private fun serviceOf(state: CheckoutState): Service? =
        services.let { list -> state.service?.takeIf { it in list } ?: list.firstOrNull() }

    // Step 4 — Combine all streams into a single PosUiState.
    // Uses nested typed combines (max 5 flows each) to avoid the vararg
    // combine(Array<Any?>) overload which can silently drop emissions.
    private data class CatalogSlice(
        val categories: List<Category>,
        val selectedCategory: Category?,
        val selectedMenuId: String?,
        val products: List<Product>,
        val cartItems: List<CartItem>,
        val price: OrderPrice
    )

    private data class UiSlice(
        val isLoading: Boolean,
        val error: String?,
        val isModalOpen: Boolean,
        val selectedProduct: Product?,
        val isCheckoutVisible: Boolean,
        val searchQuery: String,
        val isSearchVisible: Boolean
    )

    private data class CheckoutSlice(
        val checkoutState: CheckoutState,
        val isConfirmationModalVisible: Boolean,
        val confirmButtonText: String
    )

    private val catalogSlice = combine(
        categoriesFlow,
        _selectedCategory,
        productsFlow,
        _cartItems,
        priceFlow
    ) { categories, selectedCategory, products, cartItems, price ->
        CatalogSlice(categories, selectedCategory, null, products, cartItems, price)
    }.let { baseSlice ->
        combine(baseSlice, _selectedMenu) { base, selectedMenuId ->
            base.copy(selectedMenuId = selectedMenuId)
        }
    }

    private val uiSlice = combine(
        _isLoading,
        _error,
        _isModalOpen,
        _selectedProduct,
        _isCheckoutVisible
    ) { isLoading, error, isModalOpen, selectedProduct, isCheckoutVisible ->
        UiSlice(isLoading, error, isModalOpen, selectedProduct, isCheckoutVisible,
            searchQuery = "", isSearchVisible = false)
    }.let { baseSlice ->
        combine(baseSlice, _searchQuery, _isSearchVisible) { base, searchQuery, isSearchVisible ->
            base.copy(searchQuery = searchQuery, isSearchVisible = isSearchVisible)
        }
    }

    private val checkoutSlice = combine(
        _checkoutState,
        _isConfirmationModalVisible,
        _confirmButtonText
    ) { checkoutState, isConfirmationModalVisible, confirmButtonText ->
        CheckoutSlice(checkoutState, isConfirmationModalVisible, confirmButtonText)
    }

    val uiState: StateFlow<PosUiState> = combine(
        catalogSlice,
        uiSlice,
        checkoutSlice
    ) { catalog, ui, checkout ->
        PosUiState(
            categories = catalog.categories,
            selectedCategory = catalog.selectedCategory,
            selectedMenuId = catalog.selectedMenuId,
            products = catalog.products,
            cartItems = catalog.cartItems,
            cartTotal = catalog.price.total,
            price = catalog.price,
            isLoading = ui.isLoading,
            error = ui.error,
            isModalOpen = ui.isModalOpen,
            selectedProduct = ui.selectedProduct,
            isCheckoutVisible = ui.isCheckoutVisible,
            checkoutState = checkout.checkoutState,
            isConfirmationModalVisible = checkout.isConfirmationModalVisible,
            confirmButtonText = checkout.confirmButtonText,
            searchQuery = ui.searchQuery,
            isSearchVisible = ui.isSearchVisible
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = PosUiState(isLoading = true)
    )

    // ── Public write functions ────────────────────────────────────────────────

    /** Selects a category tab. Pass null for the "TODO" (all products) tab.
     *  Clears search query and hides search field when a category is selected (Req 2.6). */
    fun selectCategory(category: Category?) {
        _selectedCategory.value = category
        // Req 2.6: When a category tab is selected, clear search and hide search field
        _searchQuery.value = ""
        _isSearchVisible.value = false
    }

    /**
     * Selects a menu filter. Pass null to deselect (show all products).
     * When a menu filter is applied and the currently selected category doesn't belong
     * to that menu, auto-resets _selectedCategory to null (Req 1.6).
     */
    fun selectMenu(menuId: String?) {
        _selectedMenu.value = menuId
        // Req 1.6: If menu filter is applied and current category doesn't belong, reset category
        val currentCategory = _selectedCategory.value
        if (menuId != null && currentCategory != null && currentCategory.associatedMenuId != menuId) {
            _selectedCategory.value = null
        }
    }

    /** Toggles the search field visibility. Clears query when hiding (Req 2.1, 2.3). */
    fun toggleSearch() {
        val wasVisible = _isSearchVisible.value
        _isSearchVisible.value = !wasVisible
        // Clear query when hiding the search field
        if (wasVisible) {
            _searchQuery.value = ""
        }
    }

    /** Updates the search query, limited to 100 characters (Req 2.2). */
    fun updateSearchQuery(query: String) {
        _searchQuery.value = query.take(100)
    }

    /** Clears the search query (Req 2.5). */
    fun clearSearch() {
        _searchQuery.value = ""
    }

    /** Adds a cart item to the in-memory cart. Always creates a new line item. */
    fun addToCart(cartItem: CartItem) {
        if (isSelling) return
        _cartItems.value = _cartItems.value + cartItem
    }

    /** Removes a cart item from the in-memory cart by its id. */
    fun removeFromCart(cartItemId: String) {
        if (isSelling) return
        // A separator only makes sense after a product and never twice in a row.
        val updated = _cartItems.value.filter { it.id != cartItemId }
            .fold(emptyList<CartItem>()) { kept, item ->
                if (item.isDivider && (kept.isEmpty() || kept.last().isDivider)) kept else kept + item
            }
        _cartItems.value = updated
        // Nothing left to charge: the name and the money belonged to that order.
        if (updated.isEmpty()) {
            _isCheckoutVisible.value = false
            _checkoutState.value = CheckoutState()
        }
    }

    /** Opens a line for editing, or says why it cannot be opened. */
    fun editLine(item: CartItem) {
        if (allProducts.value.any { it.id == item.productId } || item.productId in knownProducts) startEditingItem(item.id)
        else _error.value = "Para editarlo, abre el menú de ese producto"
    }

    /**
     * Finds the CartItem by ID in the current cart and sets it as the editing item.
     * If no item with the given ID exists, this is a no-op (editingCartItem stays null).
     */
    fun startEditingItem(cartItemId: String) {
        val item = _cartItems.value.find { it.id == cartItemId }
        if (item != null) {
            _editingCartItem.value = item
        }
    }

    /**
     * Cancels the current editing operation without modifying the cart.
     * Simply resets _editingCartItem to null so the modal closes.
     * (Req 5.4)
     */
    fun cancelEditing() {
        _editingCartItem.value = null
    }

    /**
     * Replaces an existing cart item in-place by matching the provided CartItem's id.
     * Preserves list order — the updated item stays at the same index.
     * If no item with the given id exists, the cart is left unchanged (no-op).
     * After a successful update, resets _editingCartItem to null.
     * Cart total is recalculated automatically via cartTotalFlow.
     */
    fun updateCartItem(cartItem: CartItem) {
        if (isSelling) return
        val currentItems = _cartItems.value
        val index = currentItems.indexOfFirst { it.id == cartItem.id }
        if (index >= 0) {
            _cartItems.value = currentItems.toMutableList().apply {
                set(index, cartItem)
            }
        }
        _editingCartItem.value = null
    }

    /**
     * Appends a divider item to the cart. The divider acts as a visual separator
     * and is excluded from all total calculations and order persistence.
     */
    fun addDivider() {
        if (isSelling) return
        val dividerItem = CartItem(
            id = UUID.randomUUID().toString(),
            productId = "",
            productName = "--- DIVISOR ---",
            emoji = "",
            basePrice = 0.00,
            quantity = 1.0,
            selectedCustomizations = emptyList(),
            extraNotes = "",
            totalPrice = 0.00,
            isDivider = true
        )
        _cartItems.value = _cartItems.value + dividerItem
    }

    /**
     * Smart scissors toggle logic (Req 2.1–2.6):
     * - If editing a divider → remove that specific divider by id, clear editing state
     * - If cart is empty → no-op
     * - If last item is a divider → remove it (toggle off)
     * - Otherwise → append a new divider
     */
    fun toggleDivider() {
        if (isSelling) return
        val editing = _editingCartItem.value
        if (editing != null && editing.isDivider) {
            _cartItems.value = _cartItems.value.filter { it.id != editing.id }
            _editingCartItem.value = null
            return
        }
        val items = _cartItems.value
        if (items.isEmpty()) return
        if (items.last().isDivider) {
            _cartItems.value = items.dropLast(1)
            return
        }
        _cartItems.value = items + CartItem(
            id = UUID.randomUUID().toString(),
            productId = "",
            productName = "--- DIVISOR ---",
            emoji = "",
            basePrice = 0.0,
            quantity = 1.0,
            selectedCustomizations = emptyList(),
            extraNotes = "",
            totalPrice = 0.0,
            isDivider = true
        )
    }

    /** Shows the checkout panel, only if the cart is non-empty. Keeps the name and money of an order already started. */
    fun showCheckout() {
        if (isSelling) return
        if (_cartItems.value.isNotEmpty()) {
            _isCheckoutVisible.value = true
        }
    }

    /** Hides the checkout panel, returning to catalog. Does NOT modify cart. */
    fun hideCheckout() {
        if (isSelling) return
        _isCheckoutVisible.value = false
    }

    /** Updates the customer name, truncating to 40 chars. Allows internal spaces. */
    fun updateCustomerName(name: String) {
        if (isSelling) return
        _checkoutState.value = _checkoutState.value.copy(
            customerName = name.take(40)
        )
    }

    /** Selects the payment status. Exactly one is always active. */
    fun selectPaymentStatus(status: PaymentStatus) {
        if (isSelling) return
        _checkoutState.value = _checkoutState.value.copy(paymentStatus = status, split = emptyMap())
    }

    /** Selects the tender type. Exactly one is always active; defaults to cash. (Req 14.3) */
    fun selectPaymentMethod(method: PaymentMethod) {
        if (isSelling) return
        _checkoutState.value = _checkoutState.value.copy(paymentMethod = method, split = emptyMap())
    }

    /** Pays with several methods, or only a part; empty goes back to a normal payment. (spec 25, Req 1.1) */
    fun setSplit(parts: Map<PaymentMethod, Double>) {
        if (isSelling) return
        _checkoutState.value = _checkoutState.value.copy(split = parts.filterValues { it > 0 }, paymentStatus = PaymentStatus.PAGADO)
    }

    fun selectService(service: Service) {
        if (isSelling) return
        _checkoutState.value = _checkoutState.value.copy(service = service)
    }

    fun setDiscount(discount: ManualDiscount?) {
        if (isSelling) return
        _checkoutState.value = _checkoutState.value.copy(discount = discount)
    }

    /** This order goes without that promotion. (spec 26, Req 1.4) */
    fun skipPromotion(id: String) {
        if (isSelling) return
        _checkoutState.value = _checkoutState.value.let { it.copy(skippedPromos = it.skippedPromos + id) }
    }

    /** Adds a denomination to cash received. Ignores if it would exceed $999,999.99.
     *  Recalculates cashReceived as sum of (denomination × count) + custom amounts. */
    fun addDenomination(value: Int) {
        if (isSelling) return
        val current = _checkoutState.value
        val newCounts = current.denominationCounts.toMutableMap()
        newCounts[value] = (newCounts[value] ?: 0) + 1
        val newTotal = newCounts.entries.sumOf { (denom, count) -> denom.toLong() * count }.toDouble() +
            current.customAmounts.sum()
        if (newTotal > 999_999.99) return // ignore press if would exceed max
        _checkoutState.value = current.copy(
            denominationCounts = newCounts,
            cashReceived = newTotal
        )
    }

    /** Takes back one bill or coin of [value], for when it was tapped by mistake. */
    fun removeDenomination(value: Int) {
        if (isSelling) return
        val current = _checkoutState.value
        val count = current.denominationCounts[value] ?: return
        _checkoutState.value = current.copy(
            denominationCounts = if (count > 1) current.denominationCounts + (value to count - 1)
                else current.denominationCounts - value,
            cashReceived = toCents(current.cashReceived - value).coerceAtLeast(0.0)
        )
    }

    /**
     * Parses the input amount and adds it to cashReceived.
     * Ignores if null, zero, or negative. Guards against exceeding $999,999.99.
     * Clears the input by design (UI layer should clear the text field on success).
     */
    fun addCustomAmount(amount: String) {
        if (isSelling) return
        val parsed = amount.toDoubleOrNull()?.takeIf { it.isFinite() }?.let(::toCents) ?: return
        if (parsed <= 0.0) return
        val current = _checkoutState.value
        val newTotal = toCents(current.cashReceived + parsed)
        if (newTotal > 999_999.99) return // ignore if would exceed max
        _checkoutState.value = current.copy(
            cashReceived = newTotal,
            customAmounts = current.customAmounts + parsed
        )
    }

    private fun toCents(value: Double): Double =
        BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).toDouble()

    /** Clears all denomination counts, custom amounts, and resets cash received to zero. */
    fun clearCashReceived() {
        if (isSelling) return
        _checkoutState.value = _checkoutState.value.copy(
            denominationCounts = emptyMap(),
            customAmounts = emptyList(),
            cashReceived = 0.0
        )
    }

    /** Returns whether the "Completar Orden" button should be enabled.
     *  Disabled when:
     *  - payment status is PAGADO, the tender is cash, and cash received < cart total
     *
     *  Card and transfer payments settle outside the drawer, so the denomination keypad is not part
     *  of their validation. (Req 14.4)
     */
    fun isCompletarOrdenEnabled(): Boolean {
        val state = _checkoutState.value
        val cartTotal = priceNow().total
        // Someone has to bring it back. (spec 34, Req 3.3)
        if (state.customerName.isBlank() && _cartItems.value.any { it.rentPer != null }) return false
        if (state.split.isNotEmpty()) {
            // Whoever owes needs a name, or nobody could be charged later. (spec 25, Req 1.2)
            val settled = settle(cartTotal, state.split)
            return settled.valid && (settled.owed == 0.0 || state.customerName.isNotBlank())
        }
        val requiresCash = state.paymentStatus == PaymentStatus.PAGADO &&
            state.paymentMethod == PaymentMethod.CASH
        if (requiresCash && state.cashReceived < cartTotal) return false
        return true
    }

    /** Shows the confirmation modal. Called when "Completar Orden" is pressed. */
    fun showConfirmationModal() {
        _isConfirmationModalVisible.value = true
    }

    /** Dismisses the confirmation modal. Called when "Cancelar" is pressed in the modal. */
    fun dismissConfirmationModal() {
        _isConfirmationModalVisible.value = false
    }

    /**
     * Initiates the payment confirmation flow:
     * 1. Guards against empty cart (Req 8.8)
     * 2. Disables buttons and changes text to "Imprimiendo Ticket"
     * 3. Validates printer IP
     * 4. Generates formatted tickets via TicketFormatter
     * 5. Attempts to print client ticket (max 3 attempts)
     * 6. On print success, persists order with ticket texts in a single transaction
     * 7. On persistence success, resets POS state for next customer
     * 8. On persistence failure, retains state and shows error
     */
    fun confirmPayment(withTicket: Boolean = true) {
        // Guard: one sale at a time, with at least one product and enough money (Req 8.8)
        if (isSelling || _cartItems.value.all { it.isDivider } || !isCompletarOrdenEnabled()) return

        // Step 1: Set printing state before anything can suspend, so a second tap finds it.
        _checkoutState.value = _checkoutState.value.copy(isPrinting = true)
        _confirmButtonText.value = "Imprimiendo Ticket"
        _printProblem.value = null

        viewModelScope.launch {
            try {
                // Once the ticket is on its way the sale is finished even if the screen goes away.
                withContext(NonCancellable) { printAndSave(withTicket) }
            } catch (e: Exception) {
                _checkoutState.value = _checkoutState.value.copy(isPrinting = false)
                _confirmButtonText.value = "Confirmar Pago"
                _error.value = "No se pudo completar la venta: ${e.message}"
            }
        }
    }

    private suspend fun printAndSave(withTicket: Boolean) {
        val options = printOptions
        val prints = withTicket && options.prints
        // Step 2: Resolve the active printer destinations for this attempt.
        val activePrinters = if (prints) activePrinters() else emptyList()

        // Step 3: Unless the sale may go without a ticket, there has to be a printer.
        if (prints && activePrinters.isEmpty() && options.ifFails != IfPrinterFails.SKIP) {
            if (options.ifFails == IfPrinterFails.ASK) _printProblem.value = NO_PRINTERS else _error.value = NO_PRINTERS
            _checkoutState.value = _checkoutState.value.copy(isPrinting = false)
            _confirmButtonText.value = "Confirmar Pago"
            return
        }

        // Step 4: Generate ticket data
        val orderId = UUID.randomUUID().toString()
        val timestamp = System.currentTimeMillis()
        val dateFormat = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault())
        val dateTime = dateFormat.format(Date(timestamp))

        // Generate sequential folio for printed tickets
        val orderCount = orderRepository.getOrderCount()
        val folio = (ticketNumbers?.next(orderCount) ?: (orderCount + 1)).toString().padStart(3, '0')

        val checkoutState = _checkoutState.value
        val cartItems = _cartItems.value
        val price = priceNow()
        val service = serviceOf(checkoutState)
        val content = Triple(cartItems, checkoutState.copy(printAttempts = 0, isPrinting = false), price)
        if (content != printedContent) {
            printedPrinterIds.clear()
            printedContent = content
        }
        val totalAmount = price.total
        val split = checkoutState.split.takeIf { it.isNotEmpty() }?.let { settle(totalAmount, it) }
        val status = when {
            split == null -> checkoutState.paymentStatus
            split.owed > 0 -> PaymentStatus.PAGA_DESPUES
            else -> PaymentStatus.PAGADO
        }
        val ticketMoney = TicketMoney(price.discount, price.note, split?.payments.orEmpty(), split?.owed ?: 0.0)

        val givesNow = gives.value
        val ticketLineItems = cartItems.map { item ->
            TicketLineItem(
                quantity = item.quantity,
                productName = item.productName,
                lineTotal = item.totalPrice,
                customizations = item.selectedCustomizations.map { it.optionName },
                extraNotes = item.notesAt(timestamp),
                isDivider = item.isDivider,
                gives = givesNow[item.productId]
            )
        }

        // Cash/change only make sense for a cash tender; a card or transfer sale prints neither.
        val isCashSale = split == null && checkoutState.paymentStatus == PaymentStatus.PAGADO &&
            checkoutState.paymentMethod == PaymentMethod.CASH

        val change = if (isCashSale && checkoutState.cashReceived > 0) {
            BigDecimal(checkoutState.cashReceived)
                .subtract(BigDecimal(totalAmount))
                .setScale(2, RoundingMode.HALF_UP)
                .coerceAtLeast(BigDecimal.ZERO)
                .toDouble()
        } else split?.change ?: 0.0

        val style = ticketStyle()
        val clientTicketText = TicketFormatter.formatClientTicket(
            ticketId = folio,
            dateTime = dateTime,
            customerName = checkoutState.customerName,
            paymentStatus = status.displayText,
            items = ticketLineItems,
            totalAmount = totalAmount,
            cashReceived = if (isCashSale) checkoutState.cashReceived else 0.0,
            change = change,
            design = style.client,
            service = service,
            money = ticketMoney
        )

        val internalTicketText = TicketFormatter.formatInternalTicket(
            ticketId = folio,
            dateTime = dateTime,
            customerName = checkoutState.customerName,
            paymentStatus = status.displayText,
            items = ticketLineItems,
            design = style.kitchen,
            service = service
        )

        // Generate segmented internal ticket for double-height printing
        val segments = TicketFormatter.formatInternalTicketSegmented(
            ticketId = folio,
            dateTime = dateTime,
            customerName = checkoutState.customerName,
            paymentStatus = status.displayText,
            items = ticketLineItems,
            design = style.kitchen,
            service = service
        )

        // Step 5: Send the complete order only to active destinations. A retry skips
        // printers that already succeeded, avoiding duplicate tickets after partial failure.
        suspend fun send(printer: PrinterConfig, quick: Boolean) = EscPosPrinterLan.printOrder(
            printer = printer,
            clientTicketText = clientTicketText,
            internalHeader = segments.header,
            internalItems = segments.items,
            internalFooter = segments.footer,
            style = style,
            client = options.client,
            kitchen = options.kitchen,
            quick = quick
        )

        val skips = options.ifFails == IfPrinterFails.SKIP
        var problem: Exception? = null
        for (printer in activePrinters.filterNot { it.id in printedPrinterIds }) {
            try {
                send(printer, quick = skips)
                printedPrinterIds += printer.id
            } catch (e: Exception) {
                problem = e
                if (!skips) break
            }
        }
        val failure = problem
        if (failure != null && !skips) {
            val currentState = _checkoutState.value
            val newAttempts = currentState.printAttempts + 1
            _checkoutState.value = currentState.copy(
                printAttempts = newAttempts,
                isPrinting = false
            )

            if (options.ifFails == IfPrinterFails.ASK) {
                _printProblem.value = failure.message ?: "La impresora no respondió"
                _confirmButtonText.value = "Reintentar"
            } else if (newAttempts >= 3) {
                _error.value = "No se pudo imprimir después de 3 intentos"
                _confirmButtonText.value = "Confirmar Pago"
            } else {
                val errorMsg = failure.message ?: "Error desconocido"
                _error.value = "Error de impresión: $errorMsg"
                _confirmButtonText.value = "Reintentar"
            }
            return
        }

        val ticket = when {
            !prints -> TicketResult.NONE
            failure != null || activePrinters.isEmpty() -> TicketResult.FAILED
            else -> TicketResult.PRINTED
        }
        val alreadyPrinted = printedPrinterIds.toMutableSet()

        // Step 6: Printed, or allowed to go without — persist order with tickets (Req 12.1-12.4)
        try {
            val orderEntity = OrderEntity(
                id = orderId,
                timestamp = timestamp,
                totalAmount = totalAmount,
                status = status.displayText,
                // Paid in parts, the one that brought the most. (Req 14.3)
                paymentMethod = (split?.payments?.maxByOrNull { it.amount }?.method ?: checkoutState.paymentMethod).storageValue,
                discount = price.discount,
                discountNote = price.note.ifEmpty { null },
                service = service?.name,
                customerName = checkoutState.customerName.ifBlank { null },
                clientTicketText = clientTicketText,
                internalTicketText = internalTicketText
            )

            val orderItems = cartItems.filter { !it.isDivider }.map { cartItem ->
                OrderItemEntity(
                    id = UUID.randomUUID().toString(),
                    orderId = orderId,
                    productId = cartItem.productId,
                    productName = cartItem.productName,
                    quantity = cartItem.quantity,
                    basePrice = cartItem.basePrice,
                    totalPrice = cartItem.totalPrice,
                    extraNotes = cartItem.notesAt(timestamp).ifBlank { null },
                    discount = price.perLine[cartItem.id] ?: 0.0,
                    rentUntil = cartItem.rentUntil(timestamp)
                )
            }

            val customizations = cartItems.filter { !it.isDivider }.mapIndexed { index, cartItem ->
                cartItem.selectedCustomizations.map { customization ->
                    OrderItemCustomizationEntity(
                        id = UUID.randomUUID().toString(),
                        orderItemId = orderItems[index].id,
                        optionName = customization.optionName,
                        extraPrice = customization.extraPrice,
                        optionId = customization.optionId
                    )
                }
            }.flatten()

            orderRepository.persistOrder(
                order = orderEntity,
                items = orderItems,
                customizations = customizations,
                customerName = checkoutState.customerName.ifBlank { null },
                clientTicketText = clientTicketText,
                internalTicketText = internalTicketText,
                payments = split?.payments
            )

            // Step 7: Persistence success — reset POS state (Req 13.1-13.5)
            _completedOrder.value = CompletedOrder(
                folio = folio,
                total = totalAmount,
                change = change,
                paid = status == PaymentStatus.PAGADO,
                clientTicketText = clientTicketText,
                owed = split?.owed ?: 0.0,
                ticket = ticket
            )
            printPending = if (ticket != TicketResult.FAILED) null else {
                {
                    activePrinters().ifEmpty { error(NO_PRINTERS) }.filterNot { it.id in alreadyPrinted }.forEach {
                        send(it, quick = false)
                        alreadyPrinted += it.id
                    }
                }
            }
            resetPosState()
        } catch (e: Exception) {
            // Step 8: Persistence failure — retain state, show error (Req 12.5)
            _checkoutState.value = _checkoutState.value.copy(isPrinting = false)
            _confirmButtonText.value = "Confirmar Pago"
            _error.value = "Error al guardar la orden"
        }
    }

    /**
     * Resets all POS state after a successful order persistence.
     * Clears cart, resets checkout state, hides panels, and restores button text.
     * (Req 13.1-13.5)
     */
    private fun resetPosState() {
        printedPrinterIds.clear()
        printedContent = null
        _cartItems.value = emptyList()
        cartDraft?.save(emptyList())
        _checkoutState.value = CheckoutState()
        _isCheckoutVisible.value = false
        _isConfirmationModalVisible.value = false
        _confirmButtonText.value = "Confirmar Pago"
    }

    /** Leaves everything as if just opened; for adding products to an order already made. (spec 30, Req 3) */
    fun clearOrder() {
        resetPosState()
        _editingCartItem.value = null
        selectCategory(null)
    }

    private companion object {
        const val NO_PRINTERS = "No hay impresoras activas configuradas"
    }

    /** Persists the current cart as an order and clears the cart on success. No-op if cart is empty. */
    fun completeOrder() {
        val currentCart = _cartItems.value
        if (currentCart.isEmpty()) return

        viewModelScope.launch {
            try {
                val orderId = UUID.randomUUID().toString()
                val nonDividerItems = currentCart.filter { !it.isDivider }
                val orderEntity = OrderEntity(
                    id = orderId,
                    timestamp = System.currentTimeMillis(),
                    totalAmount = nonDividerItems.sumOf { it.totalPrice },
                    status = "PAID"
                )
                val orderItems = nonDividerItems.map { cartItem ->
                    OrderItemEntity(
                        id = UUID.randomUUID().toString(),
                        orderId = orderId,
                        productId = cartItem.productId,
                        productName = cartItem.productName,
                        quantity = cartItem.quantity,
                        basePrice = cartItem.basePrice,
                        totalPrice = cartItem.totalPrice,
                        extraNotes = cartItem.extraNotes.ifBlank { null }
                    )
                }
                val customizations = nonDividerItems.mapIndexed { index, cartItem ->
                    cartItem.selectedCustomizations.map { customization ->
                        OrderItemCustomizationEntity(
                            id = UUID.randomUUID().toString(),
                            orderItemId = orderItems[index].id,
                            optionName = customization.optionName,
                            extraPrice = customization.extraPrice,
                            optionId = customization.optionId
                        )
                    }
                }.flatten()
                orderRepository.persistOrder(orderEntity, orderItems, customizations)
                _cartItems.value = emptyList()
            } catch (e: Exception) {
                _error.value = e.message ?: "Error al guardar la orden"
            }
        }
    }

    /** Clears the error state after the UI has consumed it. */
    fun clearError() {
        _error.value = null
    }

    // ── Inner Factory ─────────────────────────────────────────────────────────

    class Factory(
        private val categoryRepository: CategoryRepository,
        private val productRepository: ProductRepository,
        private val orderRepository: OrderRepository,
        private val menuId: String,
        private val printerPreferencesRepository: PrinterPreferencesRepository? = null,
        private val ticketNumbers: TicketNumberRepository? = null,
        private val cartDraft: CartDraftRepository? = null,
        private val ticketStyles: TicketStyleRepository? = null,
        private val inventory: InventoryRepository? = null,
        private val promotions: Flow<List<Promotion>>? = null,
        private val saleOptions: SaleOptionsRepository? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            PosViewModel(
                categoryRepository, productRepository, orderRepository, menuId,
                printerPreferencesRepository, ticketNumbers, cartDraft, ticketStyles, inventory,
                promotions, saleOptions
            ) as T
    }
}

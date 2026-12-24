package com.example.puntodeventa

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.puntodeventa.data.local.AppDatabase
import com.example.puntodeventa.data.repository.AccessRepository
import com.example.puntodeventa.data.repository.Area
import com.example.puntodeventa.data.repository.CartDraftRepository
import com.example.puntodeventa.data.repository.CategoryRepository
import com.example.puntodeventa.data.repository.CatalogJsonRepository
import com.example.puntodeventa.data.repository.MenuRepository
import com.example.puntodeventa.data.repository.InventoryRepository
import com.example.puntodeventa.data.repository.OrderRepository
import com.example.puntodeventa.ui.inventory.InventoryScreen
import com.example.puntodeventa.ui.inventory.InventoryViewModel
import com.example.puntodeventa.data.repository.PrinterPreferencesRepository
import com.example.puntodeventa.data.repository.ProductRepository
import com.example.puntodeventa.data.repository.TicketNumberRepository
import com.example.puntodeventa.data.repository.TicketStyleRepository
import com.example.puntodeventa.data.repository.UiScaleRepository
import com.example.puntodeventa.ui.access.AccessViewModel
import com.example.puntodeventa.ui.access.PasswordDialog
import com.example.puntodeventa.ui.access.PermissionsDialog
import com.example.puntodeventa.ui.configuration.BackupDialogs
import com.example.puntodeventa.ui.configuration.ConfigurationScreen
import com.example.puntodeventa.ui.configuration.ConfigurationViewModel
import com.example.puntodeventa.ui.home.HomeScreen
import com.example.puntodeventa.ui.home.HomeViewModel
import com.example.puntodeventa.ui.navigation.AppNavRail
import com.example.puntodeventa.ui.navigation.NavDestination
import com.example.puntodeventa.ui.navigation.ProductsIcon
import com.example.puntodeventa.ui.settings.ProductsIconDialog
import androidx.compose.runtime.DisposableEffect
import com.example.puntodeventa.ui.newproduct.NewProductViewModel
import com.example.puntodeventa.ui.pos.PosScreen
import com.example.puntodeventa.ui.pos.PosViewModel
import com.example.puntodeventa.ui.printer.PrinterConfigViewModel
import com.example.puntodeventa.ui.printer.PrinterScreen
import com.example.puntodeventa.ui.settings.Setting
import com.example.puntodeventa.ui.settings.SettingsScreen
import com.example.puntodeventa.data.repository.PromotionRepository
import com.example.puntodeventa.data.repository.SaleOptionsRepository
import com.example.puntodeventa.ui.debts.DebtsScreen
import com.example.puntodeventa.ui.debts.DebtsViewModel
import com.example.puntodeventa.ui.promotions.PromoTarget
import com.example.puntodeventa.ui.promotions.PromotionsDialog
import com.example.puntodeventa.ui.promotions.PriceChangeDialog
import com.example.puntodeventa.ui.promotions.ServiceDialog
import com.example.puntodeventa.ui.rentals.RentalsScreen
import com.example.puntodeventa.ui.rentals.RentalsViewModel
import com.example.puntodeventa.ui.settings.PrintOptionsDialog
import kotlinx.coroutines.flow.map
import com.example.puntodeventa.ui.stats.StatsScreen
import com.example.puntodeventa.ui.stats.StatsViewModel
import com.example.puntodeventa.data.repository.ThemePreferencesRepository
import com.example.puntodeventa.data.repository.themeDataStore
import com.example.puntodeventa.ui.theme.PuntoDeVentaTheme
import com.example.puntodeventa.ui.theme.ThemeSelectorScreen
import com.example.puntodeventa.ui.theme.ThemeViewModel
import androidx.compose.material3.MaterialTheme
import com.example.puntodeventa.ui.tickets.TicketDesignDialog
import com.example.puntodeventa.ui.tickets.TicketHistoryScreen
import com.example.puntodeventa.ui.tickets.TicketHistoryViewModel

class MainActivity : ComponentActivity() {

    private fun uiScaleOf(context: Context) =
        UiScaleRepository(context.getSharedPreferences(UiScaleRepository.PREFS_NAME, MODE_PRIVATE))

    /** Applied to the Activity and not to one composable, so dialogs and menus change size too. */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        val percent = uiScaleOf(newBase).percent
        if (percent != UiScaleRepository.NORMAL) {
            val density = newBase.resources.configuration.densityDpi
            applyOverrideConfiguration(Configuration().apply {
                fontScale = 0f // not set: keep the one chosen on the tablet
                densityDpi = density * percent / 100
            })
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Build the data layer once per Activity lifetime, outside Compose scope,
        // so it is not recreated on recomposition.
        val db = AppDatabase.getInstance(this)
        val menuRepository = MenuRepository(db.menuItemDao())
        val categoryRepo = CategoryRepository(db.categoryDao())
        val productRepo = ProductRepository(
            productDao = db.productDao(),
            groupDao   = db.customizationGroupDao(),
            optionDao  = db.customizationOptionDao(),
            database   = db
        )
        val printerPrefsRepo = PrinterPreferencesRepository(this)
        val ticketStyles = TicketStyleRepository(getSharedPreferences("ticket_style", MODE_PRIVATE))
        val orderRepo = OrderRepository(db.orderDao(), db) { ticketStyles.load().client.quantityAs }
        val inventoryRepo = InventoryRepository(db)
        val promotionRepo = PromotionRepository(db.promotionDao())
        val saleOptions = SaleOptionsRepository(getSharedPreferences(SaleOptionsRepository.PREFS_NAME, MODE_PRIVATE))
        val ticketNumbers = TicketNumberRepository(getSharedPreferences("ticket_numbers", MODE_PRIVATE))
        val cartDraft = CartDraftRepository(getSharedPreferences("cart_draft", MODE_PRIVATE))
        val uiScale = uiScaleOf(this)
        val accessRepo = AccessRepository(getSharedPreferences(AccessRepository.PREFS_NAME, MODE_PRIVATE))
        val themePrefsRepo = ThemePreferencesRepository(themeDataStore)
        val catalogJsonRepo = CatalogJsonRepository(
            database   = db,
            menuItemDao = db.menuItemDao(),
            categoryDao = db.categoryDao(),
            productDao  = db.productDao(),
            groupDao    = db.customizationGroupDao(),
            optionDao   = db.customizationOptionDao(),
            inventory   = inventoryRepo
        )

        setContent {
            val themeViewModel: ThemeViewModel = viewModel(
                factory = ThemeViewModel.Factory(themePrefsRepo)
            )
            val currentTheme by themeViewModel.currentTheme.collectAsStateWithLifecycle()

            PuntoDeVentaTheme(appTheme = currentTheme) {
                // Hoist HomeViewModel to MainActivity scope so menuId is available here
                val homeViewModel: HomeViewModel = viewModel(
                    factory = HomeViewModel.Factory(menuRepository)
                )
                val homeUiState by homeViewModel.uiState.collectAsStateWithLifecycle()

                // Mutable active menu ID — updated when user taps a MenuItemCard
                var activeMenuId by rememberSaveable {
                    mutableStateOf("")
                }

                // Initialize activeMenuId from the first menu item when available
                LaunchedEffect(homeUiState.menuItems) {
                    // Also covers the active menu being deleted or replaced by an import.
                    val items = homeUiState.menuItems
                    if (items.isNotEmpty() && items.none { it.id == activeMenuId }) {
                        activeMenuId = items.first().id
                    }
                }

                // Saved, so a theme or language change, or Android closing the app, returns to the same screen.
                var currentDestination: NavDestination by rememberSaveable(
                    stateSaver = Saver({ it.route }, NavDestination::fromRoute)
                ) {
                    mutableStateOf(NavDestination.Home)
                }
                var productsIcon by remember { mutableStateOf(ProductsIcon.of(saleOptions.productsIcon)) }
                // Shared by the screens that show the products and the tickets and by Settings.
                @Composable
                fun configurationViewModel(): ConfigurationViewModel = viewModel(
                    key = "config-$activeMenuId",
                    factory = ConfigurationViewModel.Factory(
                        categoryRepository = categoryRepo,
                        productRepository  = productRepo,
                        catalogJsonRepository = catalogJsonRepo,
                        menuId             = activeMenuId
                    )
                )
                @Composable
                fun ticketViewModel(): TicketHistoryViewModel = viewModel(
                    factory = TicketHistoryViewModel.Factory(orderRepo, printerPrefsRepo, ticketNumbers, ticketStyles)
                )

                // Which parts ask for the administrator's password. (spec 23)
                val access: AccessViewModel = viewModel(factory = AccessViewModel.Factory(accessRepo))
                val accessState by access.state.collectAsStateWithLifecycle()
                LifecycleStartEffect(access) {
                    access.onAppShown()
                    onStopOrDispose { if (!isChangingConfigurations) access.onAppHidden() }
                }
                fun goTo(destination: NavDestination) {
                    // Going back to selling closes what the password had opened.
                    if (destination == NavDestination.Home || destination == NavDestination.Pos) access.lock()
                    val area = destination.area
                    if (area == null) currentDestination = destination
                    else access.request(area) { currentDestination = destination }
                }
                // Closed while it was open, by coming back after a while or by restarting the app.
                if (currentDestination.area?.let(accessState::allows) == false) {
                    LaunchedEffect(currentDestination) { currentDestination = currentDestination.parent }
                }
                BackHandler(enabled = currentDestination != NavDestination.Home) { goTo(currentDestination.parent) }

                // The status bar gets its own uniform strip so it never straddles the rail and content colors.
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surface)
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .background(MaterialTheme.colorScheme.background)
                ) {
                    // Persistent left navigation rail — must remain first child
                    val toBuy by remember { inventoryRepo.toBuy() }.collectAsStateWithLifecycle(0)
                    val debts by remember { orderRepo.getPendingOrdersFlow() }.collectAsStateWithLifecycle(emptyList())
                    val rents by remember { orderRepo.rentsFlow() }.collectAsStateWithLifecycle(false)
                    val rented by remember { orderRepo.rentedFlow() }.collectAsStateWithLifecycle(emptyList())
                    // Counted again on every change of screen, because time passes by itself.
                    val late = remember(rented, currentDestination) { System.currentTimeMillis().let { now -> rented.count { it.until < now } } }
                    AppNavRail(
                        productsIcon = productsIcon,
                        showsRentals = rents,
                        counts = mapOf(
                            NavDestination.Inventory to toBuy, NavDestination.Debts to debts.size, NavDestination.Rentals to late
                        ),
                        currentDestination    = currentDestination,
                        onDestinationSelected = ::goTo,
                        isLocked = { it.area?.let(accessState::allows) == false },
                        onLock = if (!accessState.unlocked) null else {
                            { goTo(NavDestination.Home) }
                        }
                    )

                    // Main content area
                    if (currentDestination.area?.let(accessState::allows) != false) when (currentDestination) {
                        NavDestination.Home -> HomeScreen(
                            onNavigateToPOS = { menuId ->
                                activeMenuId = menuId
                                goTo(NavDestination.Pos)
                            },
                            viewModel = homeViewModel,
                            requestEdit = { access.request(Area.MENUS, it) }
                        )
                        NavDestination.Pos -> {
                            // One ViewModel for every menu, so switching menus keeps the order.
                            val posViewModel: PosViewModel = viewModel(
                                key = "pos",
                                factory = PosViewModel.Factory(
                                    categoryRepository          = categoryRepo,
                                    productRepository           = productRepo,
                                    orderRepository             = orderRepo,
                                    menuId                      = activeMenuId,
                                    printerPreferencesRepository = printerPrefsRepo,
                                    ticketNumbers = ticketNumbers,
                                    cartDraft = cartDraft,
                                    ticketStyles = ticketStyles,
                                    inventory = inventoryRepo,
                                    promotions = promotionRepo.all,
                                    saleOptions = saleOptions
                                )
                            )

                            // Apply the active menu filter whenever it changes
                            LaunchedEffect(activeMenuId) {
                                posViewModel.selectMenu(activeMenuId)
                            }

                            val topProducts by remember {
                                orderRepo.getTopProductsFlow(0L, Long.MAX_VALUE)
                            }.collectAsStateWithLifecycle(emptyList())

                            PosScreen(
                                topProductNames        = topProducts.map { it.productName },
                                onMenuChange           = { activeMenuId = it },
                                viewModel              = posViewModel,
                                requestDiscount        = { access.requestOnce(Area.CANCEL, it) },
                                customizationGroupDao  = db.customizationGroupDao(),
                                customizationOptionDao = db.customizationOptionDao(),
                                menuItems              = homeUiState.menuItems
                            )
                        }
                        NavDestination.Debts -> DebtsScreen(
                            viewModel = viewModel(
                                factory = DebtsViewModel.Factory(orderRepo, printerPrefsRepo, ticketStyles, saleOptions)
                            ),
                            requestCancel = { access.requestOnce(Area.CANCEL, it) }
                        ) { adding ->
                            // Its own order: the one being taken in Vender is not touched. (spec 30, Req 3)
                            val addViewModel: PosViewModel = viewModel(
                                key = "add-to-order",
                                factory = PosViewModel.Factory(
                                    categoryRepository = categoryRepo,
                                    productRepository  = productRepo,
                                    orderRepository    = orderRepo,
                                    menuId             = activeMenuId,
                                    inventory          = inventoryRepo,
                                    saleOptions        = saleOptions
                                )
                            )
                            var menu by rememberSaveable { mutableStateOf(activeMenuId) }
                            LaunchedEffect(menu) { addViewModel.selectMenu(menu) }
                            // Closed in any way, what was not added is dropped.
                            DisposableEffect(addViewModel) {
                                onDispose { if (!isChangingConfigurations) addViewModel.clearOrder() }
                            }
                            val topProducts by remember {
                                orderRepo.getTopProductsFlow(0L, Long.MAX_VALUE)
                            }.collectAsStateWithLifecycle(emptyList())
                            PosScreen(
                                topProductNames        = topProducts.map { it.productName },
                                onMenuChange           = { menu = it },
                                viewModel              = addViewModel,
                                requestDiscount        = { access.requestOnce(Area.CANCEL, it) },
                                customizationGroupDao  = db.customizationGroupDao(),
                                customizationOptionDao = db.customizationOptionDao(),
                                menuItems              = homeUiState.menuItems,
                                adding                 = adding
                            )
                        }
                        NavDestination.Rentals -> RentalsScreen(viewModel(factory = RentalsViewModel.Factory(orderRepo)))
                        NavDestination.Inventory -> InventoryScreen(
                            viewModel = viewModel(factory = InventoryViewModel.Factory(inventoryRepo))
                        )
                        NavDestination.Products -> ConfigurationScreen(
                            viewModel = configurationViewModel(),
                            newProductViewModel = viewModel(
                                factory = NewProductViewModel.Factory(
                                    productRepository  = productRepo,
                                    categoryRepository = categoryRepo,
                                    menuRepository     = menuRepository,
                                    database           = db
                                )
                            )
                        )
                        NavDestination.Settings -> {
                            var open by rememberSaveable { mutableStateOf<Setting?>(null) }
                            SettingsScreen(
                                isLocked = { setting ->
                                    if (setting.area == null) !accessState.unlocked else !accessState.allows(setting.area)
                                },
                                onOpen = { setting ->
                                    when (setting) {
                                        Setting.PRINTER -> goTo(NavDestination.Printer)
                                        Setting.APPEARANCE -> goTo(NavDestination.Appearance)
                                        Setting.PERMISSIONS -> access.requestAdmin { open = setting }
                                        else -> access.request(setting.area!!) { open = setting }
                                    }
                                }
                            )
                            when (open) {
                                Setting.TICKETS -> if (accessState.allows(Area.TICKET_DESIGN)) {
                                    TicketDesignDialog(ticketViewModel()) { open = null }
                                }
                                Setting.BACKUP -> if (accessState.allows(Area.BACKUP)) {
                                    BackupDialogs(configurationViewModel()) { open = null }
                                }
                                Setting.PROMOTIONS -> if (accessState.allows(Area.SALES)) {
                                    PromotionsDialog(
                                        promotions = promotionRepo,
                                        categories = remember {
                                            db.categoryDao().getAll().map { list -> list.map { PromoTarget(it.id, it.name) } }
                                        },
                                        products = remember {
                                            productRepo.getAllActive().map { list -> list.map { PromoTarget(it.id, it.name) } }
                                        }
                                    ) { open = null }
                                }
                                Setting.PRINTING -> if (accessState.allows(Area.PRINTER)) {
                                    PrintOptionsDialog(saleOptions) { open = null }
                                }
                                Setting.PRODUCTS_ICON -> if (accessState.allows(Area.APPEARANCE)) {
                                    ProductsIconDialog(productsIcon, {
                                        productsIcon = it
                                        saleOptions.productsIcon = it.name
                                    }) { open = null }
                                }
                                Setting.PRICE -> if (accessState.allows(Area.SALES)) {
                                    PriceChangeDialog(saleOptions) { open = null }
                                }
                                Setting.SERVICE -> if (accessState.allows(Area.SALES)) {
                                    ServiceDialog(saleOptions) { open = null }
                                }
                                Setting.PERMISSIONS -> if (accessState.unlocked) {
                                    PermissionsDialog(
                                        accessState, access::setLocked, access::changePassword
                                    ) { open = null }
                                }
                                else -> Unit
                            }
                        }
                        NavDestination.Stats    -> {
                            val statsViewModel: StatsViewModel = viewModel(
                                factory = StatsViewModel.Factory(orderRepo)
                            )
                            val statsUiState by statsViewModel.uiState.collectAsStateWithLifecycle()
                            StatsScreen(
                                uiState = statsUiState,
                                allOrders = statsViewModel.allOrders,
                                onFilterChange = statsViewModel::onFilterChange,
                                onDateRangeSelected = statsViewModel::onDateRangeSelected,
                                onDateRangePickerDismissed = statsViewModel::onDateRangePickerDismissed,
                                onChartModeChange = statsViewModel::onChartModeChange,
                                onExportUriReceived = statsViewModel::onExportUriReceived,
                                onUserMessageShown = statsViewModel::clearUserMessage,
                                onMarkPaid = statsViewModel::markPaid
                            )
                        }
                        NavDestination.Tickets  -> {
                            val ticketHistoryViewModel = ticketViewModel()
                            val ticketHistoryUiState by ticketHistoryViewModel.uiState.collectAsStateWithLifecycle()
                            // New sales happen elsewhere, so read the list again on every visit.
                            LaunchedEffect(Unit) { ticketHistoryViewModel.refresh() }
                            TicketHistoryScreen(
                                uiState = ticketHistoryUiState,
                                onRestartNumbers = ticketHistoryViewModel::restartNumbers,
                                onMessageShown = ticketHistoryViewModel::clearMessage,
                                onSaveStyle = ticketHistoryViewModel::saveStyle,
                                onPrintSample = ticketHistoryViewModel::printSample,
                                requestCancel = { access.requestOnce(Area.CANCEL, it) },
                                paidFor = ticketHistoryViewModel::paidFor,
                                onCancelSale = ticketHistoryViewModel::cancelSale,
                                requestDesign = { access.request(Area.TICKET_DESIGN, it) },
                                onFilterChange = ticketHistoryViewModel::onFilterChange,
                                onReprintTicket = ticketHistoryViewModel::onReprintTicket,
                                onDateRangeSelected = ticketHistoryViewModel::onDateRangeSelected,
                                onDateRangePickerDismissed = ticketHistoryViewModel::onDateRangePickerDismissed
                            )
                        }
                        NavDestination.Printer  -> PrinterScreen(
                            viewModel = viewModel(
                                factory = PrinterConfigViewModel.Factory(printerPrefsRepo)
                            ),
                            onBack = { goTo(NavDestination.Settings) }
                        )
                        NavDestination.Appearance -> ThemeSelectorScreen(
                            currentTheme = currentTheme,
                            onThemeSelected = themeViewModel::selectTheme,
                            uiScale = uiScale.percent,
                            onUiScaleChange = { percent ->
                                uiScale.percent = percent
                                recreate()
                            },
                            onBack = { goTo(NavDestination.Settings) }
                        )
                    }
                }

                accessState.askingFor?.let { label ->
                    PasswordDialog(label, accessState.error, access::submit, access::cancel)
                }
            }
        }
    }
}

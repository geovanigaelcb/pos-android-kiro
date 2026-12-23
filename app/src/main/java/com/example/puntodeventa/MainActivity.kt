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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.puntodeventa.data.local.AppDatabase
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
import com.example.puntodeventa.ui.configuration.ConfigurationScreen
import com.example.puntodeventa.ui.configuration.ConfigurationViewModel
import com.example.puntodeventa.ui.home.HomeScreen
import com.example.puntodeventa.ui.home.HomeViewModel
import com.example.puntodeventa.ui.navigation.AppNavRail
import com.example.puntodeventa.ui.navigation.NavDestination
import com.example.puntodeventa.ui.newproduct.NewProductViewModel
import com.example.puntodeventa.ui.pos.PosScreen
import com.example.puntodeventa.ui.pos.PosViewModel
import com.example.puntodeventa.ui.printer.PrinterConfigViewModel
import com.example.puntodeventa.ui.printer.PrinterScreen
import com.example.puntodeventa.ui.stats.StatsScreen
import com.example.puntodeventa.ui.stats.StatsViewModel
import com.example.puntodeventa.data.repository.ThemePreferencesRepository
import com.example.puntodeventa.data.repository.themeDataStore
import com.example.puntodeventa.ui.theme.PuntoDeVentaTheme
import com.example.puntodeventa.ui.theme.ThemeSelectorScreen
import com.example.puntodeventa.ui.theme.ThemeViewModel
import androidx.compose.material3.MaterialTheme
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
        val orderRepo = OrderRepository(db.orderDao(), db)
        val inventoryRepo = InventoryRepository(db)
        val ticketNumbers = TicketNumberRepository(getSharedPreferences("ticket_numbers", MODE_PRIVATE))
        val ticketStyles = TicketStyleRepository(getSharedPreferences("ticket_style", MODE_PRIVATE))
        val cartDraft = CartDraftRepository(getSharedPreferences("cart_draft", MODE_PRIVATE))
        val uiScale = uiScaleOf(this)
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
                BackHandler(enabled = currentDestination != NavDestination.Home) {
                    currentDestination = NavDestination.Home
                }

                // The status bar gets its own uniform strip so it never straddles the rail and content colors.
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surface)
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .background(MaterialTheme.colorScheme.background)
                ) {
                    // Persistent left navigation rail — must remain first child
                    AppNavRail(
                        currentDestination    = currentDestination,
                        onDestinationSelected = { currentDestination = it }
                    )

                    // Main content area
                    when (currentDestination) {
                        NavDestination.Home -> HomeScreen(
                            onNavigateToPOS = { menuId ->
                                activeMenuId = menuId
                                currentDestination = NavDestination.Pos
                            },
                            viewModel = homeViewModel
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
                                    inventory = inventoryRepo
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
                                customizationGroupDao  = db.customizationGroupDao(),
                                customizationOptionDao = db.customizationOptionDao(),
                                menuItems              = homeUiState.menuItems
                            )
                        }
                        NavDestination.Inventory -> InventoryScreen(
                            viewModel = viewModel(factory = InventoryViewModel.Factory(inventoryRepo))
                        )
                        NavDestination.Settings -> ConfigurationScreen(
                            viewModel = viewModel(
                                key = "config-$activeMenuId",
                                factory = ConfigurationViewModel.Factory(
                                    categoryRepository = categoryRepo,
                                    productRepository  = productRepo,
                                    catalogJsonRepository = catalogJsonRepo,
                                    menuId             = activeMenuId
                                )
                            ),
                            newProductViewModel = viewModel(
                                factory = NewProductViewModel.Factory(
                                    productRepository  = productRepo,
                                    categoryRepository = categoryRepo,
                                    menuRepository     = menuRepository,
                                    database           = db
                                )
                            )
                        )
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
                            val ticketHistoryViewModel: TicketHistoryViewModel = viewModel(
                                factory = TicketHistoryViewModel.Factory(orderRepo, printerPrefsRepo, ticketNumbers, ticketStyles)
                            )
                            val ticketHistoryUiState by ticketHistoryViewModel.uiState.collectAsStateWithLifecycle()
                            // New sales happen elsewhere, so read the list again on every visit.
                            LaunchedEffect(Unit) { ticketHistoryViewModel.refresh() }
                            TicketHistoryScreen(
                                uiState = ticketHistoryUiState,
                                onRestartNumbers = ticketHistoryViewModel::restartNumbers,
                                onMessageShown = ticketHistoryViewModel::clearMessage,
                                onSaveStyle = ticketHistoryViewModel::saveStyle,
                                onPrintSample = ticketHistoryViewModel::printSample,
                                onFilterChange = ticketHistoryViewModel::onFilterChange,
                                onReprintTicket = ticketHistoryViewModel::onReprintTicket,
                                onDateRangeSelected = ticketHistoryViewModel::onDateRangeSelected,
                                onDateRangePickerDismissed = ticketHistoryViewModel::onDateRangePickerDismissed
                            )
                        }
                        NavDestination.Printer  -> PrinterScreen(
                            viewModel = viewModel(
                                factory = PrinterConfigViewModel.Factory(printerPrefsRepo)
                            )
                        )
                        NavDestination.Appearance -> ThemeSelectorScreen(
                            currentTheme = currentTheme,
                            onThemeSelected = themeViewModel::selectTheme,
                            uiScale = uiScale.percent,
                            onUiScaleChange = { percent ->
                                uiScale.percent = percent
                                recreate()
                            }
                        )
                    }
                }
            }
        }
    }
}

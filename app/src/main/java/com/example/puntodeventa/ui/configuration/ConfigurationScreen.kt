package com.example.puntodeventa.ui.configuration

import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import com.example.puntodeventa.ui.common.ConfirmDialog
import com.example.puntodeventa.ui.common.ScreenHeader
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.puntodeventa.ui.ai.AiAddDialog
import com.example.puntodeventa.ui.ai.AiAddViewModel
import com.example.puntodeventa.data.model.Category
import com.example.puntodeventa.data.model.Product
import com.example.puntodeventa.ui.newproduct.NewProductModal
import com.example.puntodeventa.ui.newproduct.NewProductViewModel
import androidx.compose.material3.MaterialTheme

@Composable
fun ConfigurationScreen(
    viewModel: ConfigurationViewModel,
    newProductViewModel: NewProductViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var showModal by remember { mutableStateOf(false) }
    var showQuickNotes by remember { mutableStateOf(false) }
    var editingCategory by remember { mutableStateOf<Category?>(null) }

    val aiViewModel: AiAddViewModel = viewModel(factory = AiAddViewModel.Factory(context.applicationContext))

    ConfigurationMessages(viewModel)

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ScreenHeader(
            "Productos",
            "Lo que vendes, sus precios y sus categorías",
            Modifier.padding(bottom = 10.dp)
        )
        ActionTiles(
            onNewProduct = {
                newProductViewModel.prepareFor(viewModel.menuId, uiState.selectedCategory?.id)
                showModal = true
            },
            onAddWithAi = aiViewModel::open,
            onQuickNotes = { showQuickNotes = true }
        )
        SectionBar(
            categories = uiState.categories,
            selected = uiState.selectedCategory,
            searchQuery = uiState.searchQuery,
            productCount = uiState.products.size,
            onSelected = viewModel::selectCategory,
            onQueryChange = viewModel::updateSearchQuery,
            onEditSection = { editingCategory = uiState.selectedCategory },
            onDeleteSection = viewModel::requestDeleteCategory
        )

        // Product list area — state machine as per design
        Box(modifier = Modifier.fillMaxSize().padding(top = 4.dp)) {
            val emptyMessage = when {
                uiState.categories.isEmpty() -> "No hay categorías disponibles"
                uiState.filteredProducts.isNotEmpty() -> null
                uiState.searchQuery.isNotBlank() -> "No se encontraron productos"
                else -> "No hay productos en esta categoría"
            }
            when {
                uiState.isLoading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                emptyMessage != null -> Text(
                    text = emptyMessage,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.align(Alignment.Center)
                )
                else -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 330.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(uiState.filteredProducts, key = { it.id }) { product ->
                        ProductCard(
                            product = product,
                            isMenuExpanded = uiState.expandedProductMenuId == product.id,
                            onToggleActive = { viewModel.toggleProductActive(it) },
                            onMenuOpen = { viewModel.setExpandedProductMenu(product.id) },
                            onMenuDismiss = { viewModel.setExpandedProductMenu(null) },
                            onEditar = { product ->
                                newProductViewModel.prepareFor(viewModel.menuId, product.categoryId)
                                newProductViewModel.loadForEdit(product)
                                showModal = true
                                viewModel.setExpandedProductMenu(null)
                            },
                            onDuplicar = { viewModel.duplicateProduct(it) },
                            onEliminar = { viewModel.deleteProduct(it) }
                        )
                    }
                }
            }
        }
    }

    AiAddDialog(viewModel = aiViewModel, menuId = viewModel.menuId)

    if (showQuickNotes) {
        QuickNotesDialog(
            categories = uiState.categories,
            initialCategory = uiState.selectedCategory,
            productsOf = viewModel::productsOf,
            onDismiss = { showQuickNotes = false }
        )
    }

    if (showModal) {
        NewProductModal(
            viewModel = newProductViewModel,
            onDismiss = {
                newProductViewModel.dismiss()
                showModal = false
            }
        )
    }

    editingCategory?.let { category ->
        EditCategoryDialog(
            category = category,
            onSave = { name, emoji -> viewModel.updateCategory(category, name, emoji) },
            onDismiss = { editingCategory = null }
        )
    }

    if (uiState.showDeleteCategoryDialog) {
        DeleteCategoryDialog(
            name = uiState.selectedCategory?.name ?: "",
            productCount = uiState.products.size,
            onConfirm = { viewModel.confirmDeleteCategory() },
            onDismiss = { viewModel.dismissDeleteCategoryDialog() }
        )
    }
}

@Composable
private fun DeleteCategoryDialog(name: String, productCount: Int, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    ConfirmDialog(
        icon = Icons.Default.Delete,
        title = "¿Borrar la categoría $name?",
        message = "Se borrarán para siempre la categoría y sus $productCount producto(s).",
        confirmText = "Sí, borrar",
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        destructive = true
    )
}

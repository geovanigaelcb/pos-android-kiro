package com.example.puntodeventa.ui.configuration

import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.layout.Arrangement
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Restore
import com.example.puntodeventa.ui.common.AppDialog
import com.example.puntodeventa.ui.common.ConfirmDialog
import com.example.puntodeventa.ui.common.DialogHeader
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.puntodeventa.ui.ai.AiAddDialog
import com.example.puntodeventa.ui.ai.AiAddViewModel
import com.example.puntodeventa.data.model.Category
import com.example.puntodeventa.data.model.Product
import com.example.puntodeventa.ui.newproduct.NewProductModal
import com.example.puntodeventa.ui.newproduct.NewProductViewModel
import androidx.compose.material3.MaterialTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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

    // ── SAF Launchers ─────────────────────────────────────────────────────────

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.onExportUriReceived(uri, context.contentResolver)
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importCatalogFromUri(uri, context.contentResolver)
        }
    }

    // A failed action must not replace the product list until the app restarts.
    LaunchedEffect(uiState.error) {
        uiState.error?.let { message ->
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            viewModel.clearError()
        }
    }

    // ── Toast feedback ────────────────────────────────────────────────────────

    LaunchedEffect(uiState.toastMessage) {
        uiState.toastMessage?.let { message ->
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            viewModel.clearToast()
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Text(
            "Configuración",
            fontSize = 26.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = 16.dp, top = 10.dp, bottom = 10.dp)
        )
        ActionTiles(
            onNewProduct = {
                newProductViewModel.prepareFor(viewModel.menuId, uiState.selectedCategory?.id)
                showModal = true
            },
            onAddWithAi = aiViewModel::open,
            onQuickNotes = { showQuickNotes = true },
            onEditJson = { viewModel.openJsonEditor() },
            onImport = { importLauncher.launch(arrayOf("application/json", "*/*")) },
            onExport = {
                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                viewModel.exportCatalog()
                exportLauncher.launch("catalogo_$timestamp.json")
            },
            busy = uiState.isExporting || uiState.isImporting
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

    // ── Import Confirm Dialog ─────────────────────────────────────────────────

    if (uiState.showImportConfirmDialog) {
        ImportConfirmDialog(
            onConfirm = {
                viewModel.confirmImport()
                if (uiState.showJsonEditor) {
                    viewModel.closeJsonEditor()
                }
            },
            onDismiss = { viewModel.dismissImportDialog() }
        )
    }

    // ── JSON Editor Dialog ────────────────────────────────────────────────────

    if (uiState.showJsonEditor) {
        JsonEditorDialog(
            content = uiState.jsonEditorContent,
            error = uiState.jsonEditorError,
            onApply = { editedText -> viewModel.applyJsonEditorChanges(editedText) },
            onDismiss = { viewModel.closeJsonEditor() }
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

@Composable
private fun ImportConfirmDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    ConfirmDialog(
        icon = Icons.Rounded.Restore,
        title = "¿Reemplazar todo el catálogo?",
        message = "Se cambiarán TODAS las categorías, productos y extras por los de la copia. " +
            "Las ventas ya hechas no se tocan.",
        confirmText = "Sí, reemplazar",
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        destructive = true
    )
}

@Composable
private fun JsonEditorDialog(
    content: String,
    error: String?,
    onApply: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var editedText by remember(content) { mutableStateOf(content) }

    // A stray tap outside must not throw away what was typed.
    AppDialog(onDismiss = onDismiss, wide = 900, dismissOnOutside = false) {
        DialogHeader(
            icon = Icons.Rounded.Code,
            title = "Editar a mano",
            subtitle = "Es el catálogo completo en formato JSON. Lo que guardes reemplaza al actual.",
            onClose = onDismiss
        )
        OutlinedTextField(
            value = editedText,
            onValueChange = { editedText = it },
            textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            isError = error != null
        )
        if (error != null) {
            Text(text = error, color = MaterialTheme.colorScheme.error)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).height(56.dp)) { Text("Cancelar") }
            Button(onClick = { onApply(editedText) }, modifier = Modifier.weight(2f).height(56.dp)) {
                Text("Aplicar cambios")
            }
        }
    }
}

package com.example.puntodeventa.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.puntodeventa.data.model.MenuItem
import com.example.puntodeventa.ui.common.ConfirmDialog
import com.example.puntodeventa.ui.common.ScreenHeader
import androidx.compose.foundation.layout.Column

@Composable
fun HomeScreen(
    onNavigateToPOS: (String) -> Unit = {},
    viewModel: HomeViewModel = viewModel(),
    requestEdit: (() -> Unit) -> Unit = { it() }
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var deleting by remember { mutableStateOf<MenuItem?>(null) }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ScreenHeader("Inicio", "Toca un menú para empezar a vender")
        LazyVerticalGrid(
            columns               = GridCells.Adaptive(minSize = 200.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement   = Arrangement.spacedBy(16.dp),
            modifier              = Modifier
                .fillMaxSize()
                .padding(16.dp)
        ) {
            // Existing menu items
            items(uiState.menuItems, key = { it.id }) { item ->
                MenuItemCard(
                    item        = item,
                    onClick     = { onNavigateToPOS(item.id) },
                    onEditClick = { menu -> requestEdit { viewModel.openEditDialog(menu) } }
                )
            }

            // "+" card — always last
            item {
                AddMenuCard(onClick = { requestEdit { viewModel.openDialog() } })
            }
        }
    }

    // Dialog — shown on top when isDialogOpen is true
    if (uiState.isDialogOpen) {
        // Capture in a local val so Kotlin can smart-cast inside the lambda.
        // uiState.editingItem is a delegated property and cannot be smart-cast directly.
        val editingItem = uiState.editingItem

        AddMenuDialog(
            editingItem = editingItem,
            onSave      = { emoji, name -> viewModel.saveMenu(emoji, name) },
            // onDelete is only provided in edit mode (editingItem != null).
            // In create mode it is null, so the delete button is entirely absent.
            onDelete    = if (editingItem != null) {
                { deleting = editingItem }
            } else null,
            onDismiss   = { viewModel.dismissDialog() }
        )
    }

    // Deleting a menu takes its categories and products with it, so it always asks first.
    deleting?.let { menu ->
        ConfirmDialog(
            icon = Icons.Rounded.DeleteOutline,
            title = "¿Eliminar ${menu.name}?",
            message = "Se borran también todas sus categorías y productos. No se puede deshacer.",
            confirmText = "Eliminar",
            destructive = true,
            onConfirm = {
                viewModel.deleteMenu(menu.id)
                viewModel.dismissDialog()
                deleting = null
            },
            onDismiss = { deleting = null }
        )
    }
}

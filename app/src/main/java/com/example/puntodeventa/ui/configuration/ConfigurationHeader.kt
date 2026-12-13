package com.example.puntodeventa.ui.configuration

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.puntodeventa.data.model.Category
import com.example.puntodeventa.ui.common.AppDialog
import com.example.puntodeventa.ui.common.DialogHeader
import com.example.puntodeventa.ui.common.OptionTile
import com.example.puntodeventa.ui.pos.CategoryChip

/** The main things to do in Configuración, each with its icon and what it is for. */
@Composable
internal fun ActionTiles(
    onNewProduct: () -> Unit,
    onAddWithAi: () -> Unit,
    onQuickNotes: () -> Unit,
    onEditJson: () -> Unit,
    onImport: () -> Unit,
    onExport: () -> Unit,
    busy: Boolean
) {
    var backupOpen by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).testTag("ActionBarRow"),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        ActionTile(Icons.Rounded.Add, "Nuevo Producto", "Escríbelo tú", Modifier.weight(1f), true, onClick = onNewProduct)
        ActionTile(Icons.Rounded.AutoAwesome, "Agregar con IA", "Con texto o fotos", Modifier.weight(1f), onClick = onAddWithAi)
        ActionTile(Icons.Rounded.EditNote, "Notas rápidas", "Por sección o producto", Modifier.weight(1f), onClick = onQuickNotes)
        ActionTile(
            Icons.Rounded.Save,
            "Respaldo",
            if (busy) "Trabajando…" else "Guardar o recuperar",
            Modifier.weight(1f)
        ) { if (!busy) backupOpen = true }
    }
    if (backupOpen) {
        AppDialog(onDismiss = { backupOpen = false }) {
            DialogHeader(
                icon = Icons.Rounded.Save,
                title = "Respaldo",
                subtitle = "Guarda una copia de tus productos o recupera una",
                onClose = { backupOpen = false }
            )
            fun pick(action: () -> Unit) {
                backupOpen = false
                action()
            }
            OptionTile(Icons.Rounded.Upload, "Guardar copia", "Crea un archivo con todos tus productos (Exportar JSON)", { pick(onExport) })
            OptionTile(Icons.Rounded.Restore, "Recuperar copia", "Carga un archivo guardado y reemplaza el catálogo (Importar JSON)", { pick(onImport) })
            OptionTile(Icons.Rounded.Code, "Editar a mano", "Para usuarios avanzados (Modificar JSON)", { pick(onEditJson) })
        }
    }
}
@Composable
private fun ActionTile(
    icon: ImageVector,
    title: String,
    detail: String,
    modifier: Modifier,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = if (highlighted) colors.primary else colors.surface,
        contentColor = if (highlighted) colors.onPrimary else colors.onSurface,
        border = if (highlighted) null else BorderStroke(1.dp, colors.outlineVariant),
        modifier = modifier.height(84.dp)
    ) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (highlighted) colors.onPrimary else colors.primary,
                modifier = Modifier.size(34.dp)
            )
            Column(Modifier.padding(start = 12.dp)) {
                Text(title, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(detail, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Search, the sections as chips and the buttons that edit or delete the chosen one. */
@Composable
internal fun SectionBar(
    categories: List<Category>,
    selected: Category?,
    searchQuery: String,
    productCount: Int,
    onSelected: (Category) -> Unit,
    onQueryChange: (String) -> Unit,
    onEditSection: () -> Unit,
    onDeleteSection: () -> Unit
) {
    OutlinedTextField(
        value = searchQuery,
        onValueChange = { if (it.length <= 100) onQueryChange(it) },
        placeholder = { Text("Buscar Producto") },
        leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
        trailingIcon = {
            if (searchQuery.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Rounded.Close, contentDescription = "Borrar búsqueda")
                }
            }
        },
        singleLine = true,
        shape = RoundedCornerShape(50),
        colors = OutlinedTextFieldDefaults.colors(
            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
            focusedContainerColor = MaterialTheme.colorScheme.surface,
            unfocusedBorderColor = Color.Transparent
        ),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)
    )
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(categories, key = { it.id }) { category ->
            CategoryChip(category.label, category.id == selected?.id) { onSelected(category) }
        }
    }
    if (selected != null) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "${selected.label}: $productCount producto(s)",
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onEditSection) {
                Icon(Icons.Rounded.Edit, contentDescription = null)
                Text("Editar categoría", modifier = Modifier.padding(start = 6.dp))
            }
            TextButton(onClick = onDeleteSection) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                Text("Borrar sección", color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}

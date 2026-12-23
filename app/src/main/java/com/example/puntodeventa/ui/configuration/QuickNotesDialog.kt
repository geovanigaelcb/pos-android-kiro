package com.example.puntodeventa.ui.configuration

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.puntodeventa.ui.common.AppDialog
import com.example.puntodeventa.ui.common.DialogHeader
import com.example.puntodeventa.ui.common.StepSection
import com.example.puntodeventa.ui.pos.CategoryChip
import com.example.puntodeventa.data.model.Category
import com.example.puntodeventa.data.model.Product
import com.example.puntodeventa.data.repository.QuickNotesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

private const val WHOLE_SECTION = "Toda la categoría"

/** Where quick notes are written for a whole section or for one product. */
@Composable
internal fun QuickNotesDialog(
    categories: List<Category>,
    initialCategory: Category?,
    productsOf: (String) -> Flow<List<Product>>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val repository = remember { QuickNotesRepository(context) }
    val allNotes by repository.notes.collectAsStateWithLifecycle(emptyList())
    val scope = rememberCoroutineScope()

    var category by remember { mutableStateOf(initialCategory ?: categories.firstOrNull()) }
    var product by remember { mutableStateOf<Product?>(null) }
    val productsFlow = remember(category?.id) { category?.let { productsOf(it.id) } ?: emptyFlow() }
    val products by productsFlow.collectAsStateWithLifecycle(emptyList())
    var text by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<String?>(null) }

    val targetId = product?.id ?: category?.id
    val notes = allNotes.filter { it.targetId == targetId }.map { it.text }

    fun resetField() {
        text = ""
        editing = null
    }

    fun save() {
        val note = text
        val replacing = editing
        val target = targetId ?: return
        if (note.isBlank()) return
        resetField()
        scope.launch { repository.add(target, note, replacing) }
    }

    AppDialog(onDismiss = onDismiss, wide = 720) {
        DialogHeader(
            icon = Icons.Rounded.EditNote,
            title = "Notas rápidas",
            subtitle = "Son los botones que aparecen al tomar un pedido, como «Sin cebolla»",
            onClose = onDismiss
        )
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StepSection(number = 1, title = "¿De qué categoría?") {
                ChoiceRow(categories.map { it.label }, categories.indexOfFirst { it.id == category?.id }) { index ->
                    category = categories[index]
                    product = null
                    resetField()
                }
            }
            StepSection(number = 2, title = "¿Para todos o para un producto?") {
                ChoiceRow(
                    listOf(WHOLE_SECTION) + products.map { it.name },
                    products.indexOfFirst { it.id == product?.id } + 1
                ) { index ->
                    product = products.getOrNull(index - 1)
                    resetField()
                }
            }
            StepSection(number = 3, title = "Escribe la nota") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { if (it.length <= 40) text = it },
                        label = { Text(if (editing == null) "Nueva nota" else "Cambiar \"$editing\"") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { save() }),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = ::save,
                        enabled = text.isNotBlank() && targetId != null,
                        modifier = Modifier.padding(start = 8.dp).height(56.dp)
                    ) {
                        Text(if (editing == null) "Agregar" else "Guardar")
                    }
                }
                if (notes.isEmpty()) {
                    Text(
                        "Todavía no hay notas para ${product?.name ?: "esta categoría"}.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                notes.forEach { note ->
                    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(start = 16.dp, end = 4.dp)
                        ) {
                            Text(note, fontSize = 17.sp, modifier = Modifier.weight(1f))
                            IconButton(onClick = {
                                editing = note
                                text = note
                            }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Cambiar $note")
                            }
                            IconButton(onClick = {
                                val target = targetId ?: return@IconButton
                                if (editing == note) resetField()
                                scope.launch { repository.remove(target, note) }
                            }) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Borrar $note",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
                val inherited = if (product == null) emptyList()
                    else allNotes.filter { it.targetId == category?.id }.map { it.text }
                if (inherited.isNotEmpty()) {
                    Text(
                        "También salen las de la categoría: ${inherited.joinToString(" · ")}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp
                    )
                }
            }
        }
        Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("Listo") }
    }
}

@Composable
private fun ChoiceRow(options: List<String>, selected: Int, onSelected: (Int) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(options) { index, option ->
            CategoryChip(label = option, selected = index == selected, onClick = { onSelected(index) })
        }
    }
}

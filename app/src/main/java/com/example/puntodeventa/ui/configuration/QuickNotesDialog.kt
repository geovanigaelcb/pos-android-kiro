package com.example.puntodeventa.ui.configuration

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.puntodeventa.data.model.Category
import com.example.puntodeventa.data.model.Product
import com.example.puntodeventa.data.repository.QuickNotesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

private const val WHOLE_SECTION = "Toda la sección"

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

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Notas rápidas") },
        text = {
            Column {
                Row {
                    Picker(
                        label = "Sección: ${category?.name ?: "—"}",
                        options = categories.map { it.name },
                        modifier = Modifier.weight(1f)
                    ) { index ->
                        category = categories[index]
                        product = null
                        resetField()
                    }
                    Picker(
                        label = product?.name ?: WHOLE_SECTION,
                        options = listOf(WHOLE_SECTION) + products.map { it.name },
                        modifier = Modifier.weight(1f).padding(start = 8.dp)
                    ) { index ->
                        product = products.getOrNull(index - 1)
                        resetField()
                    }
                }
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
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
                        modifier = Modifier.padding(start = 8.dp)
                    ) {
                        Text(if (editing == null) "Agregar" else "Guardar")
                    }
                }
                val inherited = if (product == null) emptyList()
                    else allNotes.filter { it.targetId == category?.id }.map { it.text }
                if (inherited.isNotEmpty()) {
                    Text(
                        "También salen las de la sección: ${inherited.joinToString(" · ")}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
                if (notes.isEmpty()) {
                    Text(
                        "Todavía no hay notas para ${product?.name ?: "esta sección"}.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 16.dp)
                    )
                } else {
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 220.dp).padding(top = 8.dp)) {
                        items(notes, key = { it }) { note ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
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
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Listo") } }
    )
}

@Composable
private fun Picker(label: String, options: List<String>, modifier: Modifier, onSelected: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Icon(Icons.Rounded.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEachIndexed { index, option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        open = false
                        onSelected(index)
                    }
                )
            }
        }
    }
}

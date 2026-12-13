package com.example.puntodeventa.ui.configuration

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
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.puntodeventa.data.repository.QuickNotesRepository
import kotlinx.coroutines.launch

/** Where the quick notes offered when taking an order are written, changed and deleted. */
@Composable
internal fun QuickNotesDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val repository = remember { QuickNotesRepository(context) }
    val notes by repository.notes.collectAsStateWithLifecycle(emptyList())
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<String?>(null) }

    fun save() {
        val note = text
        val replacing = editing
        if (note.isBlank()) return
        text = ""
        editing = null
        scope.launch { repository.add(note, replacing) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Notas rápidas") },
        text = {
            Column {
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
                    Button(onClick = ::save, enabled = text.isNotBlank(), modifier = Modifier.padding(start = 8.dp)) {
                        Text(if (editing == null) "Agregar" else "Guardar")
                    }
                }
                if (notes.isEmpty()) {
                    Text(
                        "Todavía no hay notas. Las que agregues aparecerán al tomar un pedido.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 16.dp)
                    )
                } else {
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 280.dp).padding(top = 8.dp)) {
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
                                    if (editing == note) {
                                        editing = null
                                        text = ""
                                    }
                                    scope.launch { repository.remove(note) }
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

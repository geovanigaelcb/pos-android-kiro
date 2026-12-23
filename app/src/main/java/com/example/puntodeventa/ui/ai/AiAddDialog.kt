package com.example.puntodeventa.ui.ai

import com.example.puntodeventa.ui.common.EmojiText
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import com.example.puntodeventa.ui.common.ConfirmDialog
import com.example.puntodeventa.ui.common.DialogHeader
import com.example.puntodeventa.ui.common.OptionTile
import com.example.puntodeventa.ui.common.StepSection
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.puntodeventa.data.ai.DraftGroup
import com.example.puntodeventa.data.ai.DraftOption
import com.example.puntodeventa.data.ai.DraftProduct
import com.example.puntodeventa.data.model.Pantry
import com.example.puntodeventa.data.repository.NewUnit
import com.example.puntodeventa.ui.inventory.InventoryEditor
import com.example.puntodeventa.data.ai.describeChanges
import com.example.puntodeventa.data.ai.parsePrice
import java.io.File

/** "Agregar con IA": capture text and photos, review what the model found, then add it to the menu. */
@Composable
fun AiAddDialog(viewModel: AiAddViewModel, menuId: String) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(state.savedCount) {
        state.savedCount?.let {
            Toast.makeText(context, "$it cambio(s) guardado(s)", Toast.LENGTH_LONG).show()
            viewModel.clearSavedCount()
        }
    }

    var cameraUri by rememberSaveable { mutableStateOf<String?>(null) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        if (taken) cameraUri?.let { viewModel.addPhotos(listOf(Uri.parse(it))) }
    }
    val gallery = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(MAX_PHOTOS)
    ) { viewModel.addPhotos(it) }

    if (!state.isOpen) return

    Dialog(
        onDismissRequest = viewModel::close,
        // Outside taps and Back must not throw away what the user is reviewing.
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = false,
            dismissOnBackPress = false
        )
    ) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().imePadding().padding(16.dp)) {
                DialogHeader(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "Agregar con IA",
                    subtitle = if (state.drafts.isNotEmpty()) "Revisa lo que entendió antes de guardar"
                        else "Cuéntale qué vendes o qué quieres cambiar",
                    onClose = viewModel::close,
                    actions = {
                        if (state.hasKey && !state.editingKey) TextButton(onClick = viewModel::editKey) { Text("Cambiar clave") }
                    }
                )
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

                when {
                    !state.hasKey || state.editingKey -> KeyForm(viewModel::saveKey)
                    state.drafts.isNotEmpty() -> Review(
                        drafts = state.drafts,
                        pantry = state.pantry,
                        onNewUnit = viewModel::addUnit,
                        busy = state.isBusy,
                        followUp = state.followUp,
                        onFollowUpChange = viewModel::setFollowUp,
                        onRefine = { viewModel.refine(menuId) },
                        onChange = viewModel::updateDraft,
                        onBack = viewModel::discardDrafts,
                        onSave = { viewModel.save(menuId) }
                    )
                    else -> Column(
                        Modifier.widthIn(max = 760.dp).fillMaxWidth().align(Alignment.CenterHorizontally)
                            .verticalScroll(rememberScrollState()).padding(top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        StepSection(number = 1, title = "Escríbelo como se lo dirías a alguien") {
                            OutlinedTextField(
                                value = state.text,
                                onValueChange = viewModel::setText,
                                label = { Text("Productos nuevos o cambios") },
                                placeholder = { Text("Ej. A todos los tacos agrega queso por 5 pesos y quita la cebolla") },
                                shape = RoundedCornerShape(16.dp),
                                minLines = 3,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        StepSection(number = 2, title = "Fotos (si quieres)", hint = "De tu menú o de tus productos") {
                            val canAdd = state.photos.size < MAX_PHOTOS && !state.isBusy
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OptionTile(
                                    Icons.Rounded.PhotoCamera, "Tomar foto", "Con la cámara",
                                    modifier = Modifier.weight(1f),
                                    enabled = canAdd,
                                    onClick = {
                                        val folder = File(context.cacheDir, "ai_photos").apply { mkdirs() }
                                        val file = File(folder, "foto_${System.currentTimeMillis()}.jpg")
                                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
                                        cameraUri = uri.toString()
                                        runCatching { camera.launch(uri) }.onFailure {
                                            Toast.makeText(context, "No se encontró una cámara", Toast.LENGTH_LONG).show()
                                        }
                                    }
                                )
                                OptionTile(
                                    Icons.Rounded.PhotoLibrary, "Elegir de galería", "Fotos ya tomadas",
                                    modifier = Modifier.weight(1f),
                                    enabled = canAdd,
                                    onClick = {
                                        gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                    }
                                )
                            }
                            state.photos.forEachIndexed { index, uri ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Foto ${index + 1} lista", Modifier.weight(1f))
                                    TextButton(onClick = { viewModel.removePhoto(uri) }) { Text("Quitar") }
                                }
                            }
                        }
                        Text(
                            "El texto y las fotos se envían a Google. En la capa gratuita puede usarlos para " +
                                "mejorar sus productos: no incluyas datos de clientes.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            enabled = !state.isBusy && (state.text.isNotBlank() || state.photos.isNotEmpty()),
                            onClick = { viewModel.generate(context, menuId) },
                            modifier = Modifier.fillMaxWidth().height(56.dp)
                        ) {
                            if (state.isBusy) CircularProgressIndicator(Modifier.padding(end = 8.dp).size(20.dp))
                            Text(if (state.isBusy) "Pensando…" else "Generar", style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
        }
    }
}
@Composable
private fun KeyForm(onSave: (String) -> Unit) {
    var key by remember { mutableStateOf("") }
    StepSection(number = 1, title = "Conecta la IA", modifier = Modifier.padding(top = 12.dp)) {
        Text("Pega tu clave de Gemini. Se crea gratis en aistudio.google.com/apikey y se guarda solo en esta tablet.")
        OutlinedTextField(
            value = key,
            onValueChange = { key = it },
            label = { Text("Clave de Gemini") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth()
        )
        Button(onClick = { onSave(key) }, enabled = key.isNotBlank()) { Text("Guardar clave") }
    }
}

@Composable
private fun Review(
    drafts: List<DraftProduct>,
    pantry: Pantry,
    onNewUnit: (NewUnit) -> Unit,
    busy: Boolean,
    followUp: String,
    onFollowUpChange: (String) -> Unit,
    onRefine: () -> Unit,
    onChange: (Int, DraftProduct) -> Unit,
    onBack: () -> Unit,
    onSave: () -> Unit
) {
    val selected = drafts.filter { it.include }
    val incomplete = selected.count { !it.isComplete }
    val deletions = selected.filter { it.delete }
    var confirmDelete by remember { mutableStateOf(false) }

    if (confirmDelete) ConfirmDialog(
        icon = Icons.Rounded.DeleteOutline,
        title = "¿Eliminar para siempre?",
        message = deletions.joinToString("\n") {
            if (it.deletesCategory) "• Categoría ${it.category} y todos sus productos" else "• ${it.name}"
        },
        confirmText = "Eliminar y guardar",
        onConfirm = { confirmDelete = false; onSave() },
        onDismiss = { confirmDelete = false },
        destructive = true
    )
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            itemsIndexed(drafts) { index, draft ->
                ProductReview(draft, pantry, onNewUnit) { if (!busy) onChange(index, it) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Field("Pídele más cambios a la IA", followUp, Modifier.weight(1f), onFollowUpChange)
            OutlinedButton(onClick = onRefine, enabled = !busy && followUp.isNotBlank()) {
                if (busy) CircularProgressIndicator(Modifier.padding(end = 8.dp).width(20.dp))
                Text(if (busy) "Pensando…" else "Aplicar con IA")
            }
        }
        if (incomplete > 0) {
            Text("Faltan precios o datos en $incomplete producto(s)", color = MaterialTheme.colorScheme.error)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onBack, enabled = !busy, modifier = Modifier.weight(1f).height(56.dp)) { Text("Volver") }
            Button(onClick = { if (deletions.isEmpty()) onSave() else confirmDelete = true }, enabled = !busy && selected.isNotEmpty() && incomplete == 0, modifier = Modifier.weight(2f).height(56.dp)) {
                Text("Guardar ${selected.size} cambio(s)")
            }
        }
    }
}

@Composable
private fun ProductReview(draft: DraftProduct, pantry: Pantry, onNewUnit: (NewUnit) -> Unit, onChange: (DraftProduct) -> Unit) {
    if (draft.delete) {
        Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = draft.include, onCheckedChange = { onChange(draft.copy(include = it)) })
                EmojiText(
                    if (draft.deletesCategory) "Categoría ${draft.category} y todos sus productos (se eliminará)"
                    else "${draft.emoji} ${draft.name} (se eliminará)",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
        return
    }
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = draft.include,
                    enabled = !draft.alreadyExists,
                    onCheckedChange = { onChange(draft.copy(include = it)) }
                )
                EmojiText(
                    "${draft.emoji} ${draft.name}" + when {
                        draft.existingId != null -> " (se modificará)"
                        draft.alreadyExists -> " (ya existe)"
                        else -> " (nuevo)"
                    },
                    style = MaterialTheme.typography.titleMedium
                )
            }
            draft.before?.let { before ->
                describeChanges(before, draft).forEach { Text("• $it", color = MaterialTheme.colorScheme.primary) }
            }
            if (!draft.include) return@Column
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field("Nombre", draft.name, Modifier.weight(2f)) { onChange(draft.copy(name = it)) }
                Field("Categoría", draft.category, Modifier.weight(2f)) { onChange(draft.copy(category = it)) }
                PriceField("Precio $", draft.price, required = true, Modifier.weight(1f)) {
                    onChange(draft.copy(price = it))
                }
            }
            Field("¿Qué tiene?", draft.description, Modifier.fillMaxWidth()) { onChange(draft.copy(description = it)) }

            draft.groups.forEachIndexed { groupIndex, group ->
                fun replace(updated: DraftGroup) = onChange(
                    draft.copy(groups = draft.groups.mapIndexed { i, old -> if (i == groupIndex) updated else old })
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Field("Grupo de opciones", group.name, Modifier.weight(1f)) { replace(group.copy(name = it)) }
                    FilterChip(selected = !group.multiple, onClick = { replace(group.copy(multiple = false)) }, label = { Text("Elegir una") })
                    FilterChip(selected = group.multiple, onClick = { replace(group.copy(multiple = true)) }, label = { Text("Varias") })
                    TextButton(onClick = { onChange(draft.copy(groups = draft.groups.filterIndexed { i, _ -> i != groupIndex })) }) {
                        Text("Quitar")
                    }
                }
                group.options.forEachIndexed { optionIndex, option ->
                    fun replaceOption(updated: DraftOption) = replace(
                        group.copy(options = group.options.mapIndexed { i, old -> if (i == optionIndex) updated else old })
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Field("Opción", option.name, Modifier.weight(3f)) { replaceOption(option.copy(name = it)) }
                        PriceField("Extra $", option.extraPrice, required = false, Modifier.weight(1f)) {
                            replaceOption(option.copy(extraPrice = it))
                        }
                        TextButton(onClick = { replace(group.copy(options = group.options.filterIndexed { i, _ -> i != optionIndex })) }) {
                            Text("Quitar")
                        }
                    }
                }
                TextButton(onClick = { replace(group.copy(options = group.options + DraftOption("", ""))) }) {
                    Text("Agregar opción")
                }
            }
            TextButton(onClick = {
                onChange(draft.copy(groups = draft.groups + DraftGroup("Extras", true, listOf(DraftOption("", "")))))
            }) { Text("Agregar grupo de extras") }

            FilterChip(
                selected = draft.sellsParts,
                onClick = { onChange(draft.copy(sellsParts = !draft.sellsParts)) },
                label = { Text("Se puede vender por partes (1/2, 1/4…)") }
            )
            Text("Inventario", style = MaterialTheme.typography.titleSmall)
            InventoryEditor(draft.inventory, pantry, { onChange(draft.copy(inventory = it)) }, onNewUnit, showError = true)
        }
    }
}

@Composable
private fun Field(label: String, value: String, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true, modifier = modifier)
}

@Composable
private fun PriceField(label: String, value: String, required: Boolean, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        isError = if (value.isBlank()) required else parsePrice(value) == null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier
    )
}

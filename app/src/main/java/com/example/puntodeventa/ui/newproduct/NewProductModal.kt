package com.example.puntodeventa.ui.newproduct

import com.example.puntodeventa.data.model.RentPer
import androidx.compose.material3.FilterChip
import com.example.puntodeventa.ui.inventory.UnitMenu
import com.example.puntodeventa.ui.inventory.QuantityField
import com.example.puntodeventa.data.model.parseQuantity
import com.example.puntodeventa.data.model.StockUnit
import com.example.puntodeventa.data.model.Gives
import com.example.puntodeventa.ui.common.EmojiText
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import com.example.puntodeventa.ui.common.DialogHeader
import com.example.puntodeventa.ui.common.StepSection
import com.example.puntodeventa.data.model.Pantry
import com.example.puntodeventa.data.model.StockMode
import com.example.puntodeventa.ui.common.FoldSection
import com.example.puntodeventa.ui.inventory.InventoryEditor
import androidx.compose.material3.Button
import com.example.puntodeventa.ui.common.AppSwitch
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import com.example.puntodeventa.ui.pos.calculateItemTotal
import com.example.puntodeventa.ui.pos.money
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.puntodeventa.data.model.Category
import com.example.puntodeventa.data.model.MenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.shape.RoundedCornerShape

// ── Field colors for modal-level fields (white background, green border) ──────

@Composable
private fun modalFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor      = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor    = MaterialTheme.colorScheme.primary,
    cursorColor             = MaterialTheme.colorScheme.onSurface,
    focusedLabelColor       = MaterialTheme.colorScheme.primary,
    unfocusedLabelColor     = MaterialTheme.colorScheme.onSurfaceVariant,
    focusedTextColor        = MaterialTheme.colorScheme.onSurface,
    unfocusedTextColor      = MaterialTheme.colorScheme.onSurface,
    focusedContainerColor   = MaterialTheme.colorScheme.surface,
    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
    errorBorderColor        = MaterialTheme.colorScheme.error,
    errorLabelColor         = MaterialTheme.colorScheme.error
)

// ── NewProductModal ───────────────────────────────────────────────────────────

/**
 * A [ModalBottomSheet] that presents the full "Nuevo Producto" form.
 *
 * Outer composable: collects [uiState] from [viewModel] internally and holds [sheetState]
 * and [scrollState] so they are stable with respect to field-level state changes. Any
 * field-level recomposition is scoped to [NewProductFormContent] and does NOT re-enter
 * the [ModalBottomSheet] container.
 *
 * All form state is owned by [viewModel]; this composable is stateless and routes
 * every user interaction back to the ViewModel. The sheet auto-dismisses when
 * [NewProductUiState.saveResult] transitions to [SaveResult.Success].
 *
 * Requirements: 1.1, 1.2, 1.3, 1.4, 1.5, 1.6, 2.1, 2.2, 3.1, 3.2, 3.3, 3.4, 4.6, 4.7,
 *               5.2, 5.3, 5.9, 9.1, 9.5, 9.6, 9.7, 9.8
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewProductModal(
    viewModel: NewProductViewModel,
    onDismiss: () -> Unit
) {
    // Collect uiState internally so the call site does not need to hold a reference to the
    // changing state. This prevents the caller's composable scope from recomposing on every
    // field change, isolating all recompositions to NewProductFormContent (Req 2.1, 2.2).
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    // Auto-dismiss when save succeeds (Req 9.5)
    // Coarse-grained — legitimately belongs in the outer composable.
    LaunchedEffect(uiState.saveResult) {
        if (uiState.saveResult is SaveResult.Success) onDismiss()
    }

    // Hoist sheetState here so it is stable with respect to uiState changes (Req 2.1, 2.2).
    // Suppress swipe-dismiss while saving (Req 1.4) — coarse-grained sheet-level concern.
    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { newVal ->
            if (uiState.isSaving) newVal != SheetValue.Hidden else true
        }
    )

    // Hoist scrollState here so scroll position survives field-level recompositions (Req 3.4).
    val scrollState = rememberScrollState()

    ModalBottomSheet(
        onDismissRequest = {
            if (!uiState.isSaving) onDismiss()
        },
        sheetState = sheetState,
        shape = RoundedCornerShape(
            topStart    = 28.dp,
            topEnd      = 28.dp,
            bottomStart = 0.dp,
            bottomEnd   = 0.dp
        ),
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = null   // custom header replaces the default handle (Req 1.2)
    ) {
        // Delegate all field-level content to the inner composable.
        // Recompositions triggered by uiState field changes are scoped here and do NOT
        // propagate back up to ModalBottomSheet.
        NewProductFormContent(
            uiState     = uiState,
            viewModel   = viewModel,
            scrollState = scrollState,
            onDismiss   = onDismiss
        )
    }
}

/**
 * Inner composable that contains all form fields for the "Nuevo Producto" sheet.
 *
 * Receives [scrollState] from the outer [NewProductModal] so that scroll position is
 * preserved across recompositions caused by field changes. Recompositions of this
 * composable do NOT re-enter the [ModalBottomSheet] container in the outer composable.
 *
 * Requirements: 2.1, 2.2, 3.1–3.4
 */
@Composable
private fun NewProductFormContent(
    uiState: NewProductUiState,
    viewModel: NewProductViewModel,
    scrollState: ScrollState,
    onDismiss: () -> Unit
) {
    val pantry by remember(viewModel) { viewModel.pantry }.collectAsStateWithLifecycle(Pantry())
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {

        DialogHeader(
            icon         = if (uiState.isEditMode) Icons.Default.Edit else Icons.Default.Add,
            title        = if (uiState.isEditMode) "Editar producto" else "Nuevo producto",
            subtitle     = "Solo el 1 y el 2 son necesarios",
            onClose      = { if (!uiState.isSaving) onDismiss() },
            closeEnabled = !uiState.isSaving
        )

        Spacer(Modifier.height(12.dp))

        // Only the steps scroll, so the save button is always in sight. (spec 24, Req 1.4)
        Column(Modifier.weight(1f, fill = false).verticalScroll(scrollState)) {

        StepSection(number = 1, title = "¿Qué vendes?", hint = "Elige un dibujo y ponle nombre y precio") {
        // ── Emoji picker (Req 2.1) ───────────────────────────────────────
        EmojiPickerButton(
            emoji           = uiState.emoji,
            expanded        = uiState.emojiPickerExpanded,
            onToggle        = { viewModel.toggleEmojiPicker() },
            onEmojiSelected = { viewModel.updateEmoji(it) }
        )

        Spacer(Modifier.height(12.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        // ── Name field (Req 3.1) ─────────────────────────────────────────
        OutlinedTextField(
            value          = uiState.name,
            onValueChange  = { viewModel.updateName(it) },
            label          = { Text("Nombre") },
            singleLine     = true,
            isError        = uiState.nameError != null,
            supportingText = uiState.nameError?.let { { Text(it) } },
            colors         = modalFieldColors(),
            modifier       = Modifier.weight(2f)
        )

        // ── Price field (Req 3.3) ────────────────────────────────────────
        OutlinedTextField(
            value           = uiState.priceText,
            onValueChange   = { viewModel.updatePriceText(it) },
            label           = { Text("Precio") },
            singleLine      = true,
            isError         = uiState.priceError != null,
            supportingText  = uiState.priceError?.let { { Text(it) } },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            colors          = modalFieldColors(),
            modifier        = Modifier.weight(1f)
        )

        // (spec 27, Req 3.1)
        OutlinedTextField(
            value           = uiState.costText,
            onValueChange   = viewModel::updateCostText,
            label           = { Text("Te cuesta") },
            singleLine      = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            colors          = modalFieldColors(),
            modifier        = Modifier.weight(1f)
        )
        }
        Text(
            "«Te cuesta» es opcional: sirve para ver tu ganancia. Si usa receta, déjalo vacío: se calcula con lo que cuestan sus ingredientes.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // (spec 31, Req 1.1)
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            QuantityField("¿Cuánto das en cada venta? (opcional)", uiState.givesText, Modifier.weight(1f), viewModel::updateGives)
            UnitMenu(StockUnit.of(uiState.givesUnit, pantry.units), pantry.units, viewModel::setGivesUnit)
        }
        val gives = parseQuantity(uiState.givesText)?.takeIf { it > 0 }?.let { Gives(it, StockUnit.of(uiState.givesUnit, pantry.units)) }
        Text(
            if (gives == null) "Por ejemplo 1 tonelada o 1 pieza. Se ve en Vender para saber qué estás dando."
            else "En Vender dirá: ${gives.text()}" + if (uiState.sellsParts) " · la mitad: ${gives.text(0.5)}" else "",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // (spec 30, Req 1.1)
        Row(
            Modifier.fillMaxWidth().toggleable(uiState.sellsParts, role = Role.Switch, onValueChange = viewModel::setSellsParts)
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("Se puede vender por partes", fontWeight = FontWeight.SemiBold)
                val half = uiState.priceText.toDoubleOrNull()?.takeIf { it > 0 }?.let { calculateItemTotal(it, emptyList(), 0.5) }
                Text(
                    if (half == null) "Por ejemplo la mitad, 1/4 o 1.5; el precio se calcula solo"
                    else "La mitad costaría ${money(half)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AppSwitch(uiState.sellsParts, onCheckedChange = null)
        }

        // (spec 34, Req 3.1)
        val rentPer = uiState.rentPer
        Row(
            Modifier.fillMaxWidth().toggleable(rentPer != null, role = Role.Switch) {
                viewModel.setRentPer(if (it) RentPer.DAY else null)
            }.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("Se renta", fontWeight = FontWeight.SemiBold)
                Text(
                    if (rentPer == null) "Para lo que prestas y te regresan, como una revolvedora"
                    else "El precio de arriba es por ${rentPer.one}. Verás quién lo tiene en Rentas.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AppSwitch(rentPer != null, onCheckedChange = null)
        }
        if (rentPer != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RentPer.entries.forEach { per ->
                    FilterChip(per == rentPer, { viewModel.setRentPer(per) }, { Text("Por ${per.one}") })
                }
            }
        }

        // ── Description field (Req 3.2) ──────────────────────────────────
        OutlinedTextField(
            value         = uiState.description,
            onValueChange = { viewModel.updateDescription(it) },
            label         = { Text("Descripción (opcional)") },
            colors        = modalFieldColors(),
            modifier      = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(8.dp))

        }

        Spacer(Modifier.height(12.dp))

        StepSection(number = 2, title = "¿Dónde se muestra?", hint = "La categoría es el botón donde lo encontrarás al vender") {

        // ── Menu dropdown (Req 4.6, 4.7) ────────────────────────────────
        MenuDropdown(
            menus          = uiState.menus,
            selectedMenu   = uiState.selectedMenu,
            onMenuSelected = { viewModel.selectMenu(it) }
        )

        Spacer(Modifier.height(8.dp))

        // ── Category dropdown with inline creation (Req 5.2, 5.3, 5.9) ──
        CategoryDropdown(
            categories              = uiState.categories,
            selectedCategory        = uiState.selectedCategory,
            menuSelected            = uiState.selectedMenu != null,
            categoryError           = uiState.categoryError,
            showInlineCreation      = uiState.showInlineCategoryCreation,
            newCategoryName         = uiState.newCategoryName,
            newCategoryNameError    = uiState.newCategoryNameError,
            onCategorySelected      = { viewModel.selectCategory(it) },
            onStartInlineCreation   = { viewModel.startInlineCategoryCreation() },
            onInlineNameChange      = { viewModel.updateInlineCategoryName(it) },
            onSaveInlineCategory    = { viewModel.submitNewCategory() },
            onCancelInlineCategory  = { viewModel.cancelNewCategory() }
        )

        Spacer(Modifier.height(16.dp))

        }

        Spacer(Modifier.height(12.dp))

        FoldSection(
            number    = 3,
            title     = "Extras y opciones",
            summary   = if (uiState.groups.isEmpty()) "Opcional: por ejemplo «Sin cebolla» o «Queso extra +5»"
                        else uiState.groups.joinToString { "${it.groupName.ifBlank { "Sin nombre" }} (${it.options.size})" },
            forceOpen = uiState.groups.any { group ->
                group.groupNameError != null || group.options.any { it.optionNameError != null || it.optionPriceError != null || it.useError }
            }
        ) {
        // ── Group cards, keyed by stable draftId (Req 10.2) ─────────────
        uiState.groups.forEachIndexed { index, group ->
            androidx.compose.runtime.key(group.draftId) {
                GroupCard(
                    group                 = group,
                    groupIndex            = index,
                    onGroupNameChange     = { viewModel.updateGroupName(index, it) },
                    onSelectionTypeChange = { viewModel.updateGroupSelectionType(index, it) },
                    onRemoveGroup         = { viewModel.removeGroup(index) },
                    onAddOption           = { viewModel.addOption(index) },
                    onOptionNameChange    = { optIdx, name -> viewModel.updateOptionName(index, optIdx, name) },
                    onOptionPriceChange   = { optIdx, price -> viewModel.updateOptionExtraPrice(index, optIdx, price) },
                    onRemoveOption        = { optIdx -> viewModel.removeOption(index, optIdx) },
                    pantry                = pantry,
                    onOptionUseChange     = { optIdx, use -> viewModel.updateOptionUse(index, optIdx, use) }
                )
                Spacer(Modifier.height(8.dp))
            }
        }

        // ── "+ Grupo" button (Req 6.1) ───────────────────────────────────
        OutlinedButton(
            onClick  = { viewModel.addGroup() },
            border   = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("+ Agregar grupo de opciones", color = MaterialTheme.colorScheme.primary)
        }
        }

        Spacer(Modifier.height(12.dp))

        // (spec 21, Req 1)
        FoldSection(
            number    = 4,
            title     = "Inventario",
            summary   = if (uiState.inventory.mode == StockMode.NONE) "Opcional: lleva la cuenta de cuántos te quedan"
                        else uiState.inventory.summary,
            forceOpen = uiState.inventoryError
        ) {
            InventoryEditor(
                draft = uiState.inventory,
                pantry = pantry,
                onChange = viewModel::updateInventory,
                onNewUnit = viewModel::addUnit,
                showError = uiState.inventoryError
            )
        }

        }

        Spacer(Modifier.height(12.dp))

        // ── Global error text (Req 9.6) ──────────────────────────────────
        if (uiState.error != null) {
            Text(
                text     = uiState.error,
                color    = MaterialTheme.colorScheme.error,
                fontSize = 13.sp
            )
            Spacer(Modifier.height(8.dp))
        }

        // ── Bottom action row: "Cancelar" + "Crear producto" ─────────────
        Row(
            modifier              = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Cancelar — resets state and dismisses (Req 9.8)
            OutlinedButton(
                onClick  = { onDismiss() },
                enabled  = !uiState.isSaving,
                modifier = Modifier.weight(1f).height(56.dp)
            ) {
                Text("Cancelar")
            }

            // Crear producto — shows spinner while saving (Req 9.7)
            Button(
                onClick  = { viewModel.save() },
                enabled  = !uiState.isSaving,
                modifier = Modifier.weight(2f).height(56.dp)
            ) {
                if (uiState.isSaving) {
                    CircularProgressIndicator(
                        modifier    = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color       = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Text(if (uiState.isEditMode) "Guardar" else "Crear producto")
                }
            }
        }

        // Extra bottom padding so the action row doesn't sit flush against
        // the system navigation bar on edge-to-edge devices
        Spacer(Modifier.height(16.dp))
    }
}

// ── Menu dropdown ─────────────────────────────────────────────────────────────

/**
 * An [ExposedDropdownMenuBox] that lists all available [MenuItem]s.
 *
 * When [menus] is empty the field is disabled and shows the placeholder text
 * "Sin menús disponibles" (Req 4.6, 4.7).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MenuDropdown(
    menus: List<MenuItem>,
    selectedMenu: MenuItem?,
    onMenuSelected: (MenuItem) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    val isEmpty = menus.isEmpty()

    ExposedDropdownMenuBox(
        expanded         = if (isEmpty) false else expanded,
        onExpandedChange = { if (!isEmpty) expanded = !expanded },
        modifier         = modifier.fillMaxWidth()
    ) {
        OutlinedTextField(
            value         = if (isEmpty) "Sin menús disponibles" else selectedMenu?.name ?: "",
            onValueChange = {},
            readOnly      = true,
            enabled       = !isEmpty,
            label         = { Text("Menú") },
            trailingIcon  = {
                if (!isEmpty) ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
            },
            colors        = modalFieldColors(),
            modifier      = Modifier
                .fillMaxWidth()
                .menuAnchor()
        )

        if (!isEmpty) {
            ExposedDropdownMenu(
                expanded         = expanded,
                onDismissRequest = { expanded = false }
            ) {
                menus.forEach { menu ->
                    DropdownMenuItem(
                        text    = { Text(menu.name) },
                        onClick = {
                            onMenuSelected(menu)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}

// ── Category dropdown with inline creation ────────────────────────────────────

/**
 * An [ExposedDropdownMenuBox] that lists all [Category]s for the selected menu, with
 * a special "+ Nueva categoría..." entry at the bottom rendered in secondary color.
 *
 * When [menuSelected] is false the dropdown is disabled (Req 5.9).
 * [showInlineCreation] toggles an inline creation sub-form (Req 5.3).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryDropdown(
    categories: List<Category>,
    selectedCategory: Category?,
    menuSelected: Boolean,
    categoryError: String?,
    showInlineCreation: Boolean,
    newCategoryName: String,
    newCategoryNameError: String?,
    onCategorySelected: (Category) -> Unit,
    onStartInlineCreation: () -> Unit,
    onInlineNameChange: (String) -> Unit,
    onSaveInlineCategory: () -> Unit,
    onCancelInlineCategory: () -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth()) {
        ExposedDropdownMenuBox(
            expanded         = if (!menuSelected) false else expanded,
            onExpandedChange = { if (menuSelected) expanded = !expanded },
            modifier         = Modifier.fillMaxWidth()
        ) {
            OutlinedTextField(
                value          = selectedCategory?.name ?: "",
                leadingIcon    = selectedCategory?.emoji?.takeIf { it.isNotBlank() }?.let { { EmojiText(it, fontSize = 20.sp) } },
                onValueChange  = {},
                readOnly       = true,
                enabled        = menuSelected,
                label          = { Text("Categoría") },
                isError        = categoryError != null,
                supportingText = categoryError?.let { { Text(it) } },
                trailingIcon   = {
                    if (menuSelected) ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
                },
                colors         = modalFieldColors(),
                modifier       = Modifier
                    .fillMaxWidth()
                    .menuAnchor()
            )

            if (menuSelected) {
                ExposedDropdownMenu(
                    expanded         = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    // Existing categories
                    categories.forEach { category ->
                        DropdownMenuItem(
                            text    = { EmojiText(category.label) },
                            onClick = {
                                onCategorySelected(category)
                                expanded = false
                            }
                        )
                    }

                    // Special entry: "+ Nueva categoría..." in secondary color (Req 5.2)
                    DropdownMenuItem(
                        text    = {
                            Text(
                                text  = "+ Nueva categoría...",
                                color = MaterialTheme.colorScheme.secondary
                            )
                        },
                        onClick = {
                            onStartInlineCreation()
                            expanded = false
                        }
                    )
                }
            }
        }

        // ── Inline category creation form (Req 5.3) ──────────────────────────
        if (showInlineCreation) {
            Spacer(Modifier.height(8.dp))

            OutlinedTextField(
                value          = newCategoryName,
                onValueChange  = { onInlineNameChange(it) },
                label          = { Text("Nombre de la nueva categoría") },
                singleLine     = true,
                isError        = newCategoryNameError != null,
                supportingText = newCategoryNameError?.let { { Text(it) } },
                colors         = modalFieldColors(),
                modifier       = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(4.dp))

            Row(
                modifier              = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment     = Alignment.CenterVertically
            ) {
                Button(
                    onClick  = onSaveInlineCategory,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Guardar categoría")
                }

                TextButton(
                    onClick  = onCancelInlineCategory,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Cancelar", color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

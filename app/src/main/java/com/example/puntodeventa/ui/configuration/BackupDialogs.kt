package com.example.puntodeventa.ui.configuration

import androidx.compose.foundation.layout.Arrangement
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Restore
import com.example.puntodeventa.ui.common.AppDialog
import com.example.puntodeventa.ui.common.ConfirmDialog
import com.example.puntodeventa.ui.common.DialogHeader
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.material3.MaterialTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Upload
import com.example.puntodeventa.ui.common.OptionTile

/** Says what the last action did, once. */
@Composable
internal fun ConfigurationMessages(viewModel: ConfigurationViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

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
}

/** Saves the products to a file, brings them back, or edits them by hand. */
@Composable
fun BackupDialogs(viewModel: ConfigurationViewModel, onDismiss: () -> Unit) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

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

    ConfigurationMessages(viewModel)

    val busy = uiState.isExporting || uiState.isImporting
    AppDialog(onDismiss = onDismiss) {
        DialogHeader(
            icon = Icons.Rounded.Save,
            title = "Copia de seguridad",
            subtitle = if (busy) "Trabajando…" else "De tus productos, categorías, extras e inventario. No incluye las ventas.",
            onClose = onDismiss
        )
        OptionTile(Icons.Rounded.Upload, "Guardar copia", "Crea un archivo con todos tus productos", {
            val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            viewModel.exportCatalog()
            exportLauncher.launch("catalogo_$timestamp.json")
        }, enabled = !busy)
        OptionTile(Icons.Rounded.Restore, "Recuperar copia", "Carga un archivo guardado y reemplaza lo que hay", {
            importLauncher.launch(arrayOf("application/json", "*/*"))
        }, enabled = !busy)
        OptionTile(Icons.Rounded.Code, "Editar a mano", "Para usuarios avanzados", viewModel::openJsonEditor, enabled = !busy)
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

package com.example.puntodeventa.ui.printer

import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.puntodeventa.data.repository.PrinterPreferencesRepository
import com.example.puntodeventa.ui.common.ConfirmDialog
import com.example.puntodeventa.ui.common.IconBadge
import com.example.puntodeventa.ui.pos.CategoryChip

private const val ACCESS_LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"

@Composable
fun PrinterScreen(
    viewModel: PrinterConfigViewModel = run {
        val context = LocalContext.current
        viewModel(factory = PrinterConfigViewModel.Factory(PrinterPreferencesRepository(context)))
    }
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }
    val draft = state.draft

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) viewModel.discoverPrinters()
        else viewModel.reportError("Se necesita permiso de red local para buscar impresoras")
    }

    val requestDiscovery: () -> Unit = {
        if (Build.VERSION.SDK_INT < 37 ||
            ContextCompat.checkSelfPermission(context, ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED
        ) {
            viewModel.discoverPrinters()
        } else {
            permissionLauncher.launch(ACCESS_LOCAL_NETWORK)
        }
    }

    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column {
            Text(
                "Impresora",
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                "Conecta la impresora de tickets por Wi-Fi",
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(state.printers, key = { it.id }) { printer ->
                CategoryChip(
                    label = if (printer.isActive) printer.name else "${printer.name} (apagada)",
                    selected = printer.id == state.selectedPrinterId,
                    onClick = { viewModel.selectPrinter(printer.id) }
                )
            }
            item {
                CategoryChip(label = "+ Agregar otra", selected = state.isAdding, onClick = viewModel::startAdd)
            }
        }

        // The result of the last thing done stays visible instead of vanishing with a snackbar.
        val error = state.errorMessage
        val status = state.statusMessage
        if (error != null) {
            Banner(Icons.Rounded.Error, error, MaterialTheme.colorScheme.error)
        } else if (status != null) {
            Banner(
                if (state.connectionStatus == ConnectionStatus.Connected) Icons.Rounded.CheckCircle else Icons.Rounded.Wifi,
                status,
                MaterialTheme.colorScheme.primary
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Card(Icons.Rounded.Wifi, "Conexión", Modifier.weight(1.3f)) {
                FilledTonalButton(
                    onClick = requestDiscovery,
                    enabled = !state.isDiscovering,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (state.isDiscovering) {
                        CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text("Buscando…", Modifier.padding(start = 8.dp))
                    } else {
                        Icon(Icons.Rounded.Search, contentDescription = null)
                        Text("Buscar impresoras en mi red", Modifier.padding(start = 8.dp))
                    }
                }
                state.discoveredIps.forEach { ip ->
                    OutlinedButton(
                        onClick = { viewModel.selectDiscoveredIp(ip) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Usar $ip") }
                }
                OutlinedTextField(
                    value = draft.name,
                    onValueChange = viewModel::updateName,
                    label = { Text("Nombre") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = draft.ipAddress,
                        onValueChange = viewModel::updateIpAddress,
                        label = { Text("Dirección IP") },
                        placeholder = { Text("192.168.1.100") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(2f)
                    )
                    OutlinedTextField(
                        value = state.portInput,
                        onValueChange = viewModel::updatePort,
                        label = { Text("Puerto") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Card(Icons.Rounded.Print, "Papel", Modifier.weight(1f)) {
                Text("Ancho del rollo", fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(58, 80).forEach { size ->
                        CategoryChip(
                            label = "$size mm",
                            selected = draft.paperSize == size,
                            onClick = { viewModel.updatePaperSize(size) }
                        )
                    }
                }
                SwitchRow("Cortar el papel solo", draft.autoCut, viewModel::updateAutoCut)
                SwitchRow("Usar esta impresora", draft.isActive) { active ->
                    viewModel.updateActive(active)
                    state.selectedPrinterId?.let { viewModel.togglePrinterActive(it, active) }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FilledTonalButton(
                onClick = viewModel::testPrinter,
                enabled = !state.isLoading,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Rounded.Print, contentDescription = null)
                Text("Imprimir prueba", Modifier.padding(start = 8.dp))
            }
            Button(onClick = viewModel::savePrinter, modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.Save, contentDescription = null)
                Text("Guardar", Modifier.padding(start = 8.dp))
            }
            if (state.selectedPrinterId != null) {
                FilledTonalButton(onClick = { confirmDelete = true }) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Eliminar impresora")
                }
            }
        }
    }

    val selectedId = state.selectedPrinterId
    if (confirmDelete && selectedId != null) {
        ConfirmDialog(
            icon = Icons.Rounded.Delete,
            title = "¿Eliminar impresora?",
            message = "Se quitará «${draft.name}» de la lista.",
            confirmText = "Eliminar",
            destructive = true,
            onConfirm = {
                viewModel.deletePrinter(selectedId)
                confirmDelete = false
            },
            onDismiss = { confirmDelete = false }
        )
    }
}

@Composable
private fun Card(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface, modifier = modifier) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(icon)
                Text(title, Modifier.padding(start = 10.dp), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            }
            content()
        }
    }
}

@Composable
private fun Banner(icon: ImageVector, text: String, tint: Color) {
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = tint)
            Text(text, Modifier.padding(start = 10.dp), color = tint, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

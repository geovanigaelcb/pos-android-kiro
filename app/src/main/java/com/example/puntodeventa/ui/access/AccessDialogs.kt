package com.example.puntodeventa.ui.access

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.example.puntodeventa.ui.common.AppSwitch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.puntodeventa.data.repository.AccessRepository
import com.example.puntodeventa.data.repository.Area
import com.example.puntodeventa.ui.common.AppDialog
import com.example.puntodeventa.ui.common.DialogHeader
import com.example.puntodeventa.ui.common.StepSection
import com.example.puntodeventa.ui.inventory.DialogActions

/** Asks for the administrator's password before opening [label]. */
@Composable
internal fun PasswordDialog(label: String, error: String?, onSubmit: (String) -> Unit, onDismiss: () -> Unit) {
    var password by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AppDialog(onDismiss = onDismiss, wide = 480) {
        DialogHeader(Icons.Rounded.Lock, label, "Pide la contraseña del administrador", onDismiss)
        PasswordField("Contraseña", password, Modifier.focusRequester(focus), error, { onSubmit(password) }) { password = it }
        DialogActions("Entrar", password.isNotEmpty(), onDismiss) { onSubmit(password) }
    }
}

/** The administrator says what stays free and what asks for the password, and changes it. (spec 23, Req 1.1) */
@Composable
internal fun PermissionsDialog(
    state: AccessState,
    onLock: (Area, Boolean) -> Unit,
    onChangePassword: (String, String) -> String?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    AppDialog(onDismiss = onDismiss, wide = 760, dismissOnOutside = false) {
        DialogHeader(
            Icons.Rounded.Lock,
            "Contraseña y permisos",
            "Los cambios se guardan al momento",
            onDismiss
        )
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            StepSection(
                1,
                "Cambiar la contraseña",
                hint = if (state.usesDefault) "Sigues usando la de fábrica (${AccessRepository.DEFAULT_PASSWORD}). Cámbiala por una tuya."
                else "Apúntala en un lugar seguro: la app no la puede recordar por ti."
            ) {
                var password by remember { mutableStateOf("") }
                var again by remember { mutableStateOf("") }
                var error by remember { mutableStateOf<String?>(null) }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PasswordField("Contraseña nueva", password, Modifier.weight(1f), error) {
                        password = it
                        error = null
                    }
                    PasswordField("Escríbela otra vez", again, Modifier.weight(1f), null) {
                        again = it
                        error = null
                    }
                }
                Button(
                    enabled = password.isNotEmpty() && again.isNotEmpty(),
                    onClick = {
                        error = onChangePassword(password, again)
                        if (error == null) {
                            password = ""
                            again = ""
                            Toast.makeText(context, "Contraseña cambiada", Toast.LENGTH_LONG).show()
                        }
                    }
                ) { Text("Cambiar contraseña") }
            }
            StepSection(2, "¿Qué pide contraseña?", hint = "Encendido: solo entra quien la sepa. Vender siempre está libre.") {
                Area.entries.forEach { area ->
                    val locked = area in state.locked
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(area.label, fontWeight = FontWeight.Bold)
                            Text(
                                area.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            if (locked) "Pide contraseña" else "Libre",
                            color = if (locked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        )
                        AppSwitch(
                            locked,
                            { onLock(area, it) },
                            Modifier.semantics { contentDescription = "${area.label} pide contraseña" }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PasswordField(
    label: String,
    value: String,
    modifier: Modifier,
    error: String?,
    onDone: (() -> Unit)? = null,
    onChange: (String) -> Unit
) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.take(AccessRepository.MAX_LENGTH)) },
        label = { Text(label) },
        singleLine = true,
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            imeAction = if (onDone != null) ImeAction.Done else ImeAction.Next
        ),
        keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = if (visible) "Ocultar" else "Mostrar"
                )
            }
        },
        modifier = modifier.fillMaxWidth()
    )
}

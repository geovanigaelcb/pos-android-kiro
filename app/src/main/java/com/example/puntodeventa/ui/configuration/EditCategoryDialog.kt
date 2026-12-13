package com.example.puntodeventa.ui.configuration

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.puntodeventa.data.model.Category
import com.example.puntodeventa.ui.common.AppDialog
import com.example.puntodeventa.ui.common.DialogHeader
import com.example.puntodeventa.ui.common.typedEmoji
import com.example.puntodeventa.ui.newproduct.EMOJI_LIST

/**
 * Changes the name and the emoji of a category. The emoji can be typed with the keyboard or picked.
 *
 * @param onSave Returns what is wrong, or null when it was accepted.
 */
@Composable
internal fun EditCategoryDialog(
    category: Category,
    onSave: (name: String, emoji: String) -> String?,
    onDismiss: () -> Unit
) {
    var name by rememberSaveable(category.id) { mutableStateOf(category.name) }
    var emoji by rememberSaveable(category.id) { mutableStateOf(category.emoji) }
    var error by rememberSaveable(category.id) { mutableStateOf<String?>(null) }

    AppDialog(onDismiss = onDismiss, wide = 620, dismissOnOutside = false) {
        DialogHeader(
            icon = Icons.Rounded.Edit,
            title = "Editar categoría",
            subtitle = "Escribe un emoji con tu teclado o elige uno de abajo",
            onClose = onDismiss
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                value = emoji,
                onValueChange = { emoji = typedEmoji(it, emoji) },
                label = { Text("Emoji") },
                singleLine = true,
                textStyle = TextStyle(fontSize = 24.sp, textAlign = TextAlign.Center),
                modifier = Modifier.width(110.dp)
            )
            OutlinedTextField(
                value = name,
                onValueChange = {
                    if (it.length <= MAX_CATEGORY_NAME) name = it
                    error = null
                },
                label = { Text("Nombre") },
                singleLine = true,
                isError = error != null,
                supportingText = error?.let { { Text(it) } },
                modifier = Modifier.weight(1f)
            )
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(52.dp),
            modifier = Modifier.fillMaxWidth().weight(1f, fill = false).heightIn(max = 230.dp)
        ) {
            items(EMOJI_LIST) { item ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (item == emoji) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                    modifier = Modifier.size(52.dp).clickable { emoji = item }
                ) {
                    Box(contentAlignment = Alignment.Center) { Text(item, fontSize = 26.sp) }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(
                onClick = { emoji = "" },
                enabled = emoji.isNotEmpty(),
                modifier = Modifier.weight(1f).height(56.dp)
            ) { Text("Sin emoji") }
            Button(
                onClick = {
                    error = onSave(name, emoji)
                    if (error == null) onDismiss()
                },
                modifier = Modifier.weight(2f).height(56.dp)
            ) { Text("Guardar") }
        }
    }
}

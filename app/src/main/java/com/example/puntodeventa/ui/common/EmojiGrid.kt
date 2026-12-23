package com.example.puntodeventa.ui.common

import android.graphics.Paint
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.puntodeventa.data.model.Drawing

/** Only what this tablet can draw. (spec 31, Req 3.5) */
private val AVAILABLE: List<EmojiGroup> by lazy {
    val paint = Paint()
    EMOJI_GROUPS.map { group ->
        group.copy(choices = group.choices.filter { Drawing.of(it.emoji.first()) != null || paint.hasGlyph(it.emoji) })
    }
}

/** The one place to choose a picture, for products, categories and menus. (spec 31, Req 3.4) */
@Composable
fun EmojiGrid(selected: String, onSelected: (String) -> Unit, modifier: Modifier = Modifier, height: Dp = 300.dp) {
    var query by rememberSaveable { mutableStateOf("") }
    val groups = remember(query) { searchEmojis(query, AVAILABLE) }
    Column(modifier) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it.take(30) },
            placeholder = { Text("Buscar: cemento, camión, taco…") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                    Icon(Icons.Rounded.Close, contentDescription = "Borrar búsqueda")
                }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        LazyVerticalGrid(columns = GridCells.Adaptive(52.dp), modifier = Modifier.fillMaxWidth().height(height).padding(top = 6.dp)) {
            if (groups.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                Text("No hay ninguno con ese nombre", Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            groups.forEach { group ->
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        group.name,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(start = 6.dp, top = 8.dp, bottom = 4.dp)
                    )
                }
                items(group.choices) { choice ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (choice.emoji == selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                        modifier = Modifier.size(52.dp).clickable { onSelected(choice.emoji) }
                            .semantics { contentDescription = choice.words }
                    ) {
                        Box(contentAlignment = Alignment.Center) { EmojiText(choice.emoji, fontSize = 28.sp) }
                    }
                }
            }
        }
    }
}

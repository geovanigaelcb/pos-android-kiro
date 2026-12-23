package com.example.puntodeventa.ui.newproduct

import com.example.puntodeventa.ui.common.EmojiGrid
import com.example.puntodeventa.ui.common.EmojiText
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material3.MaterialTheme

/**
 * A button that displays the currently selected emoji and a chevron indicating
 * whether the emoji grid is expanded. When [expanded] is true, an [AnimatedVisibility]
 * block shows the [EmojiGrid].
 *
 * Requirements: 2.1, 2.2, 2.3
 *
 * @param emoji           The currently selected emoji string (never blank).
 * @param expanded        Whether the emoji picker grid is currently visible.
 * @param onToggle        Called when the button is tapped to open/close the grid.
 * @param onEmojiSelected Called with the tapped emoji string when the user picks one.
 * @param modifier        Optional [Modifier] applied to the outermost layout.
 */
@Composable
fun EmojiPickerButton(
    emoji: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    onEmojiSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    // Outer column so the grid sits directly below the button
    androidx.compose.foundation.layout.Column(modifier = modifier) {

        // ── Toggle button ──────────────────────────────────────────────────
        OutlinedButton(
            onClick = onToggle,
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = MaterialTheme.colorScheme.onSurface
            ),
            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Current emoji
                EmojiText(
                    text = emoji,
                    fontSize = 26.sp
                )
                // Chevron — up when expanded, down when collapsed (Req 2.2, 2.3)
                Icon(
                    imageVector = if (expanded) Icons.Default.KeyboardArrowUp
                                  else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (expanded) "Cerrar selector de emoji"
                                         else "Abrir selector de emoji",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }

        // ── Animated emoji grid ────────────────────────────────────────────
        AnimatedVisibility(visible = expanded) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
            ) {
                EmojiGrid(emoji, onEmojiSelected, Modifier.padding(8.dp))
            }
        }
    }
}

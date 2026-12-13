package com.example.puntodeventa.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** A theme shown as a tiny version of the point of sale painted with its own colors. */
@Composable
fun ThemeCard(
    theme: AppTheme,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(20.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surface,
        border = if (isSelected) BorderStroke(3.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = modifier.fillMaxWidth().clip(shape).clickable(onClick = onClick)
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MiniScreen(theme.toColorScheme())
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    theme.displayName,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (isSelected) {
                    Icon(
                        Icons.Filled.CheckCircle,
                        contentDescription = "Tema seleccionado",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

/** Side rail, three products and the pay button. */
@Composable
private fun MiniScreen(colors: ColorScheme) {
    Row(
        Modifier.fillMaxWidth().height(110.dp).clip(RoundedCornerShape(12.dp)).background(colors.background)
    ) {
        Column(
            Modifier.width(22.dp).fillMaxHeight().background(colors.surface),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)
        ) {
            repeat(3) { Dot(if (it == 0) colors.primary else colors.onSurfaceVariant) }
        }
        Column(Modifier.weight(1f).padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Line(colors.onBackground, 56)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(3) {
                    Column(
                        Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(8.dp))
                            .background(colors.surface).padding(6.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Line(colors.onSurface, 24)
                        Line(colors.primary, 16)
                    }
                }
            }
            Box(
                Modifier.fillMaxWidth().height(22.dp).clip(RoundedCornerShape(50)).background(colors.primary),
                contentAlignment = Alignment.Center
            ) {
                Line(colors.onPrimary, 36)
            }
        }
    }
}

@Composable
private fun Dot(color: Color) {
    Box(Modifier.size(10.dp).clip(RoundedCornerShape(50)).background(color))
}

@Composable
private fun Line(color: Color, length: Int) {
    Box(Modifier.width(length.dp).height(6.dp).clip(RoundedCornerShape(50)).background(color))
}

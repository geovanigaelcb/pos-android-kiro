package com.example.puntodeventa.ui.tickets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.puntodeventa.ui.pos.CategoryChip
import com.example.puntodeventa.ui.stats.TimeFilter

/** Screen title and the number the next printed ticket will carry. */
@Composable
fun TicketHistoryTopBar(nextNumber: Int?, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            "Tickets",
            fontSize = 26.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            nextNumber?.let { "El siguiente ticket es el #${it.toString().padStart(3, '0')}" }
                ?: "Consulta y vuelve a imprimir",
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}

@Composable
fun TicketFilters(selected: TimeFilter, onFilterChange: (TimeFilter) -> Unit) {
    LazyRow(
        Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(TimeFilter.entries.toList()) { filter ->
            CategoryChip(
                label = if (filter == TimeFilter.CUSTOM) "Elegir fechas" else filter.label,
                selected = filter == selected,
                onClick = { onFilterChange(filter) }
            )
        }
    }
}

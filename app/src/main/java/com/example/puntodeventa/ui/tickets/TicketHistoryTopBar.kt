package com.example.puntodeventa.ui.tickets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.puntodeventa.ui.pos.CategoryChip
import com.example.puntodeventa.ui.stats.TimeFilter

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

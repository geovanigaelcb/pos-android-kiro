package com.example.puntodeventa.ui.theme

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import com.example.puntodeventa.ui.common.ScreenHeader
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.puntodeventa.data.repository.UiScaleRepository

/**
 * Screen that displays available themes in a 2-column grid.
 * Accessible from the Settings area via "Apariencia" navigation.
 *
 * @param currentTheme The currently active [AppTheme].
 * @param onThemeSelected Callback invoked when the user taps a theme card.
 * @param uiScale Size of the whole app, in percent.
 */
@Composable
fun ThemeSelectorScreen(
    currentTheme: AppTheme,
    onThemeSelected: (AppTheme) -> Unit,
    modifier: Modifier = Modifier,
    uiScale: Int = UiScaleRepository.NORMAL,
    onUiScaleChange: (Int) -> Unit = {},
    onBack: (() -> Unit)? = null
) {
    // Adaptive columns keep the grid elegant as the theme catalog grows:
    // ~2 columns on phones, more on wider POS/tablet screens. The list scrolls
    // vertically so any number of themes fits comfortably.
    Column(modifier.fillMaxSize()) {
    ScreenHeader("Apariencia", "Toca un estilo y la app cambia al momento", onBack = onBack)
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 280.dp),
        modifier = Modifier.weight(1f),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) { UiScaleCard(uiScale, onUiScaleChange) }
        // One ThemeCard per AppTheme entry
        items(AppTheme.entries.toList()) { theme ->
            ThemeCard(
                theme = theme,
                isSelected = theme == currentTheme,
                onClick = { onThemeSelected(theme) }
            )
        }
    }
    }
}

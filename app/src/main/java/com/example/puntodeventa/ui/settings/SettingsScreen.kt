package com.example.puntodeventa.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PriceChange
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.puntodeventa.data.repository.Area
import com.example.puntodeventa.ui.common.IconBadge
import com.example.puntodeventa.ui.common.ScreenHeader

/** [area] is null for the permissions, which always ask. */
enum class Setting(val icon: ImageVector, val title: String, val detail: String, val area: Area?) {
    PRINTER(Icons.Rounded.Print, "Impresora", "Conectarla, elegir el papel e imprimir una prueba", Area.PRINTER),
    PRINTING(Icons.Rounded.Receipt, "Imprimir al cobrar", "Con o sin ticket, y qué hacer si la impresora no responde", Area.PRINTER),
    TICKETS(Icons.Rounded.Edit, "Diseño de los tickets", "Textos, tamaño de letra y símbolos", Area.TICKET_DESIGN),
    PROMOTIONS(Icons.Rounded.LocalOffer, "Promociones", "2x1, porcentajes y pesos menos, por día o por producto", Area.SALES),
    SERVICE(Icons.Rounded.Restaurant, "Aquí o para llevar", "Pregunta al cobrar si es para comer aquí, llevar o a domicilio", Area.SALES),
    PRICE(Icons.Rounded.PriceChange, "Cambiar el precio al vender", "Escribir otro precio solo para esa venta", Area.SALES),
    APPEARANCE(Icons.Rounded.Palette, "Apariencia", "Colores y tamaño de la app", Area.APPEARANCE),
    PRODUCTS_ICON(Icons.Rounded.Category, "Icono de Productos", "Comida, material, ropa… el que vaya con tu negocio", Area.APPEARANCE),
    BACKUP(Icons.Rounded.Save, "Copia de seguridad", "Guardar o recuperar tus productos", Area.BACKUP),
    PERMISSIONS(Icons.Rounded.Lock, "Contraseña y permisos", "Elige a qué pueden entrar los empleados", null)
}

/** Everything that is set up once, in one place. (spec 24, Req 1.2) */
@Composable
fun SettingsScreen(isLocked: (Setting) -> Boolean, onOpen: (Setting) -> Unit) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ScreenHeader("Configuración", "Toca lo que quieras ajustar")
        LazyVerticalGrid(
            columns = GridCells.Adaptive(380.dp),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(Setting.entries) { setting ->
                Surface(
                    onClick = { onOpen(setting) },
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        Modifier.heightIn(min = 104.dp).padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        IconBadge(setting.icon)
                        Column(Modifier.weight(1f)) {
                            Text(setting.title, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                            Text(setting.detail, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (isLocked(setting)) {
                            Icon(
                                Icons.Rounded.Lock,
                                contentDescription = "Pide contraseña",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

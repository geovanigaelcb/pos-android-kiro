package com.example.puntodeventa.ui.tickets

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.puntodeventa.data.model.Gives
import com.example.puntodeventa.data.model.QuantityAs
import com.example.puntodeventa.data.model.StockUnit
import com.example.puntodeventa.data.model.TicketDesign
import com.example.puntodeventa.data.model.TicketStyle
import com.example.puntodeventa.data.printer.EscPosPrinterLan
import com.example.puntodeventa.ui.pos.TicketFormatter
import com.example.puntodeventa.ui.pos.TicketLineItem
import java.nio.charset.Charset

/** One printed row, with the size the printer gives it. */
internal data class PaperRow(
    val text: String,
    val wide: Boolean = false,
    val tall: Boolean = false,
    val bold: Boolean = false,
    val centered: Boolean = false
)

private const val ESC = '\u001B'

/** Reads the commands meant for the printer, so the preview is exactly what gets printed. */
internal fun paperRows(bytes: ByteArray): List<PaperRow> {
    var mode = 0
    var centered = false
    return bytes.toString(Charset.forName("Cp850")).split('\n').map { line ->
        val text = StringBuilder()
        var row = PaperRow("")
        var i = 0
        while (i < line.length) {
            if (line[i] == ESC && i + 2 < line.length) {
                val value = line[i + 2].code
                if (line[i + 1] == '!') mode = value else if (line[i + 1] == 'a') centered = value == 1
                i += 3
                continue
            }
            if (text.isEmpty()) {
                row = PaperRow("", mode and 0x20 != 0, mode and 0x10 != 0, mode and 0x08 != 0, centered)
            }
            text.append(line[i++])
        }
        row.copy(text = text.toString())
    }
}

/** A made-up order, to see and print the tickets without selling anything. */
internal class SampleOrder(style: TicketStyle) {
    private val usual = listOf(
        TicketLineItem(2.0, "Producto de ejemplo", 120.0, listOf("Sin cebolla"), "con salsa aparte"),
        TicketLineItem(3.0, "Refresco", 69.0)
    )

    /** An eighth of an 8 m³ trip, only where it makes a difference. (spec 32, Req 2.1) */
    private fun itemsFor(design: TicketDesign) = if (design.quantityAs == QuantityAs.SOLD) usual
    else usual + TicketLineItem(0.125, "Arena", 375.0, gives = Gives(8.0, StockUnit.CUBIC_METER))

    private val clientItems = itemsFor(style.client)
    private val total = clientItems.sumOf { it.lineTotal }
    private val dateTime = "01/01/2026 12:00"

    val client = TicketFormatter.formatClientTicket(
        "001", dateTime, "Cliente", "Pagado", clientItems, total, total + 11, 11.0, style.client
    )
    val kitchen = TicketFormatter.formatInternalTicketSegmented("001", dateTime, "Cliente", "Pagado", itemsFor(style.kitchen), style.kitchen)
}

/** White paper with the rows drawn at the width of the roll. */
@Composable
internal fun TicketPaper(rows: List<PaperRow>, paperSize: Int, modifier: Modifier = Modifier) {
    val columns = EscPosPrinterLan.columnsOf(paperSize)
    val measurer = rememberTextMeasurer()
    val base = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 20.sp, color = Color.Black)
    Surface(shape = RoundedCornerShape(4.dp), color = Color.White, shadowElevation = 4.dp, modifier = modifier) {
        BoxWithConstraints(Modifier.padding(horizontal = 14.dp, vertical = 18.dp)) {
            val density = LocalDensity.current
            val letter = remember(density) { measurer.measure("0".repeat(10), base).size }
            val scale = constraints.maxWidth / (columns * letter.width / 10f)
            val rowHeight = letter.height * scale
            val total = rows.sumOf { if (it.tall) 2L else 1L } * rowHeight
            Canvas(Modifier.fillMaxWidth().height(with(density) { total.toDp() })) {
                var y = 0f
                for (row in rows) {
                    val sx = scale * if (row.wide) 2 else 1
                    val sy = scale * if (row.tall) 2 else 1
                    if (row.text.isNotBlank()) {
                        val style = if (row.bold) base.copy(fontWeight = FontWeight.Bold) else base
                        val text = measurer.measure(row.text, style, softWrap = false)
                        val x = if (row.centered) (size.width - text.size.width * sx) / 2 else 0f
                        withTransform({
                            translate(x, y)
                            scale(sx, sy, Offset.Zero)
                        }) { drawText(text) }
                    }
                    y += if (row.tall) rowHeight * 2 else rowHeight
                }
            }
        }
    }
}

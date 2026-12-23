package com.example.puntodeventa.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import com.example.puntodeventa.data.model.Drawing

/** A text that may have an emoji or one of the app's drawings: use it wherever an emoji is shown. (spec 31, Req 3.2) */
@Composable
fun EmojiText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
    style: TextStyle = LocalTextStyle.current
) {
    val alone = text.singleOrNull()?.let(Drawing::of)
    if (alone != null && fontSize.isSp) {
        // As big as an emoji of that size, which is a little more than its letters.
        val side = with(LocalDensity.current) { (fontSize * 1.17f).toDp() }
        Box(modifier, contentAlignment = if (textAlign == TextAlign.Center) Alignment.Center else Alignment.CenterStart) {
            DrawingImage(alone, Modifier.size(side))
        }
        return
    }
    val drawings = text.mapNotNull(Drawing::of).distinct()
    val content = buildAnnotatedString {
        text.forEach { char ->
            val drawing = Drawing.of(char)
            if (drawing == null) append(char) else appendInlineContent(drawing.name, drawing.tag)
        }
    }
    Text(
        content, modifier, color,
        fontSize = fontSize,
        fontWeight = fontWeight,
        textAlign = textAlign,
        maxLines = maxLines,
        overflow = overflow,
        inlineContent = drawings.associate { drawing ->
            drawing.name to InlineTextContent(Placeholder(1.17.em, 1.17.em, PlaceholderVerticalAlign.TextCenter)) {
                DrawingImage(drawing, Modifier.fillMaxSize())
            }
        },
        style = style
    )
}

@Composable
private fun DrawingImage(drawing: Drawing, modifier: Modifier) {
    Canvas(modifier.semantics { contentDescription = drawing.tag }) {
        // Everything is drawn over a 24 × 24 grid.
        scale(size.minDimension / 24f, pivot = Offset.Zero) { paint(drawing) }
    }
}

private val Dark = Color(0xFF455A64)
private val Steel = Color(0xFF78909C)
private val Light = Color(0xFFCFD8DC)
private val Concrete = Color(0xFFB0B5B8)
private val ConcreteDark = Color(0xFF858C90)
private val Brick = Color(0xFFC8593B)
private val BrickDark = Color(0xFF9C3F27)
private val Sand = Color(0xFFE8BE6A)
private val SandDark = Color(0xFFC99640)
private val Orange = Color(0xFFF39C1F)
private val Wood = Color(0xFFA9713F)
private val Blue = Color(0xFF3F7FC4)

private fun DrawScope.box(color: Color, x: Float, y: Float, w: Float, h: Float, round: Float = 0f) =
    drawRoundRect(color, Offset(x, y), Size(w, h), CornerRadius(round))

private fun DrawScope.oval(color: Color, x: Float, y: Float, w: Float, h: Float) = drawOval(color, Offset(x, y), Size(w, h))

private fun DrawScope.dot(color: Color, x: Float, y: Float, r: Float) = drawCircle(color, r, Offset(x, y))

private fun DrawScope.line(color: Color, x1: Float, y1: Float, x2: Float, y2: Float, width: Float) =
    drawLine(color, Offset(x1, y1), Offset(x2, y2), width, StrokeCap.Round)

private fun DrawScope.shape(color: Color, vararg points: Float) = drawPath(
    Path().apply {
        moveTo(points[0], points[1])
        for (i in 2 until points.size step 2) lineTo(points[i], points[i + 1])
        close()
    },
    color
)

private fun DrawScope.heap(color: Color) = drawPath(
    Path().apply {
        moveTo(1f, 20f)
        cubicTo(5f, 18f, 8f, 5f, 12f, 5f)
        cubicTo(16f, 5f, 19f, 18f, 23f, 20f)
        close()
    },
    color
)

private fun DrawScope.sack(body: Color, edge: Color, band: Color) {
    box(edge, 4f, 2f, 16f, 20f, 2.5f)
    box(body, 5f, 4.5f, 14f, 15f, 1.5f)
    box(band, 5f, 8.5f, 14f, 7f)
    line(Color.White, 8f, 11f, 16f, 11f, 1.2f)
    line(Color.White, 9.5f, 13.4f, 14.5f, 13.4f, 1.2f)
}

private fun DrawScope.wheel(x: Float, y: Float, r: Float) {
    dot(Color(0xFF37474F), x, y, r)
    dot(Light, x, y, r * 0.42f)
}

private fun DrawScope.paint(drawing: Drawing): Unit = when (drawing) {
    Drawing.CEMENT -> sack(Color(0xFFC9C2B4), Color(0xFF9B9384), Color(0xFF4F6D7A))
    Drawing.LIME -> sack(Color(0xFFF5F5F0), Color(0xFFBFC5C8), Color(0xFF5BA55F))
    Drawing.RING -> {
        box(ConcreteDark, 2f, 8f, 20f, 9f)
        oval(ConcreteDark, 2f, 12f, 20f, 10f)
        box(Concrete, 2f, 8f, 13f, 9f)
        oval(Concrete, 2f, 12.6f, 13f, 8.8f)
        oval(Light, 2f, 3f, 20f, 10f)
        oval(Color(0xFF4A5256), 5f, 4.8f, 14f, 6.4f)
    }
    Drawing.SAND -> {
        heap(Sand)
        listOf(9f to 14f, 12f to 9f, 14f to 13f, 6.5f to 17.5f, 11.5f to 17f, 16.5f to 17f, 19f to 18.6f)
            .forEach { (x, y) -> dot(SandDark, x, y, 0.6f) }
    }
    Drawing.GRAVEL -> {
        listOf(4f to 18f, 9f to 18.4f, 14.5f to 18.2f, 20f to 18f, 6.8f to 14f, 12f to 14f, 17.2f to 14f, 9.5f to 10f, 14.6f to 10f, 12f to 6.4f)
            .forEachIndexed { i, (x, y) ->
                dot(ConcreteDark, x, y, 3f)
                dot(if (i % 2 == 0) Concrete else Color(0xFF9FA8AB), x - 0.3f, y - 0.4f, 2.4f)
            }
    }
    Drawing.BLOCK -> {
        shape(Light, 1.5f, 8f, 5.5f, 4f, 22.5f, 4f, 18.5f, 8f)
        shape(ConcreteDark, 18.5f, 8f, 22.5f, 4f, 22.5f, 15f, 18.5f, 19.5f)
        box(Concrete, 1.5f, 8f, 17f, 11.5f)
        box(Dark, 3.8f, 10.5f, 5f, 6.5f, 0.8f)
        box(Dark, 11.2f, 10.5f, 5f, 6.5f, 0.8f)
    }
    Drawing.BRICKS -> {
        listOf(5f to 1f, 5f to 12.5f, 10.5f to 6.7f, 16f to 1f, 16f to 12.5f).forEach { (y, x) ->
            box(BrickDark, x, y, 10.6f, 4.8f, 0.8f)
            box(Brick, x, y, 10.6f, 3.8f, 0.8f)
        }
    }
    Drawing.REBAR -> rotate(-35f, Offset(12f, 12f)) {
        listOf(7f, 12f, 17f).forEach { y ->
            line(Color(0xFF6D5A50), 0.5f, y, 23.5f, y, 3f)
            for (i in 0..9) line(Color(0xFFB59B8C), 1.6f + i * 2.3f, y + 1f, 2.6f + i * 2.3f, y - 1f, 0.6f)
        }
    }
    Drawing.PIPE -> rotate(-25f, Offset(12f, 12f)) {
        box(Orange, 3f, 7.5f, 18f, 9f)
        box(Color(0xFFD27C0A), 3f, 13.5f, 18f, 3f)
        box(Color(0xFFD27C0A), 15f, 6.5f, 2.4f, 11f, 0.6f)
        oval(Color(0xFFFFC56B), 1f, 7.5f, 4.6f, 9f)
        oval(Color(0xFF6B3E05), 1.9f, 9.2f, 2.8f, 5.6f)
    }
    Drawing.TANK -> {
        box(Color(0xFF23282B), 9f, 1.5f, 6f, 3f, 1f)
        shape(Color(0xFF343B3F), 4f, 8f, 9f, 3.8f, 15f, 3.8f, 20f, 8f)
        box(Color(0xFF343B3F), 4f, 7.5f, 16f, 14.5f, 1.6f)
        listOf(10.5f, 14f, 17.5f).forEach { line(Color(0xFF5D686E), 5f, it, 19f, it, 1f) }
    }
    Drawing.MIXER -> {
        line(Dark, 7f, 21.5f, 11f, 13f, 1.6f)
        line(Dark, 17f, 21.5f, 13f, 13f, 1.6f)
        rotate(-28f, Offset(12f, 10f)) {
            shape(Orange, 4f, 7f, 9f, 3.5f, 15f, 3.5f, 20f, 7.5f, 20f, 12.5f, 15f, 16.5f, 9f, 16.5f, 4f, 13f)
            box(Color(0xFFC97508), 11f, 3.5f, 2.2f, 13f)
            oval(Color(0xFF5A5F61), 18.3f, 7.3f, 3.4f, 5.4f)
        }
        wheel(6.5f, 20.6f, 2.4f)
    }
    Drawing.WHEELBARROW -> {
        line(Wood, 9f, 15f, 23f, 9.5f, 1.6f)
        line(Dark, 15f, 14f, 17.5f, 20.5f, 1.4f)
        line(Dark, 8f, 14f, 5.5f, 18f, 1.4f)
        heapOnBarrow()
        shape(Color(0xFF3E9B57), 1.5f, 7f, 19f, 7f, 15.5f, 15f, 6.5f, 15f)
        wheel(5f, 18.8f, 3.2f)
    }
    Drawing.SHOVEL -> rotate(45f, Offset(12f, 12f)) {
        line(Wood, 12f, 1.5f, 12f, 14f, 2f)
        line(Dark, 9.5f, 0.5f, 14.5f, 0.5f, 1.8f)
        shape(Steel, 7.8f, 13f, 16.2f, 13f, 16.2f, 19f, 12f, 25f, 7.8f, 19f)
        line(Light, 12f, 15f, 12f, 21f, 0.9f)
    }
    Drawing.DUMP_TRUCK -> {
        drawPath(Path().apply { moveTo(9f, 7f); quadraticTo(15f, 1.5f, 21f, 7f); close() }, Sand)
        shape(Orange, 7.5f, 6.5f, 23.5f, 6.5f, 21.5f, 16f, 8.5f, 16f)
        listOf(11.5f, 15f, 18.5f).forEach { line(Color(0xFFC97508), it, 8.5f, it, 14f, 1f) }
        shape(Blue, 0.5f, 17.5f, 0.5f, 12f, 2.6f, 8f, 7f, 8f, 7f, 17.5f)
        shape(Color(0xFFD6ECFA), 1.8f, 12f, 3.3f, 9.3f, 5.8f, 9.3f, 5.8f, 12f)
        box(Dark, 0.5f, 16f, 22f, 2.2f)
        wheel(4.6f, 19f, 2.7f)
        wheel(14f, 19f, 2.7f)
        wheel(19.8f, 19f, 2.7f)
    }
    Drawing.MESH -> {
        listOf(3f, 7.5f, 12f, 16.5f, 21f).forEach {
            line(Steel, it, 1.5f, it, 22.5f, 1.3f)
            line(Dark, 1.5f, it, 22.5f, it, 1.3f)
        }
    }
    Drawing.SHEET -> {
        for (i in 0..5) {
            shape(if (i % 2 == 0) Light else Steel, 4f + i * 3f, 3f, 7f + i * 3f, 3f, 4.5f + i * 3f, 21f, 1.5f + i * 3f, 21f)
        }
    }
    Drawing.WIRE -> {
        listOf(9.5f, 7.3f, 5.1f).forEachIndexed { i, r ->
            drawCircle(if (i % 2 == 0) Color(0xFF7A6659) else Color(0xFFA58D7E), r, Offset(12f, 12f), style = Stroke(1.9f))
        }
        line(Dark, 12f, 1.5f, 12f, 8f, 1.6f)
        line(Dark, 3f, 17f, 8.3f, 14f, 1.6f)
        line(Dark, 21f, 17f, 15.7f, 14f, 1.6f)
    }
    Drawing.TROWEL -> rotate(45f, Offset(12f, 12f)) {
        box(Wood, 10.3f, -2f, 3.4f, 8f, 1.6f)
        line(Dark, 12f, 6f, 12f, 10f, 1.4f)
        shape(Steel, 6f, 10f, 18f, 10f, 12f, 25f)
        shape(Light, 8f, 11.2f, 12f, 11.2f, 12f, 21.5f)
    }
    Drawing.BEAM -> {
        // The end of an I beam, with its length going back.
        shape(Color(0xFF8C3B2E), 14.5f, 6f, 22.5f, 2f, 22.5f, 5f, 14.5f, 9.5f)
        shape(Color(0xFF7A3226), 9.8f, 9.5f, 14.5f, 9.5f, 22.5f, 5f, 22.5f, 13f, 9.8f, 18f)
        shape(Color(0xFF8C3B2E), 14.5f, 18f, 22.5f, 13f, 22.5f, 16f, 14.5f, 21.5f)
        shape(Color(0xFFE08573), 1.5f, 6f, 9.5f, 2f, 22.5f, 2f, 14.5f, 6f)
        box(Color(0xFFC9604D), 1.5f, 6f, 13f, 3.5f)
        box(Color(0xFFC9604D), 6.2f, 9f, 3.6f, 10f)
        box(Color(0xFFC9604D), 1.5f, 18f, 13f, 3.5f)
    }
    Drawing.PAIL -> {
        drawArc(Dark, 180f, 180f, false, Offset(4.5f, 0.8f), Size(15f, 13f), style = Stroke(1.2f))
        shape(Color(0xFFE9EDEF), 3.5f, 7f, 20.5f, 7f, 18.8f, 22.5f, 5.2f, 22.5f)
        shape(Color(0xFFD64B3F), 4.1f, 11.5f, 19.9f, 11.5f, 19.2f, 18.5f, 4.8f, 18.5f)
        box(Steel, 2.8f, 5.6f, 18.4f, 2.8f, 1f)
    }
    Drawing.NAILS -> listOf(-28f, 0f, 28f).forEach { angle ->
        rotate(angle, Offset(12f, 22f)) {
            box(Steel, 11.1f, 4f, 1.8f, 14f)
            shape(Steel, 11.1f, 18f, 12.9f, 18f, 12f, 21.5f)
            box(Dark, 9f, 2.6f, 6f, 1.9f, 0.7f)
        }
    }
    Drawing.TILE -> {
        listOf(1.5f to 1.5f, 12.4f to 1.5f, 1.5f to 12.4f, 12.4f to 12.4f).forEachIndexed { i, (x, y) ->
            box(if (i == 0 || i == 3) Color(0xFF8CC3D9) else Color(0xFFE6D9C2), x, y, 10.1f, 10.1f, 0.8f)
            shape(Color.White.copy(alpha = 0.45f), x + 1.5f, y + 5f, x + 5f, y + 1.5f, x + 7f, y + 1.5f, x + 1.5f, y + 7f)
        }
    }
    Drawing.POST -> {
        listOf(5f, 19f).forEach { x ->
            box(ConcreteDark, x - 2f, 2f, 4f, 20f, 0.6f)
            box(Concrete, x - 2f, 2f, 2.6f, 20f, 0.6f)
        }
        listOf(6.5f, 11.5f, 16.5f).forEach { y ->
            line(Dark, 7f, y, 17f, y, 0.8f)
            line(Dark, 11.2f, y - 1.2f, 12.8f, y + 1.2f, 0.7f)
        }
    }
    Drawing.MANHOLE -> {
        dot(ConcreteDark, 12f, 12f, 10.8f)
        dot(Concrete, 12f, 12f, 9f)
        drawCircle(ConcreteDark, 6.2f, Offset(12f, 12f), style = Stroke(1f))
        line(Dark, 8.8f, 12f, 15.2f, 12f, 1.8f)
    }
}

private fun DrawScope.heapOnBarrow() =
    drawPath(Path().apply { moveTo(3.5f, 7.2f); quadraticTo(10f, 0f, 17f, 7.2f); close() }, Concrete)

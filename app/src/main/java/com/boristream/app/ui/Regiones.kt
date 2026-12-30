package com.boristream.app.ui

import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private class Tela(val vertical: Boolean, vararg val colores: Long)

private const val ROJO = 0xFFD0233BL
private const val BLANCO = 0xFFEDEFF7L
private const val AZUL = 0xFF1D3F9BL
private const val VERDE = 0xFF118A4EL
private const val AMARILLO = 0xFFF6BE2BL
private const val NEGRO = 0xFF23263AL

private val telas = mapOf(
    "Puerto Rico" to Tela(false, ROJO, BLANCO, ROJO, BLANCO, ROJO),
    "España" to Tela(false, ROJO, AMARILLO, AMARILLO, ROJO),
    "Estados Unidos" to Tela(false, ROJO, BLANCO, ROJO, BLANCO, ROJO, BLANCO, ROJO),
    "México" to Tela(true, VERDE, BLANCO, ROJO),
    "Rep. Dominicana" to Tela(false, AZUL, BLANCO, ROJO),
    "Colombia" to Tela(false, AMARILLO, AMARILLO, AZUL, ROJO),
    "Argentina" to Tela(false, 0xFF6DB4E8L, BLANCO, 0xFF6DB4E8L),
    "Chile" to Tela(false, BLANCO, ROJO),
    "Venezuela" to Tela(false, AMARILLO, AZUL, ROJO),
    "Perú" to Tela(true, ROJO, BLANCO, ROJO),
    "Costa Rica" to Tela(false, AZUL, BLANCO, ROJO, ROJO, BLANCO, AZUL),
    "Italia" to Tela(true, VERDE, BLANCO, ROJO),
    "Francia" to Tela(true, AZUL, BLANCO, ROJO),
    "Alemania" to Tela(false, NEGRO, ROJO, AMARILLO),
    "Reino Unido" to Tela(false, AZUL, BLANCO, ROJO, BLANCO, AZUL),
    "Portugal" to Tela(true, VERDE, ROJO, ROJO),
    "Brasil" to Tela(false, VERDE, AMARILLO, AZUL, AMARILLO, VERDE),
    "Canadá" to Tela(true, ROJO, BLANCO, ROJO),
    "Noticias" to Tela(true, 0xFFFF6F61L, 0xFF8E2F58L, 0xFF2B2F78L),
    "Deportes" to Tela(true, 0xFF1FA35BL, 0xFF17824AL, 0xFF1FA35BL, 0xFF17824AL),
    "Películas" to Tela(false, 0xFF3B1E6BL, 0xFF6A2C91L, 0xFFB03A8EL, 0xFFFF6F61L),
    "Infantil" to Tela(false, 0xFFFF6F61L, AMARILLO, 0xFF1FD8C5L, 0xFF5B7CFFL),
)
private const val CELESTE = 0xFF5BA7E0L
private val otras = mapOf(
    "Ecuador" to Tela(false, AMARILLO, AMARILLO, AZUL, ROJO), "Cuba" to Tela(false, AZUL, BLANCO, AZUL, BLANCO, AZUL), "Guatemala" to Tela(true, CELESTE, BLANCO, CELESTE),
    "Honduras" to Tela(false, CELESTE, BLANCO, CELESTE), "El Salvador" to Tela(false, AZUL, BLANCO, AZUL), "Nicaragua" to Tela(false, AZUL, BLANCO, AZUL), "Panamá" to Tela(true, BLANCO, ROJO, AZUL),
    "Bolivia" to Tela(false, ROJO, AMARILLO, VERDE), "Paraguay" to Tela(false, ROJO, BLANCO, AZUL), "Uruguay" to Tela(false, BLANCO, CELESTE, BLANCO, CELESTE, BLANCO),
)

/** Bandera redonda y simple del país, para canales y filtros. */
@androidx.compose.runtime.Composable
fun Bandera(codigo: String, lado: androidx.compose.ui.unit.Dp) {
    val nombre = com.boristream.app.datos.Paises.nombres[codigo] ?: return
    val t = telas[nombre] ?: otras[nombre] ?: return
    androidx.compose.foundation.Canvas(Modifier.size(lado)) {
        val r = size.minDimension / 2; val c = Offset(size.width / 2, size.height / 2)
        clipPath(Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, r)) }) {
            val n = t.colores.size
            t.colores.forEachIndexed { k, x -> if (t.vertical) drawRect(Color(x), Offset(size.width * k / n, 0f), Size(size.width / n + 1, size.height)) else drawRect(Color(x), Offset(0f, size.height * k / n), Size(size.width, size.height / n + 1)) }
            if (codigo == "PR" || codigo == "CU") {
                drawPath(Path().apply { moveTo(0f, 0f); lineTo(size.width * 0.62f, c.y); lineTo(0f, size.height); close() }, Color(if (codigo == "PR") AZUL else ROJO))
                drawPath(estrella(Offset(size.width * 0.27f, c.y), r * 0.34f), Color(BLANCO))
            }
            if (codigo == "US") drawRect(Color(AZUL), Offset.Zero, Size(size.width * 0.52f, size.height * 0.56f))
        }
        drawCircle(Color(0x40000000), r - 0.5f, c, style = Stroke(1f))
    }
}
private val propia = Tela(false, 0xFF2E6BE6L, 0xFF1746B0L, 0xFF0E2F7AL, 0xFFD81E34L)

val REGIONES = listOf("Mundo") + telas.keys

/** Fondo de la tarjeta: una tela ondeando con los colores del país, o un globo, que se funde hacia la izquierda. */
fun Modifier.fondoRegion(region: String): Modifier = drawWithCache {
    val w = size.width; val h = size.height
    val x0 = w * 0.42f
    val funde = Brush.horizontalGradient(0f to Superficie, 0.42f to Superficie, 0.72f to Superficie.copy(alpha = 0.45f), 1f to Color.Transparent)
    if (region == "Mundo") {
        onDrawBehind { drawRect(Superficie); globo(Offset(w * 0.84f, h * 0.78f), h * 0.95f); drawRect(funde) }
    } else {
        val t = telas[region] ?: propia
        val n = t.colores.size
        // Curva común para que todas las franjas ondeen juntas.
        fun ola(x: Float) = sin((x - x0) / (w - x0) * 2.6f * PI.toFloat() + 0.6f) * h * 0.09f
        val franjas = t.colores.mapIndexed { k, c ->
            val p = Path()
            if (!t.vertical) {
                val alto = h * 1.3f / n; val y = -h * 0.15f + k * alto
                p.moveTo(x0, y + ola(x0))
                for (i in 0..40) { val x = x0 + (w - x0) * i / 40; p.lineTo(x, y + ola(x)) }
                for (i in 40 downTo 0) { val x = x0 + (w - x0) * i / 40; p.lineTo(x, y + alto + 1.5f + ola(x)) }
            } else {
                val ancho = (w - x0) / n; val x = x0 + k * ancho
                fun s(y: Float) = sin(y / h * PI.toFloat() * 1.2f + 0.4f) * ancho * 0.16f
                p.moveTo(x + s(0f), 0f)
                for (i in 0..20) { val y = h * i / 20; p.lineTo(x + s(y), y) }
                for (i in 20 downTo 0) { val y = h * i / 20; p.lineTo((if (k == n - 1) w + ancho else x + ancho) + s(y) + 1.5f, y) }
            }
            p.close(); p to Color(c)
        }
        val luz = Brush.linearGradient(
            0f to Color(0x00000000), 0.2f to Color(0x33FFFFFF), 0.38f to Color(0x55000000), 0.55f to Color(0x2EFFFFFF), 0.75f to Color(0x66000000), 1f to Color(0x22FFFFFF),
            start = Offset(x0, 0f), end = Offset(w, h * 0.7f),
        )
        onDrawBehind {
            drawRect(Superficie)
            franjas.forEach { (p, c) -> drawPath(p, c) }
            if (region == "Puerto Rico") {
                val a = Offset(w * 0.98f, h * 0.5f)
                drawPath(Path().apply { moveTo(w, -h * 0.1f); lineTo(w * 0.8f, a.y); lineTo(w, h * 1.1f); close() }, Color(AZUL))
                drawPath(estrella(Offset(w * 0.93f, h * 0.5f), h * 0.17f), Color(BLANCO))
            }
            drawRect(luz, Offset(x0, 0f), Size(w - x0, h))
            drawRect(funde); drawRect(Color(0x1F000000))
        }
    }
}

fun estrella(c: Offset, r: Float) = Path().apply {
    for (i in 0 until 10) {
        val a = -PI / 2 + i * PI / 5; val q = if (i % 2 == 0) r else r * 0.4f
        val x = c.x + (q * cos(a)).toFloat(); val y = c.y + (q * sin(a)).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

private fun DrawScope.globo(c: Offset, r: Float) {
    drawCircle(Brush.radialGradient(listOf(Color(0x5538B6FF), Color.Transparent), c, r * 1.35f), r * 1.35f, c)
    drawCircle(Brush.radialGradient(listOf(Color(0xFF2F8FD8), Color(0xFF143E86), Color(0xFF0B1A4A)), Offset(c.x - r * 0.35f, c.y - r * 0.5f), r * 1.5f), r, c)
    clipPath(Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, r)) }) {
        val l = Color(0x4DBFE9FF); val g = Stroke(r * 0.012f)
        for (k in 1..3) { val q = r * k / 3.6f; drawOval(l, Offset(c.x - q, c.y - r), Size(q * 2, r * 2), style = g) }
        for (k in -3..3) { val y = c.y + r * k / 4f; drawLine(l, Offset(c.x - r, y), Offset(c.x + r, y), r * 0.012f) }
    }
    // Ciudades unidas por señales.
    val p = listOf(-0.62f to -0.42f, -0.2f to -0.66f, 0.28f to -0.5f, 0.05f to -0.2f, 0.6f to -0.28f, -0.45f to -0.05f).map { Offset(c.x + it.first * r, c.y + it.second * r) }
    for ((a, b) in listOf(0 to 1, 1 to 2, 1 to 3, 2 to 4, 3 to 5, 3 to 4)) {
        val m = Offset((p[a].x + p[b].x) / 2, (p[a].y + p[b].y) / 2 - r * 0.16f)
        drawPath(Path().apply { moveTo(p[a].x, p[a].y); quadraticTo(m.x, m.y, p[b].x, p[b].y) }, Turquesa.copy(alpha = 0.8f), style = Stroke(r * 0.018f))
    }
    p.forEachIndexed { i, o -> drawCircle((if (i % 2 == 0) Coral else Turquesa).copy(alpha = 0.3f), r * 0.07f, o); drawCircle(if (i % 2 == 0) Coral else Turquesa, r * 0.032f, o) }
}

/** Encabezado del menú en pantallas grandes: la bandera de Puerto Rico ondeando. */
fun Modifier.banderaPr(): Modifier = drawWithCache {
    val w = size.width; val h = size.height
    fun ola(x: Float) = sin(x / w * 2f * PI.toFloat()) * h * 0.035f
    val franjas = (0 until 5).map { k ->
        val a = if (k == 0) -h * 0.1f else h * k / 5; val z = if (k == 4) h * 1.1f else h * (k + 1) / 5
        Path().apply { moveTo(0f, a + ola(0f)); for (i in 1..30) { val x = w * i / 30; lineTo(x, a + ola(x)) }; for (i in 30 downTo 0) { val x = w * i / 30; lineTo(x, z + 1f + ola(x)) }; close() }
    }
    val triangulo = Path().apply { moveTo(0f, -h * 0.02f); lineTo(h * 0.86f, h / 2); lineTo(0f, h * 1.02f); close() }
    val star = estrella(Offset(h * 0.29f, h / 2), h * 0.2f)
    val luz = Brush.horizontalGradient(0f to Color.Transparent, 0.3f to Color(0x22000000), 0.5f to Color(0x26FFFFFF), 0.75f to Color(0x2E000000), 1f to Color.Transparent)
    onDrawBehind {
        franjas.forEachIndexed { k, p -> drawPath(p, if (k % 2 == 0) BanderaRojo else Color.White) }
        drawPath(triangulo, BanderaAzul); drawPath(star, Color.White); drawRect(luz)
    }
}

/** Luz azul de fondo en las pantallas grandes. */
fun Modifier.resplandor(): Modifier = drawWithCache {
    val a = Brush.radialGradient(listOf(Alta.copy(alpha = 0.75f), Color.Transparent), Offset(size.width * 0.86f, size.height * 0.2f), size.width * 0.55f)
    val b = Brush.radialGradient(listOf(Alta.copy(alpha = 0.45f), Color.Transparent), Offset(size.width * 0.1f, size.height), size.width * 0.5f)
    onDrawBehind { drawRect(a); drawRect(b) }
}

/** Estrella grande y tenue de fondo. */
fun Modifier.estrellaDeFondo(x: Float): Modifier = drawWithCache {
    val p = estrella(Offset(size.width * x, size.height * 0.55f), minOf(size.height, size.width) * 0.62f)
    onDrawBehind { drawPath(p, Color(0x14FFFFFF)) }
}

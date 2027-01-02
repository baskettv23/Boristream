package com.boristream.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EventBusy
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.boristream.app.datos.Item
import com.boristream.app.datos.Programa
import kotlinx.coroutines.delay
import java.util.Date

private const val MEDIA = 30 * 60_000L
private const val HORAS = 8

/** Trozos de la fila de un canal entre [desde] y [hasta]: programa, o nulo donde no hay nada, y cuántos minutos ocupa. */
fun trozosGuia(l: List<Programa>, desde: Long, hasta: Long): List<Pair<Programa?, Int>> {
    val r = ArrayList<Pair<Programa?, Int>>(); var aqui = desde
    for (p in l) {
        val a = maxOf(p.inicio, aqui); val z = minOf(p.fin, hasta)
        if (z - a < 60_000) continue
        if (a - aqui >= 60_000) r += null to ((a - aqui) / 60_000).toInt()
        r += p to ((z - a) / 60_000).toInt(); aqui = z
    }
    return r
}

/** Tabla con lo que dan ahora y más tarde. Todas las filas se mueven juntas con la hora. */
@Composable
fun Guia(m: Modelo, total: Int, ancha: Boolean, saber: (Int) -> Item?) {
    BackHandler { m.guiaAbierta = false }
    val cuenta by m.cuenta.collectAsStateWithLifecycle()
    if (cuenta?.xtream == false) return Vacio(Icons.Default.EventBusy, "Este servidor es una lista M3U y no trae guía.")
    val c = LocalContext.current
    val hora = remember { android.text.format.DateFormat.getTimeFormat(c) }
    val desde by produceState(System.currentTimeMillis() / MEDIA * MEDIA) { while (true) { delay(60_000); value = System.currentTimeMillis() / MEDIA * MEDIA } }
    val hasta = desde + HORAS * 2 * MEDIA
    val lado = rememberScrollState()
    val minuto = if (ancha) 5f else 4f
    val nombres = if (ancha) 190.dp else 112.dp
    var elegido by remember { mutableStateOf<Pair<Item, Programa>?>(null) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 20.dp).height(34.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Hoy", Modifier.width(nombres), color = Suave, style = MaterialTheme.typography.labelLarge)
            Row(Modifier.horizontalScroll(lado)) { repeat(HORAS * 2) { n -> Text(hora.format(Date(desde + n * MEDIA)), Modifier.width((30 * minuto).dp).padding(start = 8.dp), color = Claro, style = MaterialTheme.typography.labelLarge, maxLines = 1) } }
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(total) { n -> saber(n)?.let { i -> key(i.id) { FilaGuia(m, i, desde, hasta, lado, minuto, Modifier.width(nombres)) { p -> if (p.inicio <= System.currentTimeMillis()) m.abrir(i) else elegido = i to p } } } ?: Spacer(Modifier.height(56.dp)) }
        }
    }
    elegido?.let { (i, p) ->
        Ventana({ elegido = null }, 420.dp) {
            Text(p.titulo, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            Text("${i.nombre}\n${hora.format(Date(p.inicio))} a ${hora.format(Date(p.fin))}", color = Suave, textAlign = TextAlign.Center)
            Boton("Ver el canal ahora", Modifier.fillMaxWidth(), Icons.Default.PlayArrow) { elegido = null; m.abrir(i) }
            Boton("Cerrar", Modifier.fillMaxWidth(), principal = false) { elegido = null }
        }
    }
}

@Composable
private fun FilaGuia(m: Modelo, i: Item, desde: Long, hasta: Long, lado: ScrollState, minuto: Float, nombre: Modifier, alPulsar: (Programa) -> Unit) {
    val l by produceState(m.guiaLista(i), i.id) { if (value == null) { delay(250); value = m.guiaLarga(i) } }
    val forma = RoundedCornerShape(12.dp)
    Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(nombre.padding(end = 8.dp).fillMaxHeight().pulsable(forma, 1.02f, { m.favorito(i) }) { m.abrir(i) }.background(Superficie).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (i.logo.isNotBlank()) { AsyncImage(i.logo, null, Modifier.size(34.dp).clip(RoundedCornerShape(6.dp)), contentScale = ContentScale.Fit); Spacer(Modifier.width(8.dp)) }
            Text(i.nombre, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        val trozos = remember(l, desde) { trozosGuia(l.orEmpty(), desde, hasta) }
        if (trozos.isEmpty()) Box(Modifier.weight(1f).fillMaxHeight().padding(end = 20.dp).pulsable(forma, 1f) { m.abrir(i) }.background(Color(0x12FFFFFF)).padding(12.dp, 0.dp), Alignment.CenterStart) { Text(if (l == null) "Cargando…" else "Sin guía", color = Suave, style = MaterialTheme.typography.bodySmall) }
        else Row(Modifier.weight(1f).fillMaxHeight().horizontalScroll(lado)) {
            val ahora = System.currentTimeMillis()
            trozos.forEach { (p, min) ->
                val ancho = Modifier.width((min * minuto).dp).fillMaxHeight().padding(end = 4.dp)
                if (p == null) Spacer(ancho)
                else Box(ancho.pulsable(forma, 1f) { alPulsar(p) }.background(if (ahora in p.inicio until p.fin) Color(0x66D81E34) else Alta).padding(10.dp, 6.dp), Alignment.CenterStart) {
                    Text(p.titulo, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

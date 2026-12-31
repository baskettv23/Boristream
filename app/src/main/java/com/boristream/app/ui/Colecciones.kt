package com.boristream.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.boristream.app.datos.*

/** Con el control remoto, al entrar a una colección el foco va a su primera película. */
private const val AL_ABRIR = "abrir coleccion"
private fun cuantas(n: Int) = if (n == 1) "1 película" else "%,d películas".format(n)

/** Las películas del servidor juntadas por saga, estudio y década. Entre las décadas están todas. */
@Composable
fun PantallaColecciones(m: Modelo, ancha: Boolean) {
    val todas by m.colecciones.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { m.cargarSagas() }
    val l = todas
    val rejilla = rememberLazyGridState()
    if (l == null) return Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator(color = Coral) }
    val abierta = m.coleccion?.let { k -> l.firstOrNull { it.clave == k } }
    if (abierta != null) return UnaColeccion(m, abierta, ancha)
    val grupos = listOf(Triple(Colecciones.SAGA, "Sagas", Icons.Default.CollectionsBookmark), Triple(Colecciones.ESTUDIO, "Estudios", Icons.Default.Theaters), Triple(Colecciones.DECADA, "Por década", Icons.Default.DateRange))
        .map { it to l.count { c -> c.grupo == it.first } }.filter { it.second > 0 }
    val grupo = m.grupoColeccion.takeIf { g -> grupos.any { it.first.first == g } } ?: grupos.firstOrNull()?.first?.first
    var previo by rememberSaveable { mutableStateOf(grupo) }
    LaunchedEffect(grupo) { if (previo != grupo) { previo = grupo; rejilla.scrollToItem(0) } }
    val suyas = l.filter { it.grupo == grupo }
    Column(Modifier.fillMaxSize()) {
        if (!ancha) Text("Colecciones", Modifier.padding(20.dp, 16.dp, 20.dp, 4.dp), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            LazyRow(Modifier.weight(1f, false), contentPadding = PaddingValues(20.dp, 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(grupos, { it.first.first }) { (g, n) -> Pildora("${g.second}  $n", g.first == grupo, icono = g.third) { m.grupoColeccion = g.first } }
            }
            if (ancha && m.buscandoSagas) Buscando()
        }
        if (!ancha && m.buscandoSagas) Buscando()
        if (suyas.isEmpty()) Vacio(Icons.Default.CollectionsBookmark, "Este servidor no tiene películas para juntar. Prueba con otro.")
        else LazyVerticalGrid(
            GridCells.Adaptive(if (ancha) 210.dp else 158.dp), Modifier.fillMaxSize().sinSalir(), rejilla,
            contentPadding = PaddingValues(20.dp, 10.dp, 20.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) { items(suyas, { it.clave }) { c -> Portadilla(c, Modifier.recordar(m, "coleccion${c.clave}")) { m.ultimoFoco = AL_ABRIR; m.coleccion = c.clave } } }
    }
}

@Composable
private fun Buscando() = Row(Modifier.padding(horizontal = 20.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
    CircularProgressIndicator(Modifier.size(16.dp), color = Coral, strokeWidth = 2.dp); Spacer(Modifier.width(10.dp))
    Text("Buscando más sagas…", color = Suave, style = MaterialTheme.typography.bodyMedium)
}

/** Imagen de la saga o, si no hay, tres de sus pósters juntos. */
@Composable
private fun Portadilla(c: Coleccion, mod: Modifier, alPulsar: () -> Unit) = Box(mod.fillMaxWidth().aspectRatio(16f / 9).pulsable(RoundedCornerShape(18.dp), 1.05f) { alPulsar() }.background(Brush.linearGradient(listOf(Alta, Superficie)))) {
    if (c.fondo.isNotEmpty()) AsyncImage(c.fondo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    else Row(Modifier.fillMaxSize()) { c.pelis.asSequence().map { it.logo }.filter { it.isNotBlank() }.distinct().take(3).forEach { AsyncImage(it, null, Modifier.weight(1f).fillMaxHeight(), contentScale = ContentScale.Crop) } }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.25f to Color(0x1A040816), 1f to Color(0xF2040816))))
    Column(Modifier.align(Alignment.BottomStart).padding(14.dp, 11.dp)) {
        Text(c.nombre, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(cuantas(c.total), color = Color(0xFFD5DCF2), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun UnaColeccion(m: Modelo, c: Coleccion, ancha: Boolean) {
    val volver = { m.ultimoFoco = "coleccion${c.clave}"; m.coleccion = null }
    BackHandler { volver() }
    // Las cortas en la TV salen en fila, con su avance; las largas, en cuadrícula.
    val enFila = ancha && c.pelis.size <= 40
    val items by produceState(emptyList<Item>(), c) { if (enFila) value = m.pelisDe(c) }
    val titulo = if (c.grupo == Colecciones.DECADA) "Las más nuevas primero" else "En orden"
    if (m.ultimoFoco == AL_ABRIR) {
        if (!enFila) m.ultimoFoco = "coleccion${c.pelis.first().id}"
        else items.firstOrNull()?.let { m.ultimoFoco = "$titulo${it.cuenta}${it.tipo}${it.ext}" }
    }
    Box(Modifier.fillMaxSize()) {
        if (c.fondo.isNotEmpty()) {
            AsyncImage(c.fondo, null, Modifier.fillMaxWidth().height(if (ancha) 420.dp else 260.dp), contentScale = ContentScale.Crop, alpha = 0.45f)
            Box(Modifier.fillMaxWidth().height(if (ancha) 421.dp else 261.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Noche))))
        }
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.padding(20.dp, 14.dp), verticalAlignment = Alignment.CenterVertically) {
                BotonIcono(Icons.AutoMirrored.Filled.ArrowBack, "Volver a colecciones") { volver() }; Spacer(Modifier.width(14.dp))
                Column {
                    Text(c.nombre, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(cuantas(c.total), color = Color(0xFFD5DCF2), style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (enFila) FilaCine(m, titulo, items)
            else LazyVerticalGrid(
                GridCells.Adaptive(if (ancha) 128.dp else 105.dp), Modifier.fillMaxSize().sinSalir(),
                contentPadding = PaddingValues(20.dp, 6.dp, 20.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) { items(c.pelis, { it.id }) { p -> Tarjeta(p.nombre, p.logo, false, Modifier.recordar(m, "coleccion${p.id}"), nota = p.nota, largo = { m.favoritoPeli(p) }, tipo = Tipo.PELI) { m.abrirPeli(p) } } }
        }
    }
}

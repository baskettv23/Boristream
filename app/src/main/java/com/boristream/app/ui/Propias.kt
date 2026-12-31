package com.boristream.app.ui

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.paging.compose.collectAsLazyPagingItems
import com.boristream.app.datos.*
import kotlinx.coroutines.delay
import java.util.Date

/** Mismas claves que ICONOS en docs/panel.js. */
fun iconoPropio(k: String): ImageVector = when (k) {
    "bandera" -> Icons.Default.Flag; "noticias" -> Icons.Default.Newspaper; "novelas" -> Icons.Default.TheaterComedy; "ninos" -> Icons.Default.ChildCare
    "musica" -> Icons.Default.MusicNote; "cine" -> Icons.Default.LocalMovies; "mundo" -> Icons.Default.Public; "fe" -> Icons.Default.Church
    "hogar" -> Icons.Default.Restaurant; "naturaleza" -> Icons.Default.Pets; "radio" -> Icons.Default.Radio; else -> Icons.Default.Star
}

@Composable
fun FiltroChip(t: String, n: Int, si: Boolean, alPulsar: () -> Unit) = Pildora("$t  ${"%,d".format(n)}", si, alPulsar = alPulsar)

/** Eventos del panel, con cuenta regresiva hasta que empiezan. Al terminar se quitan solos. */
@Composable
fun Carteles(m: Modelo, todos: List<Evento>, ancha: Boolean) {
    var ahora by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val vida = LocalLifecycleOwner.current
    LaunchedEffect(Unit) { vida.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { while (true) { ahora = System.currentTimeMillis(); delay(1000 - ahora % 1000) } } }
    val l = todos.filter { ahora < it.fin }
    if (l.size == 1) Cartel(m, l[0], ahora, false, Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().widthIn(max = 760.dp))
    else if (l.isNotEmpty()) LazyRow(contentPadding = PaddingValues(16.dp, 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(l, { it.id }) { Cartel(m, it, ahora, true, if (ancha) Modifier.width(440.dp) else Modifier.fillParentMaxWidth(0.88f)) }
    }
}

@Composable
private fun Cartel(m: Modelo, e: Evento, ahora: Long, varios: Boolean, mod: Modifier) {
    val vivo = ahora >= e.inicio
    val forma = RoundedCornerShape(26.dp)
    val c = LocalContext.current
    val hora = remember(e.inicio) { DateFormat.getTimeFormat(c).format(Date(e.inicio)) }
    Column(
        mod.recordar(m, "evento${e.id}").pulsable(forma, 1.02f) { m.verEvento(e) }
            .background(Brush.linearGradient(if (vivo) listOf(BanderaRojo, Color(0xFF7A0F22)) else listOf(Color(0xFF1B5BD0), BanderaAzulHondo)))
            .estrellaDeFondo(0.8f).border(1.dp, Color(0x33FFFFFF), forma).padding(20.dp, 18.dp),
    ) {
        Row(Modifier.background(if (vivo) Color.White else Color(0x33FFFFFF), CircleShape).padding(12.dp, 5.dp), verticalAlignment = Alignment.CenterVertically) {
            if (vivo) { Box(Modifier.size(8.dp).background(BanderaRojo, CircleShape)); Spacer(Modifier.width(7.dp)) }
            Text(if (vivo) "En vivo ahora" else "${Extras.dia(e.inicio, ahora)}, $hora", color = if (vivo) Color(0xFF7A0F22) else Color.White, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(10.dp))
        Text(e.titulo, color = Color.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (e.detalle.isNotEmpty() || varios) Text(e.detalle.ifEmpty { " " }, color = Color(0xFFE3E9FA), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (vivo) Spacer(Modifier.weight(1f)) else Row(Modifier.weight(1f), Arrangement.spacedBy(14.dp)) {
                Extras.falta(e.inicio - ahora).forEach { (n, t) ->
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text("$n", Modifier.alignByBaseline(), color = Color.White, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Text(t, Modifier.padding(start = 4.dp).alignByBaseline(), softWrap = false, color = Color(0xFFE3E9FA), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            Row(Modifier.background(Color.White, CircleShape).padding(18.dp, 11.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.PlayArrow, null, tint = BanderaAzulHondo, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(6.dp))
                Text(if (vivo) "Ver ahora" else "Ver canal", color = BanderaAzulHondo, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
fun ElegirCanal(m: Modelo, e: Evento, l: List<Pair<Cuenta, Item>>) {
    val foco = remember { FocusRequester() }
    LaunchedEffect(e) { withFrameNanos { }; runCatching { foco.requestFocus() } }
    Ventana({ m.opciones = null }, 420.dp) {
        Text(e.titulo, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text("Escoge dónde verlo. Si uno falla, prueba otro.", color = Suave, textAlign = TextAlign.Center)
        Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
            l.forEachIndexed { n, (c, i) -> Opcion(i.nombre, false, if (n == 0) Modifier.focusRequester(foco) else Modifier, Icons.Default.LiveTv, c.nombre) { m.opciones = null; m.abrir(i) } }
        }
    }
}

/** Accesos a las secciones creadas en el panel; en el celular no caben en el menú de abajo. */
@Composable
fun TusSecciones(m: Modelo, l: List<Propia>) = LazyRow(contentPadding = PaddingValues(20.dp, 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    item("colecciones") {
        Row(Modifier.recordar(m, "colecciones").heightIn(min = 52.dp).pulsable(CircleShape) { m.irAColecciones() }.background(Alta).padding(18.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.CollectionsBookmark, null, tint = Turquesa, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(10.dp))
            Text("Colecciones", fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
    items(l, { it.id }) { p ->
        Row(Modifier.recordar(m, "propia${p.id}").heightIn(min = 52.dp).pulsable(CircleShape) { m.irA(p) }.background(Alta).padding(18.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(iconoPropio(p.icono), null, tint = Turquesa, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(10.dp))
            Text(p.nombre, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
    }
}

/** Categorías de todos los servidores que se movieron a esta sección en el panel. */
@Composable
fun PantallaPropia(m: Modelo, ancha: Boolean) {
    val corte by m.corte.collectAsStateWithLifecycle()
    val extras by m.ajustes.extras.collectAsStateWithLifecycle()
    val trozos by m.trozos.collectAsStateWithLifecycle()
    val items = m.itemsPropios.collectAsLazyPagingItems()
    val rejilla = rememberLazyGridState()
    val tipos = listOf(Tipo.VIVO to "Canales", Tipo.PELI to "Películas", Tipo.SERIE to "Series").filter { (t, _) -> trozos.any { it.tipo == t } }
    LaunchedEffect(trozos, corte) {
        if (trozos.isNotEmpty() && tipos.none { it.first == corte.tipo }) m.corte.value = Corte(corte.seccion, tipos[0].first)
        else if (trozos.isNotEmpty() && corte.cuenta != 0L && trozos.none { it.cuenta == corte.cuenta && it.tipo == corte.tipo && it.cat == corte.cat }) m.corte.value = Corte(corte.seccion, corte.tipo)
    }
    var previo by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(corte.toString()) }
    LaunchedEffect(corte) { if (previo != corte.toString()) { previo = corte.toString(); rejilla.scrollToItem(0) } }
    val suyos = trozos.filter { it.tipo == corte.tipo }
    val canal = corte.tipo == Tipo.VIVO
    val varios = suyos.map { it.cuenta }.distinct().size > 1
    Column(Modifier.fillMaxSize()) {
        Text(extras.secciones.firstOrNull { it.id == corte.seccion }?.nombre.orEmpty(), Modifier.padding(20.dp, 16.dp, 20.dp, 4.dp), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        if (tipos.size > 1) LazyRow(contentPadding = PaddingValues(20.dp, 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(tipos, { it.first }) { (t, n) -> FiltroChip(n, trozos.filter { it.tipo == t }.sumOf { it.total }, t == corte.tipo) { m.corte.value = Corte(corte.seccion, t) } }
        }
        if (suyos.size > 1) LazyRow(contentPadding = PaddingValues(20.dp, 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item { FiltroChip("Todo", suyos.sumOf { it.total }, corte.cuenta == 0L) { m.corte.value = Corte(corte.seccion, corte.tipo) } }
            items(suyos, { "${it.cuenta}|${it.cat}" }) { t ->
                FiltroChip(t.titulo + if (varios) " · ${m.cuentas.value.orEmpty().firstOrNull { it.id == t.cuenta }?.nombre.orEmpty()}" else "", t.total, t.cuenta == corte.cuenta && t.cat == corte.cat) { m.corte.value = Corte(corte.seccion, corte.tipo, t.cuenta, t.cat) }
            }
        }
        if (items.itemCount == 0) Vacio(iconoPropio(extras.secciones.firstOrNull { it.id == corte.seccion }?.icono.orEmpty()), "Todavía no hay nada aquí. Si acabas de entrar, espera a que carguen tus servidores.")
        else if (canal) key(corte) { Canales(m, items.itemCount, items.peek(0), ancha, "propia", rejilla) { items[it] } }
        else LazyVerticalGrid(
            GridCells.Adaptive(if (canal) (if (ancha) 170.dp else 150.dp) else if (ancha) 135.dp else 105.dp), Modifier.fillMaxSize(), rejilla,
            contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(items.itemCount) { n ->
                val i = items[n]
                if (i == null) Tarjeta("", "", canal) {}
                else key(i.id) { Tarjeta(i.nombre, i.logo, canal, Modifier.recordar(m, "propia${i.cuenta}${i.tipo}${i.ext}"), nota = i.nota, largo = { m.favorito(i) }, tipo = i.tipo) { m.abrir(i) } }
            }
        }
    }
}

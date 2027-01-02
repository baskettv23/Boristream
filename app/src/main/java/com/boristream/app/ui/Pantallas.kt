package com.boristream.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import coil.request.ImageRequest
import com.boristream.app.R
import kotlinx.coroutines.delay
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.collectAsLazyPagingItems
import coil.compose.AsyncImage
import com.boristream.app.datos.*
import com.boristream.app.player.PlayerActivity
import kotlinx.coroutines.CancellationException

/** Recuerda qué tarjeta tenía el foco para volver a ella al cerrar una ficha. */
fun Modifier.recordar(m: Modelo, clave: String): Modifier = composed {
    val f = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (m.ultimoFoco == clave) { withFrameNanos { }; runCatching { f.requestFocus() } } }
    focusRequester(f).onFocusChanged { if (it.isFocused) m.ultimoFoco = clave }
}

@Composable
private fun FilaItems(m: Modelo, titulo: String, l: List<Item>) {
    if (l.isEmpty()) return
    Column {
        Titulo(titulo, Modifier.padding(horizontal = 20.dp))
        LazyRow(contentPadding = PaddingValues(20.dp, 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(l, { it.id }) { i ->
                val canal = i.tipo == Tipo.VIVO
                if (canal) CanalCuadro(i, Modifier.width(108.dp).recordar(m, "$titulo${i.cuenta}${i.tipo}${i.ext}"), { m.favorito(i) }) { m.abrir(i) }
                else Tarjeta(i.nombre, i.logo, false, Modifier.width(138.dp).recordar(m, "$titulo${i.cuenta}${i.tipo}${i.ext}"), nota = i.nota, largo = { m.favorito(i) }, tipo = i.tipo) { m.abrir(i) }
            }
        }
    }
}

@Composable
fun PantallaInicio(m: Modelo, ancha: Boolean) {
    val cuenta by m.cuenta.collectAsStateWithLifecycle()
    val seguir by m.seguir.collectAsStateWithLifecycle()
    val ultimos by m.ultimos.collectAsStateWithLifecycle()
    val aviso by m.ajustes.aviso.collectAsStateWithLifecycle()
    val extras by m.ajustes.extras.collectAsStateWithLifecycle()
    val deportes by m.primerosDeportes.collectAsStateWithLifecycle()
    val canales by m.canales.collectAsStateWithLifecycle()
    val pelis by m.pelisNuevas.collectAsStateWithLifecycle()
    val series by m.seriesNuevas.collectAsStateWithLifecycle()
    val conteos by m.conteos.collectAsStateWithLifecycle()
    val elegidas by m.portada.collectAsStateWithLifecycle()
    val perfil by m.perfil.collectAsStateWithLifecycle()
    val fiesta = remember(extras) { m.ajustes.fiestaDeHoy() }
    val favs = listOf(Tipo.VIVO, Tipo.PELI, Tipo.SERIE).map { m.favoritos(it).collectAsStateWithLifecycle().value }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item("tope") { Spacer(Modifier.height(1.dp)) } // lo que carga después no queda escondido por encima
        // En pantallas grandes el servidor y los ajustes están en el menú de arriba.
        if (!ancha) item {
            Row(Modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Image(painterResource(R.drawable.logo), null, Modifier.size(42.dp))
                Spacer(Modifier.weight(1f))
                Boton(cuenta?.nombre ?: "Servidores", Modifier.widthIn(max = 190.dp).semantics { contentDescription = "Cambiar servidor" }, Icons.Default.Public, principal = false) { m.seccion = Seccion.SERVIDORES }
                BotonIcono(Icons.Default.Settings, "Ajustes") { m.irAjustes() }
                BotonPerfil(m, perfil)
            }
        }
        fiesta?.takeIf { it.saludo.isNotEmpty() }?.let { f -> item("fiesta") {
            Row(Modifier.padding(horizontal = 20.dp).clip(RoundedCornerShape(20.dp)).background(Brush.horizontalGradient(listOf(Alta, Superficie))).padding(16.dp, 12.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Icon(Icons.Default.Celebration, null, tint = Turquesa); Text(f.saludo, color = Turquesa, fontWeight = FontWeight.Bold)
            }
        } }
        if (extras.eventos.isNotEmpty() && !perfil.ninos) item { Carteles(m, extras.eventos, ancha) }
        // Lo que se escogió en el panel va antes que todo lo demás.
        if (elegidas.isNotEmpty()) item("elegidas") { if (ancha) FilaCine(m, "Recomendadas", elegidas) else Portada(m, elegidas, true) }
        if (!ancha && conteos.isNotEmpty()) item { Accesos(m, conteos) }
        if (!ancha && (extras.secciones.isNotEmpty() || conteos.any { it.tipo == Tipo.PELI && it.total > 0 })) item { TusSecciones(m, extras.secciones) }
        if (aviso.isNotEmpty() && !perfil.ninos) item { AvisoGrupo(m, Modifier.padding(horizontal = 20.dp)) }
        m.version?.let { v ->
            item {
                Row(Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Superficie).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text("Hay una versión nueva", fontWeight = FontWeight.Bold); Text("${v.nombre} · ${v.bytes / 1_000_000} MB", color = Suave) }
                    Boton(m.avance?.let { "${(it * 100).toInt()} %" } ?: "Actualizar") { m.instalar(v) }
                }
            }
        }
        if (seguir.isNotEmpty()) item {
            Titulo("Seguir viendo", Modifier.padding(horizontal = 20.dp))
            LazyRow(contentPadding = PaddingValues(20.dp, 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items(seguir, { it.tipo + it.ext }) { p ->
                    Tarjeta(p.nombre, p.logo, false, Modifier.width(130.dp).recordar(m, "seguir${p.ext}"), (p.posicion.toFloat() / p.duracion.coerceAtLeast(1)).coerceIn(0.02f, 1f), largo = { m.olvidar(p) }) { m.continuar(p) }
                }
            }
        }
        if (m.nuevos.isNotEmpty()) item("nuevos") {
            Titulo("Capítulos nuevos", Modifier.padding(horizontal = 20.dp))
            LazyRow(contentPadding = PaddingValues(20.dp, 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items(m.nuevos.toList(), { it.first.id }) { (i, cual) -> Tarjeta("$cual · ${i.nombre}", i.logo, false, Modifier.width(130.dp).recordar(m, "nuevo${i.ext}"), tipo = Tipo.SERIE) { m.abrir(i) } }
            }
        }
        val portada = if (elegidas.isNotEmpty()) emptyList() else pelis.filter { it.logo.isNotBlank() }.take(5).zip(series.filter { it.logo.isNotBlank() }.take(5) + List(5) { null }).flatMap { (p, s) -> listOfNotNull(p, s) }.ifEmpty { series.filter { it.logo.isNotBlank() }.take(6) }.take(8)
        if (!ancha && portada.isNotEmpty()) item { Portada(m, portada) }
        if (ancha && pelis.isNotEmpty()) item { FilaCine(m, "Películas recientes", pelis) }
        if (ancha && series.isNotEmpty()) item { FilaCine(m, "Series recientes", series) }
        if (favs[0].isNotEmpty()) item { FilaItems(m, "Canales favoritos", favs[0]) }
        if (favs[1].isNotEmpty()) item { Fila(m, "Películas favoritas", favs[1], ancha) }
        if (favs[2].isNotEmpty()) item { Fila(m, "Series favoritas", favs[2], ancha) }
        if (ultimos.isNotEmpty()) item { FilaItems(m, "Últimos canales", ultimos) }
        if (deportes.isNotEmpty()) item { FilaItems(m, "Deportes en vivo", deportes) }
        if (canales.isNotEmpty()) item { FilaItems(m, "Canales", canales) }
        if (!ancha && pelis.isNotEmpty()) item { FilaItems(m, "Películas recientes", pelis) }
        if (!ancha && series.isNotEmpty()) item { FilaItems(m, "Series recientes", series) }
    }
}

/** Tres accesos con los colores de la bandera y lo que trae el servidor en uso. */
@Composable
private fun Accesos(m: Modelo, conteos: List<Conteo>) {
    val n = conteos.associate { it.tipo to it.total }
    Row(Modifier.padding(horizontal = 20.dp, vertical = 4.dp).widthIn(max = 760.dp), Arrangement.spacedBy(10.dp)) {
        listOf(
            listOf(Seccion.TV, Tipo.VIVO, "canales", Icons.Default.LiveTv), listOf(Seccion.PELIS, Tipo.PELI, "películas", Icons.Default.Movie), listOf(Seccion.SERIES, Tipo.SERIE, "series", Icons.Default.VideoLibrary),
        ).forEachIndexed { k, (s, tipo, que, icono) ->
            val total = n[tipo as String] ?: 0
            if (total > 0) {
                val fondo = listOf(listOf(BanderaRojo, Color(0xFFA3122A)), listOf(Color.White, Color(0xFFDCE5FA)), listOf(Color(0xFF1B5BD0), BanderaAzul))[k]
                val tinta = if (k == 1) BanderaAzulHondo else Color.White
                Column(Modifier.weight(1f).pulsable(RoundedCornerShape(20.dp), 1.03f) { m.seccion = s as Seccion }.background(Brush.linearGradient(fondo)).padding(14.dp, 12.dp)) {
                    Icon(icono as androidx.compose.ui.graphics.vector.ImageVector, null, tint = tinta, modifier = Modifier.size(24.dp)); Spacer(Modifier.height(10.dp))
                    Text((s as Seccion).titulo, color = tinta, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("%,d %s".format(total, que), color = tinta, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Portada grande que va pasando por lo más nuevo. En el celular también se desliza con el dedo. */
@Composable
fun Portada(m: Modelo, l: List<Item>, elegidas: Boolean = false) {
    var n by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(0) }
    var toque by remember { mutableIntStateOf(0) }
    val i = l[n.mod(l.size)]
    val vida = androidx.lifecycle.compose.LocalLifecycleOwner.current
    // Si el que está a la vista tiene tráiler, el póster lo pone ahí mismo y espera a que termine.
    val modo by m.ajustes.previas.collectAsStateWithLifecycle()
    val c = androidx.compose.ui.platform.LocalContext.current
    var trailer by remember { mutableStateOf("") }
    var clip by remember { mutableStateOf(false) }
    var suena by remember { mutableStateOf(false) }
    LaunchedEffect(l.size, toque) { vida.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { while (true) { delay(8_000); if (!suena) n++ } } }
    LaunchedEffect(i.id, modo) { trailer = ""; clip = false; suena = false; if (modo > 0 && !conDatos(c)) { delay(1500); val f = m.fichaRapida(i); if (m.ajustes.posters.value == 0) clip = f != null else trailer = f?.trailer.orEmpty() } }
    val forma = RoundedCornerShape(28.dp)
    var arrastre by remember { mutableFloatStateOf(0f) }
    Box(
        Modifier.padding(horizontal = 16.dp, vertical = 8.dp).fillMaxWidth().height(420.dp).clip(forma).background(Superficie).border(1.dp, Color(0x26FFFFFF), forma)
            .pointerInput(l.size) { detectHorizontalDragGestures(onDragStart = { arrastre = 0f }, onDragEnd = { if (arrastre < -80) n++ else if (arrastre > 80) n--; toque++ }) { _, d -> arrastre += d } },
    ) {
        Crossfade(i, animationSpec = tween(500), label = "portada") { x ->
            Box(Modifier.fillMaxSize()) {
                Difuso(x.logo, Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color(0x33000000), 0.45f to Color(0x66000000), 1f to Noche)))
                Column(Modifier.fillMaxSize().padding(20.dp, 20.dp, 20.dp, 92.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.weight(1f), Alignment.Center) {
                        if (x.id == i.id && clip) key(x.id) { Previa(m, x, Modifier.fillMaxWidth().aspectRatio(16f / 9), 600_000, 45_000) { suena = it } }
                        if (x.id == i.id && trailer.isNotEmpty()) Trailer(trailer, modo == 2, Modifier.fillMaxWidth().aspectRatio(16f / 9), { suena = true }) { trailer = ""; suena = false }
                        val velo by androidx.compose.animation.core.animateFloatAsState(if (x.id == i.id && suena) 0f else 1f, tween(450), label = "velo")
                        AsyncImage(x.logo, null, Modifier.fillMaxHeight().aspectRatio(2f / 3).graphicsLayer { alpha = velo }.clip(RoundedCornerShape(18.dp)), contentScale = ContentScale.Crop)
                    }
                    Spacer(Modifier.height(12.dp)); DatosPortada(x, elegidas)
                }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(28.dp, 0.dp, 28.dp, 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Boton("Ver más", icono = Icons.Default.PlayArrow) { m.abrir(i) }
                BotonIcono(Icons.Default.FavoriteBorder, "Guardar en favoritos") { m.favorito(i) }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                l.indices.forEach { k ->
                    val si = k == n.mod(l.size)
                    val largo by animateDpAsState(if (si) 20.dp else 6.dp, label = "punto")
                    Box(Modifier.size(largo, 6.dp).background(if (si) Coral else Color(0x66FFFFFF), CircleShape))
                }
            }
        }
    }
}

@Composable
private fun DatosPortada(i: Item, elegida: Boolean) {
    val a = TextAlign.Center
    Text(listOfNotNull(if (elegida) "Recomendada" else if (i.tipo == Tipo.SERIE) "Serie nueva" else "Película nueva", i.nota.toFloatOrNull()?.takeIf { it > 0 }?.let { "★ %.1f".format(java.util.Locale.US, it) }).joinToString("  ·  "), color = Color.White, style = MaterialTheme.typography.labelLarge, textAlign = a)
    Text(i.nombre, color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = a, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** Fondo desenfocado: la imagen se carga diminuta y se estira, así funciona igual en cualquier Android. */
@Composable
fun Difuso(url: String, m: Modifier) = AsyncImage(
    ImageRequest.Builder(androidx.compose.ui.platform.LocalContext.current).data(url).size(24).crossfade(true).build(), null, m,
    contentScale = ContentScale.Crop, filterQuality = FilterQuality.High, alpha = 0.75f,
)

/** Mensaje que quien administra manda a todo el grupo. */
@Composable
private fun AvisoGrupo(m: Modelo, mod: Modifier = Modifier) {
    val t by m.ajustes.aviso.collectAsStateWithLifecycle()
    if (t.isNotEmpty()) Row(mod.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color(0xFF4A1524)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Campaign, "Aviso", tint = Coral); Spacer(Modifier.width(12.dp)); Text(t)
    }
}

/** Todos los servidores a la vista, con su estado y lo que trae cada uno. */
@Composable
fun PantallaServidores(m: Modelo) {
    val cuentas by m.cuentas.collectAsStateWithLifecycle()
    val activa by m.cuenta.collectAsStateWithLifecycle()
    val totales by m.totales.collectAsStateWithLifecycle()
    val aviso by m.ajustes.aviso.collectAsStateWithLifecycle()
    val auto by m.ajustes.sincAuto.collectAsStateWithLifecycle()
    val l = cuentas.orEmpty()
    var codigo by remember { mutableStateOf(false) }
    var borrar by remember { mutableStateOf<Cuenta?>(null) }
    LaunchedEffect(l.map { it.id }) { if (l.isNotEmpty()) m.revisar() }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Servidores", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("${l.size} servidores · ${l.count { m.estados[it.id]?.bien == true }} activos", color = Suave)
                }
                BotonIcono(Icons.Default.Refresh, "Comprobar servidores") { m.revisar(true) }
            }
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(vertical = 4.dp)) {
                item { Boton("Mi código", icono = Icons.Default.Key, principal = l.isEmpty()) { codigo = true } }
                item { Boton(if (auto) "Sinc. auto: sí" else "Sinc. auto: no", icono = Icons.Default.Sync, principal = false) { m.ponerSincAuto(!auto) } }
            }
        }
        if (aviso.isNotEmpty()) item { AvisoGrupo(m) }
        if (l.isEmpty()) item {
            Row(Modifier.fillMaxWidth().padding(24.dp), Arrangement.Center, Alignment.CenterVertically) {
                if (m.buscando) { CircularProgressIndicator(Modifier.size(22.dp), color = Turquesa); Spacer(Modifier.width(12.dp)); Text("Cargando servidores…", color = Suave) }
                else Text("Toca Mi código y escribe el que te dieron para ver tus servidores.", color = Suave)
            }
        }
        items(l, { it.id }) { c ->
            val n = totales.filter { it.cuenta == c.id }.associate { it.tipo to it.total }
            val e = m.estados[c.id]
            val trae = listOf(Tipo.VIVO to "canales", Tipo.PELI to "películas", Tipo.SERIE to "series").mapNotNull { (t, x) -> n[t]?.let { "%,d %s".format(it, x) } }.joinToString(" · ")
            val mio = c.origen.isEmpty()
            TarjetaServidor(
                c.nombre + if (mio) "  ·  Añadido aquí" else "", c.region, trae, if (e == null) "Comprobando…" else e.texto,
                if (e == null) Suave else if (e.bien) Color(0xFF3DDC84) else Coral,
                if (m.trabajando == c.id) "Actualizando…" else if (c.sincronizada > 0) "Actualizado" else "", c.id == activa?.id && m.ajustes.activa.collectAsStateWithLifecycle().value == c.id,
                Modifier.recordar(m, "servidor${c.id}"),
                largo = { if (mio) m.conPin("Escribe el PIN para borrar") { borrar = c } else m.aviso = "Este servidor se quita desde el panel." },
            ) { m.entrar(c) }
        }
    }
    if (codigo) CodigoGrupo(m) { codigo = false }
    borrar?.let { c -> Confirmar("¿Borrar ${c.nombre}?", "Se quita solo de este equipo, con sus favoritos y su historial.", "Borrar", { borrar = null }) { m.borrar(c) } }
}

@Composable
private fun TarjetaServidor(nombre: String, region: String, trae: String, estado: String, tinta: Color, sinc: String, activo: Boolean, mod: Modifier = Modifier, largo: (() -> Unit)? = null, alPulsar: () -> Unit) {
    val forma = RoundedCornerShape(24.dp)
    Box(mod.fillMaxWidth().height(132.dp).pulsable(forma, 1.02f, largo, alPulsar).fondoRegion(region)
        .then(if (activo) Modifier.border(2.dp, Coral, forma) else Modifier).padding(18.dp, 14.dp)) {
        Column(Modifier.align(Alignment.TopStart).fillMaxWidth(0.62f)) {
            Text(nombre, color = Suave, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (region.isNotEmpty()) Text(region, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth(0.72f)) {
            if (trae.isNotEmpty()) Text(trae, color = Suave, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).background(tinta, androidx.compose.foundation.shape.CircleShape)); Spacer(Modifier.width(7.dp))
                Text(listOf(estado, sinc).filter { it.isNotEmpty() }.joinToString("  ·  "), color = tinta, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (activo) Icon(Icons.Default.CheckCircle, "En uso", tint = Coral, modifier = Modifier.align(Alignment.TopEnd).background(Noche, androidx.compose.foundation.shape.CircleShape).size(26.dp))
        else Icon(Icons.Default.ChevronRight, null, tint = Claro, modifier = Modifier.align(Alignment.TopEnd))
    }
}

/** Todo lo deportivo del servidor en uso, con un filtro por deporte. */
@Composable
fun PantallaDeportes(m: Modelo, ancha: Boolean) {
    val cual by m.deporte.collectAsStateWithLifecycle()
    val conteos by m.conteoDeportes.collectAsStateWithLifecycle()
    val items = m.itemsDeportes.collectAsLazyPagingItems()
    val rejilla = rememberLazyGridState()
    val vivos = conteos.filter { it.tipo == Tipo.VIVO }.associate { it.deporte to it.total }
    val repes = conteos.filter { it.tipo == Tipo.PELI }.sumOf { it.total }
    val filtros = listOf(Triple("", "Todo", vivos.values.sum())) + Deportes.tipos.mapNotNull { (k, t) -> vivos[k]?.let { Triple(k, t, it) } } + listOfNotNull(if (repes > 0) Triple(REPETICIONES, "Repeticiones", repes) else null)
    LaunchedEffect(filtros) { if (conteos.isNotEmpty() && filtros.none { it.first == cual }) m.deporte.value = "" }
    var previo by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(cual) }
    LaunchedEffect(cual) { if (previo != cual) { previo = cual; rejilla.scrollToItem(0) } }
    val canal = cual != REPETICIONES
    Column(Modifier.fillMaxSize()) {
        if (!ancha) Text("Deportes", Modifier.padding(20.dp, 16.dp, 20.dp, 4.dp), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        if (conteos.isNotEmpty()) LazyRow(contentPadding = PaddingValues(20.dp, 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(filtros, { it.first }) { (k, t, n) -> Pildora("$t  ${"%,d".format(n)}", k == cual) { m.deporte.value = k } }
        }
        if (items.itemCount == 0) Vacio(Icons.Default.SportsBasketball, "No encontré deportes en este servidor. Prueba con otro.")
        else if (canal) key(cual) { Canales(m, items.itemCount, items.peek(0), ancha, "deportes", rejilla) { items[it] } }
        else LazyVerticalGrid(
            GridCells.Adaptive(if (canal) (if (ancha) 170.dp else 150.dp) else if (ancha) 135.dp else 105.dp), Modifier.fillMaxSize(), rejilla,
            contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(items.itemCount) { n ->
                val i = items[n]
                if (i == null) Tarjeta("", "", canal) {}
                else key(i.ext) { Tarjeta(i.nombre, i.logo, i.tipo == Tipo.VIVO, Modifier.recordar(m, "deportes${i.tipo}${i.ext}"), nota = i.nota, largo = { m.favorito(i) }, tipo = i.tipo) { m.abrir(i) } }
            }
        }
    }
}

@Composable
fun PantallaBuscar(m: Modelo) {
    val t by m.texto.collectAsStateWithLifecycle()
    val r by m.resultados.collectAsStateWithLifecycle()
    val cuenta by m.cuenta.collectAsStateWithLifecycle()
    var campo by remember { mutableStateOf(t) }
    val extras by m.ajustes.extras.collectAsStateWithLifecycle()
    val pedir = extras.pedidos.isNotEmpty() && r.isNotEmpty() && campo.trim().length >= 2
    Column(Modifier.fillMaxSize()) {
        Campo(campo, "Buscar en todos tus servidores", Modifier.padding(20.dp, 16.dp, 20.dp, 4.dp), fin = {}) { campo = it; m.texto.value = it }
        if (campo.trim().length < 2) Vacio(Icons.Default.Search, "Escribe al menos 2 letras.")
        else if (pedir && r.values.all { it.isEmpty() }) Column(Modifier.fillMaxWidth().padding(20.dp, 40.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
            Text("No encontré nada con ese nombre.", color = Suave); Boton("Pedir «${campo.trim()}»", icono = Icons.Default.Send) { m.pidiendo = campo.trim() }
        }
        else if (r.isNotEmpty() && r.values.all { it.isEmpty() }) Vacio(Icons.Default.SearchOff, "No encontré nada con ese nombre.")
        else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            // Primero todo lo del servidor en uso; después, los demás.
            val filas = listOf(Tipo.VIVO to "Canales", Tipo.PELI to "Películas", Tipo.SERIE to "Series")
                .flatMap { (tipo, titulo) -> r[tipo].orEmpty().groupBy { it.cuenta }.map { (c, l) -> Triple(titulo, c, l) } }
                .sortedBy { it.second != cuenta?.id }
            items(filas, { it.first + it.second }) { (titulo, c, l) ->
                FilaItems(m, listOf(titulo, m.nombreDe(c)).filter { it.isNotEmpty() }.joinToString(" · "), l)
            }
            if (pedir) item("pedir") { Box(Modifier.fillMaxWidth().padding(20.dp), Alignment.Center) { Boton("¿No está? Pedir «${campo.trim()}»", icono = Icons.Default.Send, principal = false) { m.pidiendo = campo.trim() } } }
        }
    }
}

@Composable
fun PantallaFicha(m: Modelo, i: Item, ancha: Boolean) {
    val fav by m.esFavorito(i).collectAsStateWithLifecycle(false)
    var ficha by remember { mutableStateOf(Ficha(nota = i.nota)) }
    var eps by remember { mutableStateOf<List<Episodio>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var vuelta by remember { mutableIntStateOf(0) }
    var temporada by remember { mutableIntStateOf(-1) }
    val serie = i.tipo == Tipo.SERIE
    LaunchedEffect(Unit) { if (serie) m.serieAbierta(i) }
    val avances by m.progresoSerie(i).collectAsStateWithLifecycle(emptyList())
    var previo by remember { mutableStateOf<Progreso?>(null) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { vuelta++; onPauseOrDispose { } }
    LaunchedEffect(vuelta) { if (!serie) previo = m.progreso(i) }
    LaunchedEffect(error == null) {
        if (!serie) ficha = m.ficha(i)
        else if (eps == null && error == null) try { val (f, l) = m.serie(i); ficha = f; eps = l }
        catch (e: CancellationException) { throw e } catch (e: Exception) { error = Repositorio.mensaje(e) }
    }
    val ultimo = avances.maxByOrNull { it.fecha }?.let { p -> eps?.firstOrNull { it.ext == p.ext } }
    val temporadas = remember(eps) { eps.orEmpty().map { it.temporada }.distinct() }
    LaunchedEffect(temporadas) { if (temporadas.isNotEmpty() && temporada !in temporadas) temporada = ultimo?.temporada ?: temporadas.first() }
    val foco = remember { FocusRequester() }
    val listo = !serie || !eps.isNullOrEmpty()
    LaunchedEffect(listo) { withFrameNanos { }; runCatching { foco.requestFocus() } }
    val ver: (Episodio) -> Unit = { e -> eps?.let { l -> m.ver(l.map { m.pase(it, i) }, l.indexOf(e)) } }

    Box(Modifier.fillMaxSize()) {
        if (ficha.fondo.isNotEmpty() || i.logo.isNotBlank()) {
            if (ficha.fondo.isEmpty()) Difuso(i.logo, Modifier.fillMaxWidth().height(440.dp))
            else AsyncImage(ficha.fondo, null, Modifier.fillMaxWidth().height(440.dp), contentScale = ContentScale.Crop, alpha = 0.5f)
            Box(Modifier.fillMaxWidth().height(440.dp).background(Brush.verticalGradient(listOf(Color(0x80000000), Noche))))
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    val (imagen, rota) = cartel(i.nombre, i.logo, i.tipo)
                    if (imagen.isNotBlank()) AsyncImage(imagen, null, onError = { rota() }, modifier = Modifier.width(if (ancha) 190.dp else 110.dp).aspectRatio(2f / 3).clip(RoundedCornerShape(12.dp)).background(Alta), contentScale = ContentScale.Crop)
                    Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
                        Text(i.nombre, style = if (ancha) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        val datos = listOfNotNull(ficha.anio.ifBlank { null }, ficha.duracion.takeIf { it > 0 }?.let(::duracion), ficha.tmdb.ifEmpty { ficha.nota }.takeIf { it.isNotBlank() && it.toFloatOrNull() != 0f }?.let { if (ficha.tmdb.isEmpty()) "★ $it" else "★ TMDB $it" }, ficha.genero.ifBlank { null })
                        if (datos.isNotEmpty()) Text(datos.joinToString("  ·  "), color = Claro, style = MaterialTheme.typography.bodyMedium)
                        if (ancha) Resumen(ficha)
                        if (ancha) BotonTrailer(ficha)
                        if (ancha) Acciones(m, i, serie, listo, previo, ultimo, fav, foco, ver, eps)
                    }
                }
            }
            if (ancha && ficha.donde.isNotEmpty()) item("donde") { Tambien(m, ficha) }
            if (!ancha) { item { Acciones(m, i, serie, listo, previo, ultimo, fav, foco, ver, eps) }; if (ficha.trailer.isNotEmpty()) item { BotonTrailer(ficha) }; item { Resumen(ficha) }; if (ficha.donde.isNotEmpty()) item("donde") { Tambien(m, ficha) } }
            if (serie) {
                when {
                    error != null -> item { Text(error!!, color = Coral); Spacer(Modifier.height(8.dp)); Boton("Reintentar", Modifier.focusRequester(foco)) { error = null } }
                    eps == null -> item { CircularProgressIndicator(color = Turquesa) }
                    eps!!.isEmpty() -> item { Text("El servidor no tiene episodios de esta serie.", color = Suave) }
                    else -> {
                        if (temporadas.size > 1) item {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(4.dp)) {
                                items(temporadas) { t -> Boton("Temporada $t", principal = t == temporada) { temporada = t } }
                            }
                        } else item { Titulo("Episodios") }
                        items(eps!!.filter { it.temporada == temporada }, { it.ext }) { e ->
                            val p = avances.firstOrNull { it.ext == e.ext }
                            Opcion("${e.numero}. ${e.nombre}", false, icono = Icons.Default.PlayCircle, detalle = p?.let { "Visto ${PlayerActivity.reloj(it.posicion)} de ${PlayerActivity.reloj(it.duracion)}" }.orEmpty()) { ver(e) }
                        }
                    }
                }
            }
        }
    }
}

/** El tráiler en grande y con sonido. */
@Composable
private fun BotonTrailer(f: Ficha) {
    val c = androidx.compose.ui.platform.LocalContext.current
    if (f.trailer.isNotEmpty()) Boton("Ver tráiler", icono = Icons.Default.Theaters, principal = false) { com.boristream.app.player.TrailerActivity.abrir(c, f.trailer) }
}

@Composable
private fun Resumen(f: Ficha) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    if (f.sinopsis.isNotBlank()) Text(f.sinopsis, maxLines = 8, overflow = TextOverflow.Ellipsis)
    if (f.reparto.isNotBlank()) Text("Con ${f.reparto}", color = Suave, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Acciones(m: Modelo, i: Item, serie: Boolean, listo: Boolean, previo: Progreso?, ultimo: Episodio?, fav: Boolean, foco: FocusRequester, ver: (Episodio) -> Unit, eps: List<Episodio>?) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        BotonIcono(Icons.AutoMirrored.Filled.ArrowBack, "Volver") { m.fichas.removeAt(m.fichas.lastIndex) }
        if (listo) Boton(
            if (serie) ultimo?.let { "Seguir T${it.temporada} E${it.numero}" } ?: "Ver" else previo?.let { "Seguir en ${PlayerActivity.reloj(it.posicion)}" } ?: "Ver",
            Modifier.focusRequester(foco), Icons.Default.PlayArrow,
        ) { if (serie) (ultimo ?: eps?.firstOrNull())?.let(ver) else m.ver(listOf(m.pase(i)), 0) }
        if (!serie && previo != null) Boton("Desde el principio", principal = false) { m.desdeCero(i) }
        Boton(if (fav) "En favoritos" else "Favorito", icono = if (fav) Icons.Default.Favorite else Icons.Default.FavoriteBorder, principal = false) { m.favorito(i) }
    }
}

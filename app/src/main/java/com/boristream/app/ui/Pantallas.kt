package com.boristream.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.grid.items as gridItems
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
import androidx.compose.ui.layout.ContentScale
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
private fun FilaItems(m: Modelo, titulo: String, l: List<Item>, deQuien: Boolean = false) {
    if (l.isEmpty()) return
    Column {
        Titulo(titulo, Modifier.padding(horizontal = 20.dp))
        LazyRow(contentPadding = PaddingValues(20.dp, 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(l, { it.id }) { i ->
                val canal = i.tipo == Tipo.VIVO
                Tarjeta(i.nombre, i.logo, canal, Modifier.width(if (canal) 180.dp else 130.dp).recordar(m, "$titulo${i.cuenta}${i.tipo}${i.ext}"), detalle = if (deQuien) m.nombreDe(i.cuenta) else "", largo = { m.favorito(i) }) { m.abrir(i) }
            }
        }
    }
}

@Composable
fun PantallaInicio(m: Modelo, ancha: Boolean) {
    val cuenta by m.cuenta.collectAsStateWithLifecycle()
    val seguir by m.seguir.collectAsStateWithLifecycle()
    val ultimos by m.ultimos.collectAsStateWithLifecycle()
    val pelis by m.pelisNuevas.collectAsStateWithLifecycle()
    val series by m.seriesNuevas.collectAsStateWithLifecycle()
    val conteos by m.conteos.collectAsStateWithLifecycle()
    val favs = listOf(Tipo.VIVO, Tipo.PELI, Tipo.SERIE).map { m.favoritos(it).collectAsStateWithLifecycle().value }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(cuenta?.nombre.orEmpty(), Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (!ancha) Boton("Servidores", icono = Icons.Default.Dns, principal = false) { m.seccion = Seccion.SERVIDORES }
                }
                val n = conteos.associate { it.tipo to it.total }
                Text("%,d canales · %,d películas · %,d series".format(n[Tipo.VIVO] ?: 0, n[Tipo.PELI] ?: 0, n[Tipo.SERIE] ?: 0), color = Suave, style = MaterialTheme.typography.bodyMedium)
            }
        }
        m.version?.let { v ->
            item {
                Row(Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Superficie).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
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
        if (favs[0].isNotEmpty()) item { FilaItems(m, "Canales favoritos", favs[0]) }
        if (favs[1].isNotEmpty()) item { FilaItems(m, "Películas favoritas", favs[1]) }
        if (favs[2].isNotEmpty()) item { FilaItems(m, "Series favoritas", favs[2]) }
        if (ultimos.isNotEmpty()) item { FilaItems(m, "Últimos canales", ultimos) }
        if (pelis.isNotEmpty()) item { FilaItems(m, "Películas recientes", pelis) }
        if (series.isNotEmpty()) item { FilaItems(m, "Series recientes", series) }
    }
}

/** Todos los servidores a la vista, con su estado y lo que trae cada uno. */
@Composable
fun PantallaServidores(m: Modelo) {
    val cuentas by m.cuentas.collectAsStateWithLifecycle()
    val activa by m.cuenta.collectAsStateWithLifecycle()
    val totales by m.totales.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { m.revisar() }
    LazyVerticalGrid(
        GridCells.Adaptive(250.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Servidores", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("Elige uno para ver su contenido", color = Suave)
                }
                BotonIcono(Icons.Default.Refresh, "Comprobar servidores") { m.revisar() }
            }
        }
        gridItems(cuentas.orEmpty(), key = { it.id }) { c ->
            val n = totales.filter { it.cuenta == c.id }.associate { it.tipo to it.total }
            val e = m.estados[c.id]
            TarjetaServidor(
                c.nombre, "%,d canales\n%,d películas · %,d series".format(n[Tipo.VIVO] ?: 0, n[Tipo.PELI] ?: 0, n[Tipo.SERIE] ?: 0),
                e?.texto ?: "Comprobando…", if (e == null) Suave else if (e.bien) Turquesa else Coral, c.id == activa?.id, Icons.Default.Dns,
                Modifier.recordar(m, "servidor${c.id}"),
            ) { m.entrar(c) }
        }
        val nuevos = m.publicos.filter { p -> cuentas.orEmpty().none { it.nombre == p.nombre } }
        gridItems(nuevos, key = { "p" + it.url + it.nombre }) { s ->
            TarjetaServidor(s.nombre, "Escribe tu usuario y clave\npara entrar", "Sin cuenta", Suave, false, Icons.Default.Lock) { m.anadir(s) }
        }
        item { TarjetaServidor("Añadir servidor", "Xtream o enlace M3U\nPuedes tener varios", "", Suave, false, Icons.Default.Add) { m.anadir(null) } }
    }
}

@Composable
private fun TarjetaServidor(nombre: String, trae: String, estado: String, tinta: Color, activo: Boolean, icono: androidx.compose.ui.graphics.vector.ImageVector, mod: Modifier = Modifier, alPulsar: () -> Unit) {
    Column(mod.fillMaxWidth().height(172.dp).pulsable(RoundedCornerShape(18.dp), 1.03f, alPulsar = alPulsar)
        .background(Brush.linearGradient(if (activo) listOf(Color(0xFF14506A), Alta) else listOf(Alta, Superficie))).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icono, null, tint = if (activo) Turquesa else Suave, modifier = Modifier.size(30.dp)); Spacer(Modifier.weight(1f))
            if (activo) Text("EN USO", color = Turquesa, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
        Text(nombre, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(trae, color = Suave, style = MaterialTheme.typography.bodySmall, maxLines = 2)
        Spacer(Modifier.weight(1f))
        if (estado.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(9.dp).background(tinta, androidx.compose.foundation.shape.CircleShape)); Spacer(Modifier.width(8.dp))
            Text(estado, color = tinta, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun PantallaLista(m: Modelo, tipo: String, ancha: Boolean) {
    val cats by m.categorias(tipo).collectAsStateWithLifecycle()
    val elegida by m.elegida(tipo).collectAsStateWithLifecycle()
    val favs by m.favoritos(tipo).collectAsStateWithLifecycle()
    val vista by m.vista.collectAsStateWithLifecycle()
    val items = m.items(tipo).collectAsLazyPagingItems()
    val rejilla = rememberLazyGridState()
    var menu by remember { mutableStateOf(false) }
    val nombre = when (elegida) { null -> "Todas"; FAVORITOS -> "Favoritos"; else -> cats.firstOrNull { it.cat == elegida }?.nombre ?: "Todas" }
    // Si se vuelve a bloquear, no se queda abierta una categoría escondida.
    LaunchedEffect(vista.todo, cats) { if (!vista.todo && cats.any { it.cat == elegida && it.bloqueada }) m.elegida(tipo).value = null }
    var previa by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(elegida) }
    LaunchedEffect(elegida) { if (previa != elegida) { previa = elegida; rejilla.scrollToItem(0) } }

    val elegir: (String?, Boolean) -> Unit = { c, bloqueada ->
        val poner = { m.elegida(tipo).value = c; menu = false }
        if (bloqueada && !vista.todo) { menu = false; m.conPin("Categoría bloqueada") { poner() } } else poner()
    }
    val listaCats: @Composable (Modifier) -> Unit = { mod ->
        LazyColumn(mod, contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            item { Opcion("Todas", elegida == null, icono = Icons.Default.Apps) { elegir(null, false) } }
            item { Opcion("Favoritos", elegida == FAVORITOS, icono = Icons.Default.Favorite) { elegir(FAVORITOS, false) } }
            items(cats, { it.cat }) { c -> Opcion(c.nombre, elegida == c.cat, icono = if (c.bloqueada && !vista.todo) Icons.Default.Lock else null) { elegir(c.cat, c.bloqueada) } }
        }
    }
    val canal = tipo == Tipo.VIVO
    Row(Modifier.fillMaxSize()) {
        if (ancha) listaCats(Modifier.width(230.dp).fillMaxHeight())
        Column(Modifier.weight(1f)) {
            if (!ancha) Row(Modifier.fillMaxWidth().padding(16.dp, 12.dp, 16.dp, 4.dp).pulsable(RoundedCornerShape(12.dp), 1f) { menu = true }.background(Superficie).padding(16.dp, 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(nombre, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis); Icon(Icons.Default.ExpandMore, "Cambiar categoría", tint = Turquesa)
            }
            val fav = elegida == FAVORITOS
            val total = if (fav) favs.size else items.itemCount
            if (total == 0) Vacio(if (fav) Icons.Default.FavoriteBorder else Icons.Default.Inbox, if (fav) "Mantén presionada una tarjeta para añadirla a favoritos." else "No hay nada en esta categoría.")
            else LazyVerticalGrid(
                GridCells.Adaptive(if (canal) (if (ancha) 170.dp else 150.dp) else if (ancha) 135.dp else 105.dp), Modifier.fillMaxSize(), rejilla,
                contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(total) { n ->
                    val i = if (fav) favs.getOrNull(n) else items[n]
                    if (i == null) Tarjeta("", "", canal) {}
                    else key(i.ext) { Tarjeta(i.nombre, i.logo, canal, Modifier.recordar(m, "lista${i.tipo}${i.ext}"), largo = { m.favorito(i) }) { m.abrir(i) } }
                }
            }
        }
    }
    if (menu) Ventana({ menu = false }, 420.dp) { Text("Categorías", style = MaterialTheme.typography.titleLarge); listaCats(Modifier.fillMaxWidth().heightIn(max = 520.dp)) }
}

@Composable
fun PantallaBuscar(m: Modelo) {
    val t by m.texto.collectAsStateWithLifecycle()
    val r by m.resultados.collectAsStateWithLifecycle()
    var campo by remember { mutableStateOf(t) }
    Column(Modifier.fillMaxSize()) {
        Campo(campo, "Buscar en todos tus servidores", Modifier.padding(20.dp, 16.dp, 20.dp, 4.dp), fin = {}) { campo = it; m.texto.value = it }
        if (campo.trim().length < 2) Vacio(Icons.Default.Search, "Escribe al menos 2 letras.")
        else if (r.isNotEmpty() && r.values.all { it.isEmpty() }) Vacio(Icons.Default.SearchOff, "No encontré nada con ese nombre.")
        else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (r[Tipo.VIVO].orEmpty().isNotEmpty()) item { FilaItems(m, "Canales", r[Tipo.VIVO].orEmpty(), true) }
            if (r[Tipo.PELI].orEmpty().isNotEmpty()) item { FilaItems(m, "Películas", r[Tipo.PELI].orEmpty(), true) }
            if (r[Tipo.SERIE].orEmpty().isNotEmpty()) item { FilaItems(m, "Series", r[Tipo.SERIE].orEmpty(), true) }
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
        if (ficha.fondo.isNotEmpty()) {
            AsyncImage(ficha.fondo, null, Modifier.fillMaxWidth().height(360.dp), contentScale = ContentScale.Crop, alpha = 0.35f)
            Box(Modifier.fillMaxWidth().height(360.dp).background(Brush.verticalGradient(listOf(Color.Transparent, Noche))))
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    if (i.logo.isNotBlank()) AsyncImage(i.logo, null, Modifier.width(if (ancha) 190.dp else 110.dp).aspectRatio(2f / 3).clip(RoundedCornerShape(12.dp)).background(Alta), contentScale = ContentScale.Crop)
                    Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
                        Text(i.nombre, style = if (ancha) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        val datos = listOfNotNull(ficha.anio.ifBlank { null }, ficha.nota.takeIf { it.isNotBlank() && it.toFloatOrNull() != 0f }?.let { "★ $it" }, ficha.genero.ifBlank { null })
                        if (datos.isNotEmpty()) Text(datos.joinToString("  ·  "), color = Coral, style = MaterialTheme.typography.bodyMedium)
                        if (ancha) Resumen(ficha)
                        if (ancha) Acciones(m, i, serie, listo, previo, ultimo, fav, foco, ver, eps)
                    }
                }
            }
            if (!ancha) { item { Acciones(m, i, serie, listo, previo, ultimo, fav, foco, ver, eps) }; item { Resumen(ficha) } }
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

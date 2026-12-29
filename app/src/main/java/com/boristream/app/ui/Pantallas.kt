package com.boristream.app.ui

import androidx.activity.compose.BackHandler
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
                Tarjeta(i.nombre, i.logo, canal, Modifier.width(if (canal) 180.dp else 130.dp).recordar(m, "$titulo${i.cuenta}${i.tipo}${i.ext}"), largo = { m.favorito(i) }) { m.abrir(i) }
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
    val canales by m.canales.collectAsStateWithLifecycle()
    val pelis by m.pelisNuevas.collectAsStateWithLifecycle()
    val series by m.seriesNuevas.collectAsStateWithLifecycle()
    val conteos by m.conteos.collectAsStateWithLifecycle()
    val favs = listOf(Tipo.VIVO, Tipo.PELI, Tipo.SERIE).map { m.favoritos(it).collectAsStateWithLifecycle().value }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Column(Modifier.padding(horizontal = 20.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(cuenta?.let { it.region.ifEmpty { it.nombre } }.orEmpty(), Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Boton(cuenta?.nombre ?: "Servidores", Modifier.widthIn(max = 190.dp).semantics { contentDescription = "Cambiar servidor" }, Icons.Default.Public, principal = false) { m.seccion = Seccion.SERVIDORES }
                    Boton("+ Lista") { m.anadir(null) }
                }
                val n = conteos.associate { it.tipo to it.total }
                Text("%,d canales · %,d películas · %,d series".format(n[Tipo.VIVO] ?: 0, n[Tipo.PELI] ?: 0, n[Tipo.SERIE] ?: 0), color = Suave, style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (aviso.isNotEmpty()) item { AvisoGrupo(m, Modifier.padding(horizontal = 20.dp)) }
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
        if (canales.isNotEmpty()) item { FilaItems(m, "Canales", canales) }
        if (pelis.isNotEmpty()) item { FilaItems(m, "Películas recientes", pelis) }
        if (series.isNotEmpty()) item { FilaItems(m, "Series recientes", series) }
    }
}

/** Mensaje que quien administra manda a todo el grupo. */
@Composable
private fun AvisoGrupo(m: Modelo, mod: Modifier = Modifier) {
    val t by m.ajustes.aviso.collectAsStateWithLifecycle()
    if (t.isNotEmpty()) Row(mod.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF43283F)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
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
                item { Boton("+ Lista") { m.anadir(null) } }
                item { Boton("Código del grupo", icono = Icons.Default.Key, principal = false) { codigo = true } }
                item { Boton(if (auto) "Sinc. auto: sí" else "Sinc. auto: no", icono = Icons.Default.Sync, principal = false) { m.ponerSincAuto(!auto) } }
            }
        }
        if (aviso.isNotEmpty()) item { AvisoGrupo(m) }
        if (l.isEmpty()) item {
            Row(Modifier.fillMaxWidth().padding(24.dp), Arrangement.Center, Alignment.CenterVertically) {
                if (m.buscando) { CircularProgressIndicator(Modifier.size(22.dp), color = Turquesa); Spacer(Modifier.width(12.dp)); Text("Cargando servidores…", color = Suave) }
                else Text("Todavía no hay servidores. Toca + Lista para añadir el tuyo, o Código del grupo si te dieron uno.", color = Suave)
            }
        }
        items(l, { it.id }) { c ->
            val n = totales.filter { it.cuenta == c.id }.associate { it.tipo to it.total }
            val e = m.estados[c.id]
            val trae = listOf(Tipo.VIVO to "canales", Tipo.PELI to "películas", Tipo.SERIE to "series").mapNotNull { (t, x) -> n[t]?.let { "%,d %s".format(it, x) } }.joinToString(" · ")
            val mio = c.origen.isEmpty()
            TarjetaServidor(
                c.nombre + if (mio) "  ·  Añadido aquí" else "", c.region, trae, if (e == null) "Comprobando…" else if (e.bien) "Activo" else e.texto,
                if (e == null) Suave else if (e.bien) Color(0xFF3DDC84) else Coral,
                if (m.trabajando == c.id) "Actualizando…" else if (c.sincronizada > 0) "Actualizado" else "", c.id == activa?.id && m.ajustes.activa.collectAsStateWithLifecycle().value == c.id,
                Modifier.recordar(m, "servidor${c.id}"),
                largo = { if (mio) m.conPin("Escribe el PIN para borrar") { borrar = c } else m.aviso = "Este servidor se quita desde el panel." },
            ) { m.entrar(c) }
        }
        items(m.publicos.filter { p -> l.none { it.nombre == p.nombre } }, { "p" + it.nombre + it.url }) { s ->
            TarjetaServidor(s.nombre, s.region, "Escribe tu usuario y clave para entrar", "Sin cuenta", Suave, "", false) { m.anadir(s) }
        }
    }
    if (codigo) CodigoGrupo(m) { codigo = false }
    borrar?.let { c -> Confirmar("¿Borrar ${c.nombre}?", "Se quita solo de este equipo, con sus favoritos y su historial.", "Borrar", { borrar = null }) { m.borrar(c) } }
}

@Composable
private fun TarjetaServidor(nombre: String, region: String, trae: String, estado: String, tinta: Color, sinc: String, activo: Boolean, mod: Modifier = Modifier, largo: (() -> Unit)? = null, alPulsar: () -> Unit) {
    val forma = RoundedCornerShape(18.dp)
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
    val cuenta by m.cuenta.collectAsStateWithLifecycle()
    var campo by remember { mutableStateOf(t) }
    Column(Modifier.fillMaxSize()) {
        Campo(campo, "Buscar en todos tus servidores", Modifier.padding(20.dp, 16.dp, 20.dp, 4.dp), fin = {}) { campo = it; m.texto.value = it }
        if (campo.trim().length < 2) Vacio(Icons.Default.Search, "Escribe al menos 2 letras.")
        else if (r.isNotEmpty() && r.values.all { it.isEmpty() }) Vacio(Icons.Default.SearchOff, "No encontré nada con ese nombre.")
        else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
            // Primero todo lo del servidor en uso; después, los demás.
            val filas = listOf(Tipo.VIVO to "Canales", Tipo.PELI to "Películas", Tipo.SERIE to "Series")
                .flatMap { (tipo, titulo) -> r[tipo].orEmpty().groupBy { it.cuenta }.map { (c, l) -> Triple(titulo, c, l) } }
                .sortedBy { it.second != cuenta?.id }
            items(filas, { it.first + it.second }) { (titulo, c, l) ->
                FilaItems(m, listOf(titulo, m.nombreDe(c)).filter { it.isNotEmpty() }.joinToString(" · "), l)
            }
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

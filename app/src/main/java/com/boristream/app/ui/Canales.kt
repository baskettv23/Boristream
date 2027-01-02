package com.boristream.app.ui

import android.content.Context
import android.net.ConnectivityManager
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.paging.compose.collectAsLazyPagingItems
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.boristream.app.App
import com.boristream.app.datos.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Date

/** Datos del celular: ahí no se reproduce nada que la persona no haya pedido. */
fun conDatos(c: Context) = (c.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).let { r -> r.isActiveNetworkMetered && r.getNetworkCapabilities(r.activeNetwork)?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) != true }

/** Filtro de borde fino; el elegido se enciende en rojo. */
@Composable
fun Pildora(t: String, si: Boolean, m: Modifier = Modifier, icono: ImageVector? = null, pais: String = "", alPulsar: () -> Unit) = Row(
    m.heightIn(min = 44.dp).pulsable(CircleShape, 1.04f) { alPulsar() }.background(if (si) Color(0x59D81E34) else Color(0x1AFFFFFF))
        .border(if (si) 2.dp else 1.dp, if (si) Color(0xFFFF4D5E) else Color(0x33FFFFFF), CircleShape).padding(16.dp, 9.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    if (pais.isNotEmpty()) { Bandera(pais, 20.dp); Spacer(Modifier.width(9.dp)) }
    icono?.let { Icon(it, null, tint = Claro, modifier = Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)) }
    Text(t, color = Color.White, fontWeight = if (si) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
}

/** Fila de filtros con todas las categorías, y una ventana para buscarlas cuando son muchas. */
@Composable
fun Filtros(m: Modelo, tipo: String, cats: List<Categoria>, elegida: String?) {
    val vista by m.vista.collectAsStateWithLifecycle()
    val paises by m.paises.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf(false) }
    val elegir: (String?, Boolean) -> Unit = { c, bloqueada ->
        val poner = { m.elegida(tipo).value = c; menu = false }
        if (bloqueada && !vista.todo) { menu = false; m.conPin("Categoría bloqueada") { poner() } } else poner()
    }
    val vivo = tipo == Tipo.VIVO
    val fijas = listOfNotNull(if (vivo) null else Triple(null as String?, "Para ti", Icons.Default.AutoAwesome), Triple(if (vivo) null else TODAS, "Todas", Icons.Default.Apps), Triple(FAVORITOS as String?, "Favoritos", Icons.Default.Favorite))
    val p = if (vivo) paises else emptyList()
    val lista = rememberLazyListState()
    LaunchedEffect(Unit) {
        val n = fijas.indexOfFirst { it.first == elegida }.takeIf { it >= 0 } ?: p.indexOfFirst { PAIS + it == elegida }.takeIf { it >= 0 }?.plus(fijas.size) ?: cats.indexOfFirst { it.cat == elegida }.takeIf { it >= 0 }?.plus(fijas.size + p.size)
        if (n != null && n > 1) lista.scrollToItem(n)
    }
    Row(Modifier.padding(start = 20.dp), verticalAlignment = Alignment.CenterVertically) {
    BotonIcono(Icons.Default.GridView, "Todas las categorías") { menu = true }
    LazyRow(state = lista, contentPadding = PaddingValues(10.dp, 8.dp, 20.dp, 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (vivo) item("guia") { Pildora("Guía", m.guiaAbierta, icono = Icons.Default.CalendarViewDay) { m.guiaAbierta = !m.guiaAbierta } }
        items(fijas, { it.second }) { (c, t, i) -> Pildora(t, c == elegida, icono = i) { elegir(c, false) } }
        if (tipo == Tipo.PELI) item("colecciones") { Pildora("Colecciones", false, icono = Icons.Default.CollectionsBookmark) { m.irAColecciones() } }
        items(p, { PAIS + it }) { x -> Pildora(Paises.nombres.getValue(x), PAIS + x == elegida, pais = x) { elegir(PAIS + x, false) } }
        items(cats, { "c" + it.cat }) { c -> Pildora(c.titulo, c.cat == elegida, icono = if (c.bloqueada && !vista.todo) Icons.Default.Lock else null) { elegir(c.cat, c.bloqueada) } }
    }
    }
    if (menu) Ventana({ menu = false }, 460.dp) {
        Text("Categorías", style = MaterialTheme.typography.titleLarge)
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 520.dp), contentPadding = PaddingValues(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(fijas, { it.second }) { (c, t, i) -> Opcion(t, c == elegida, icono = i) { elegir(c, false) } }
            items(cats, { "c" + it.cat }) { c -> Opcion(c.titulo, c.cat == elegida, icono = if (c.bloqueada && !vista.todo) Icons.Default.Lock else null) { elegir(c.cat, c.bloqueada) } }
        }
    }
}

/** Logos blancos sobre fondo blanco no se verían: se mira la imagen y se pone el fondo que le va. */
private fun esClaro(d: android.graphics.drawable.Drawable): Boolean {
    val n = 24; val px = IntArray(n * n)
    d.toBitmap(n, n, android.graphics.Bitmap.Config.ARGB_8888).getPixels(px, 0, n, 0, 0, n, n)
    var luz = 0.0; var peso = 0.0; var hueco = 0
    for (p in px) { val a = (p ushr 24) / 255.0; if (a < 0.1) hueco++; luz += a * (0.3 * (p shr 16 and 255) + 0.59 * (p shr 8 and 255) + 0.11 * (p and 255)); peso += a }
    return hueco > n * n / 10 && peso > 0 && luz / peso > 205
}

/** Canal en un cuadro blanco con su logo y la bandera de su país. */
@kotlin.OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun CanalCuadro(i: Item?, m: Modifier = Modifier, largo: (() -> Unit)? = null, alPulsar: () -> Unit) {
    // Se toca también en el nombre, pero el foco se marca solo en el cuadro.
    val toque = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val foco by toque.collectIsFocusedAsState()
    val escala by androidx.compose.animation.core.animateFloatAsState(if (foco) 1.07f else 1f, label = "foco")
    Column(m.combinedClickable(toque, null, onLongClick = largo, onClick = alPulsar), horizontalAlignment = Alignment.CenterHorizontally) {
        var hay by remember(i?.logo) { mutableStateOf(false) }
        var claro by remember(i?.logo) { mutableStateOf(false) }
        val forma = RoundedCornerShape(16.dp)
        Box(Modifier.fillMaxWidth().aspectRatio(1f).scale(escala).clip(forma).then(if (foco) Modifier.border(3.dp, Color(0xFFFF4D5E), forma) else Modifier).background(if (hay && !claro) Color(0xFFF4F6FC) else Alta), Alignment.Center) {
            if (i != null) {
                if (!hay) Text(siglas(i.nombre), color = Color(0xB3FFFFFF), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                if (i.logo.isNotBlank()) AsyncImage(
                    ImageRequest.Builder(LocalContext.current).data(i.logo).size(256).allowHardware(false).crossfade(true).build(), null, Modifier.fillMaxSize().padding(14.dp),
                    onSuccess = { claro = runCatching { esClaro(it.result.drawable) }.getOrDefault(false); hay = true }, contentScale = ContentScale.Fit,
                )
                val pais = remember(i.nombre) { Paises.codigo(i.nombre) }
                if (pais.isNotEmpty()) Box(Modifier.align(Alignment.TopStart).padding(7.dp)) { Bandera(pais, 20.dp) }
            }
        }
        Text(i?.nombre.orEmpty(), Modifier.padding(2.dp, 7.dp, 2.dp, 0.dp), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

private fun siglas(n: String) = n.substringAfter('|').substringAfter(": ").trim().split(Regex("\\s+")).filter { it.isNotEmpty() && it[0].isLetterOrDigit() }.take(2).joinToString("") { it.take(1).uppercase() }

/** Cuadrícula de canales; en la TV lleva arriba la vista previa del que tiene el foco. */
@Composable
fun Canales(m: Modelo, total: Int, primero: Item?, ancha: Boolean, clave: String, rejilla: LazyGridState, saber: (Int) -> Item?) {
    var foco by remember(m.vista.collectAsStateWithLifecycle().value.cuenta) { mutableStateOf<Item?>(null) }
    Column(Modifier.fillMaxSize()) {
        if (ancha) (foco ?: primero)?.let { PanelCanal(m, it) }
        LazyVerticalGrid(
            GridCells.Adaptive(if (ancha) 100.dp else 98.dp), Modifier.fillMaxSize().sinSalir(), rejilla,
            contentPadding = PaddingValues(20.dp, 10.dp, 20.dp, 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(total) { n ->
                val i = saber(n)
                if (i == null) CanalCuadro(null) {}
                else key(i.id) { CanalCuadro(i, Modifier.onFocusChanged { if (it.hasFocus) foco = i }.recordar(m, "$clave${i.cuenta}${i.ext}"), { m.favorito(i) }) { m.abrir(i) } }
            }
        }
    }
}

@Composable
private fun PanelCanal(m: Modelo, i: Item) {
    var guia by remember(i.id) { mutableStateOf<List<Programa>>(emptyList()) }
    LaunchedEffect(i.id) { delay(450); guia = m.guia(i) }
    val c = LocalContext.current
    val hora = remember { android.text.format.DateFormat.getTimeFormat(c) }
    Row(Modifier.fillMaxWidth().padding(20.dp, 4.dp, 20.dp, 4.dp).height(140.dp), Arrangement.spacedBy(18.dp)) {
        Box(Modifier.fillMaxHeight().aspectRatio(16f / 9).clip(RoundedCornerShape(16.dp)).background(Color(0xFF02040C))) {
            if (i.logo.isNotBlank()) AsyncImage(i.logo, null, Modifier.fillMaxSize().padding(34.dp), contentScale = ContentScale.Fit, alpha = 0.55f)
            Previa(m, i, Modifier.fillMaxSize())
        }
        Column(Modifier.weight(1f).fillMaxHeight()) {
            Text(i.nombre, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            val ahora = System.currentTimeMillis()
            guia.firstOrNull { ahora in it.inicio until it.fin }?.let { p ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("AHORA", Modifier.background(BanderaRojo, RoundedCornerShape(6.dp)).padding(7.dp, 2.dp), color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold); Spacer(Modifier.width(9.dp))
                    Text("${hora.format(Date(p.inicio))} – ${hora.format(Date(p.fin))}  ", color = Suave, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                    Text(p.titulo, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator({ ((ahora - p.inicio).toFloat() / (p.fin - p.inicio)).coerceIn(0f, 1f) }, Modifier.fillMaxWidth().height(4.dp), Coral, Color(0x33FFFFFF), gapSize = 0.dp, drawStopIndicator = {})
            }
            guia.firstOrNull { it.inicio > ahora }?.let { p -> Text("Después: ${p.titulo}, ${hora.format(Date(p.inicio))}", Modifier.padding(top = 6.dp), color = Suave, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { Pista(Icons.Default.PlayArrow, "OK para ver"); Pista(Icons.Default.Favorite, "Mantén OK para favoritos") }
        }
    }
}

@Composable
private fun Pista(icono: ImageVector, t: String) = Row(Modifier.background(Color(0x1AFFFFFF), CircleShape).padding(12.dp, 6.dp), verticalAlignment = Alignment.CenterVertically) {
    Icon(icono, null, tint = Claro, modifier = Modifier.size(15.dp)); Spacer(Modifier.width(7.dp)); Text(t, style = MaterialTheme.typography.labelMedium, color = Claro)
}

/** El canal en chiquito. Espera a que el foco se quede quieto, y se suelta antes de abrir el canal completo. */
@OptIn(UnstableApi::class)
@Composable
fun Previa(m: Modelo, i: Item, mod: Modifier, desde: Long = 0, tope: Long = 0, alVerse: (Boolean) -> Unit = {}) {
    val modo by m.ajustes.previas.collectAsStateWithLifecycle()
    val c = LocalContext.current
    val vida = LocalLifecycleOwner.current.lifecycle
    var listo by remember { mutableStateOf(false) }
    var forma by remember { mutableFloatStateOf(16f / 9) }
    var activa by remember { mutableStateOf(false) }
    val caja = remember { arrayOfNulls<ExoPlayer>(1) }
    val espera = remember { arrayOfNulls<CompletableDeferred<Boolean>>(1) }
    val ultimo = remember { arrayOf("") }
    val textura = remember { TextureView(c) }
    val avisa by rememberUpdatedState(alVerse)
    LifecycleResumeEffect(Unit) { activa = true; onPauseOrDispose { activa = false; listo = false; caja[0]?.release(); caja[0] = null } }
    LaunchedEffect(i.id, activa, modo) {
        listo = false; caja[0]?.stop()
        if (!activa || modo == 0) return@LaunchedEffect
        val vivo = i.tipo == Tipo.VIVO
        fun anota(t: String) { if (!vivo) { EstadoTrailer.texto = t; android.util.Log.i("Boristream", "Avance: $t") } }
        delay(if (vivo) 900 else 300)
        if (!m.sobraPantalla(i.cuenta)) { anota("no sobra ninguna pantalla en la cuenta"); return@LaunchedEffect }
        val urls = m.enlacesPrevia(i)
        if (urls.isEmpty()) anota("no se encontró el video")
        // Una película se enseña desde el minuto 10; si es más corta o no deja saltar, desde el principio.
        for ((u, t) in if (desde > 0) urls.flatMap { listOf(it to desde, it to 0L) } else urls.map { it to 0L }) {
            if (!vida.currentState.isAtLeast(Lifecycle.State.RESUMED)) return@LaunchedEffect
            val e = caja[0] ?: crearPrevia(c).also { x ->
                caja[0] = x; x.setVideoTextureView(textura)
                x.addListener(object : Player.Listener {
                    override fun onRenderedFirstFrame() { espera[0]?.complete(true) }
                    override fun onPlayerError(e: PlaybackException) { ultimo[0] = e.errorCodeName; espera[0]?.complete(false) }
                    override fun onPlaybackStateChanged(s: Int) {
                        // Más corta de lo que se pensaba: se va a un punto que sí existe.
                        if (s == Player.STATE_READY && desde > 0 && x.duration > 0 && x.duration < desde * 5 / 4 && x.currentPosition > x.duration * 7 / 10) x.seekTo(x.duration / 5)
                        if (s == Player.STATE_ENDED) espera[0]?.complete(false)
                    }
                    override fun onVideoSizeChanged(v: VideoSize) { if (v.width > 0 && v.height > 0) forma = v.width * v.pixelWidthHeightRatio / v.height }
                })
            }
            val d = CompletableDeferred<Boolean>(); espera[0] = d
            // Sin sonido ni se prepara el audio: una pista rara no puede tumbar la vista previa.
            e.trackSelectionParameters = e.trackSelectionParameters.buildUpon().setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_AUDIO, modo != 2).build()
            e.volume = if (modo == 2) 1f else 0f
            e.setMediaItem(MediaItem.fromUri(u), t); e.prepare(); e.play()
            if (withTimeoutOrNull(12_000) { d.await() } == true) {
                listo = true; avisa(true); anota("se ve")
                if (!vivo) {
                    // Si cayó en una escena negra, se adelanta un poco.
                    for (n in 1..3) { delay(1_800); if (!oscura(textura)) break; anota("escena oscura, se adelantó"); caja[0]?.let { it.seekTo(it.currentPosition + 90_000) } }
                }
                if (tope > 0) { delay(tope); listo = false; avisa(false); caja[0]?.stop() }
                return@LaunchedEffect
            }
            anota("no abrió: ${ultimo[0].ifEmpty { "tardó demasiado" }}")
            caja[0]?.stop()
        }
    }
    Box(mod.then(if (listo) Modifier.background(Color.Black).semantics { if (desde == 0L && i.tipo == Tipo.VIVO) contentDescription = "Vista previa en vivo" } else Modifier), Alignment.Center) {
        // Queda montada desde el principio: sin superficie no llega el primer cuadro.
        AndroidView({ textura.apply { isFocusable = false } }, Modifier.aspectRatio(forma.coerceIn(1f, 2.4f)), update = { it.alpha = if (listo) 1f else 0.01f })
    }
}

private fun oscura(t: TextureView): Boolean {
    val b = runCatching { t.getBitmap(24, 14) }.getOrNull() ?: return false
    val px = IntArray(24 * 14); b.getPixels(px, 0, 24, 0, 0, 24, 14)
    return px.all { (it shr 16 and 255) < 20 && (it shr 8 and 255) < 20 && (it and 255) < 20 }
}

@OptIn(UnstableApi::class)
private fun crearPrevia(c: Context): ExoPlayer = ExoPlayer.Builder(c, DefaultRenderersFactory(c).setEnableDecoderFallback(true))
    .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(c, DefaultHttpDataSource.Factory().setUserAgent(App.AGENTE).setAllowCrossProtocolRedirects(true).setConnectTimeoutMs(8_000).setReadTimeoutMs(12_000))))
    .build()

@Composable
fun PantallaTv(m: Modelo, ancha: Boolean) {
    val todas by m.categorias(Tipo.VIVO).collectAsStateWithLifecycle()
    val cats = remember(todas) { todas.filter { !it.deporte && it.seccion.isEmpty() } } // las demás van en su sección
    val elegida by m.elegida(Tipo.VIVO).collectAsStateWithLifecycle()
    val favs by m.favoritos(Tipo.VIVO).collectAsStateWithLifecycle()
    val items = m.items(Tipo.VIVO).collectAsLazyPagingItems()
    val rejilla = rememberLazyGridState()
    CuidarElegida(m, Tipo.VIVO, cats, rejilla)
    Column(Modifier.fillMaxSize()) {
        Filtros(m, Tipo.VIVO, cats, elegida)
        val fav = elegida == FAVORITOS
        val total = if (fav) favs.size else items.itemCount
        if (total == 0) Vacio(if (fav) Icons.Default.FavoriteBorder else Icons.Default.Inbox, if (fav) "Mantén presionado un canal para añadirlo a favoritos." else "No hay nada en esta categoría.")
        else if (m.guiaAbierta) key(elegida) { Guia(m, total, ancha) { if (fav) favs.getOrNull(it) else items[it] } }
        else key(elegida) { Canales(m, total, if (fav) favs.firstOrNull() else items.peek(0), ancha, "lista", rejilla) { if (fav) favs.getOrNull(it) else items[it] } }
    }
}

/** Si la categoría abierta se bloquea o se esconde desde el panel, se vuelve al principio. */
@Composable
fun CuidarElegida(m: Modelo, tipo: String, cats: List<Categoria>, rejilla: LazyGridState) {
    val elegida by m.elegida(tipo).collectAsStateWithLifecycle()
    val vista by m.vista.collectAsStateWithLifecycle()
    LaunchedEffect(vista.todo, cats, elegida) {
        val e = elegida ?: return@LaunchedEffect
        if (e.startsWith("\u0000") || cats.isEmpty()) return@LaunchedEffect
        val c = cats.firstOrNull { it.cat == e }
        if (c == null || (c.bloqueada && !vista.todo)) m.elegida(tipo).value = null
    }
    var previa by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(elegida) }
    LaunchedEffect(elegida) { if (previa != elegida) { previa = elegida; rejilla.scrollToItem(0) } }
}

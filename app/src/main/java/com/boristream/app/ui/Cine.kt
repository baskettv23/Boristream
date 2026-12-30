package com.boristream.app.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Outline
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.collectAsLazyPagingItems
import coil.compose.AsyncImage
import com.boristream.app.BuildConfig
import com.boristream.app.datos.*
import kotlinx.coroutines.delay

/** El reproductor oficial de YouTube. No recibe toques ni foco: es parte de la tarjeta. */
private class Pantallita(c: Context) : WebView(c) {
    override fun dispatchTouchEvent(e: MotionEvent?) = false
    override fun dispatchKeyEvent(e: KeyEvent?) = false
}

private class Puente(val decir: (String) -> Unit) {
    private val mano = Handler(Looper.getMainLooper())
    @JavascriptInterface fun di(t: String) { mano.post { decir(t) } }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun Trailer(id: String, sonido: Boolean, m: Modifier, alSonar: () -> Unit, alFallar: (() -> Unit)? = null, alTerminar: () -> Unit) {
    var activa by remember { mutableStateOf(true) }
    var pausada by remember { mutableStateOf(false) }
    val suena by rememberUpdatedState(alSonar); val termina by rememberUpdatedState(alTerminar); val falla by rememberUpdatedState(alFallar ?: alTerminar)
    LifecycleResumeEffect(Unit) { activa = true; if (pausada) { pausada = false; termina() }; onPauseOrDispose { activa = false; pausada = true } }
    if (activa) key(id) { AndroidView(
        { c ->
            // Hay equipos sin WebView: ahí se queda la imagen.
            try {
                Pantallita(c).apply {
                    isFocusable = false; isFocusableInTouchMode = false; isVerticalScrollBarEnabled = false; isHorizontalScrollBarEnabled = false
                    setBackgroundColor(android.graphics.Color.BLACK)
                    settings.javaScriptEnabled = true; settings.domStorageEnabled = true; settings.mediaPlaybackRequiresUserGesture = false
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest) = r.isForMainFrame
                        // Si se cae el WebView no se lleva a la app: vuelve la imagen.
                        override fun onRenderProcessGone(v: WebView, d: android.webkit.RenderProcessGoneDetail): Boolean { termina(); return true }
                    }
                    addJavascriptInterface(Puente { android.util.Log.i("Boristream", "Tráiler: $it"); if (it == "suena") suena() else if (it.startsWith("error")) falla() else termina() }, "App")
                    val origen = BuildConfig.YOUTUBE.substringBefore("//") + "//" + BuildConfig.APPLICATION_ID
                    loadDataWithBaseURL(origen, """<!DOCTYPE html><html><head><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="referrer" content="strict-origin-when-cross-origin">
<style>html,body,#p{margin:0;width:100%;height:100%;background:#000;overflow:hidden;border:0}</style></head><body><div id="p"></div><script>
function onYouTubeIframeAPIReady(){new YT.Player('p',{videoId:'$id',playerVars:{autoplay:1,mute:${if (sonido) 0 else 1},controls:0,playsinline:1,rel:0,disablekb:1,fs:0,iv_load_policy:3,hl:'es',origin:'$origen',widget_referrer:'$origen'},events:{
onReady:function(e){e.target.playVideo()},onStateChange:function(e){if(e.data==1)App.di('suena');if(e.data==0)App.di('fin')},onError:function(e){App.di('error '+e.data)}}})}
</script><script src="${BuildConfig.YOUTUBE}/iframe_api"></script></body></html>""", "text/html", "utf-8", null)
                }
            } catch (e: Exception) { falla(); View(c) }
        }, m, onRelease = { v -> (v as? WebView)?.run { loadUrl("about:blank"); destroy() } },
        update = { v -> v.outlineProvider = object : ViewOutlineProvider() { override fun getOutline(x: View, o: Outline) = o.setRoundRect(0, 0, x.width, x.height, 16 * x.resources.displayMetrics.density) }; v.clipToOutline = true },
    ) }
}

fun duracion(min: Int) = if (min >= 60) "${min / 60} h ${min % 60} min" else "$min min"

@Composable
fun Nota(f: Ficha) {
    val n = f.tmdb.ifEmpty { f.nota.toFloatOrNull()?.takeIf { it > 0 }?.let { "%.1f".format(java.util.Locale.US, it) }.orEmpty() }
    if (n.isNotEmpty()) Row(Modifier.background(Color(0x26FFFFFF), RoundedCornerShape(7.dp)).padding(8.dp, 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Default.Star, null, tint = Color(0xFFF6BE2B), modifier = Modifier.size(14.dp)); Spacer(Modifier.width(5.dp))
        Text(if (f.tmdb.isNotEmpty()) "TMDB $n" else n, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
    }
}

@OptIn(ExperimentalFoundationApi::class)
private val sinMover = object : BringIntoViewSpec { override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) = 0f }

/** Deja la fila con el foco siempre a la misma altura, con su título encima. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FilasTv(contenido: @Composable () -> Unit) {
    val arriba = with(LocalDensity.current) { 52.dp.toPx() }
    val regla = remember(arriba) { object : BringIntoViewSpec { override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float) = offset - arriba } }
    CompositionLocalProvider(LocalBringIntoViewSpec provides regla, content = contenido)
}

/**
 * Fila de pósters para el control remoto: el que tiene el foco se abre a lo ancho, enseña su
 * información y, si se queda quieto, pone el tráiler ahí mismo.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FilaCine(m: Modelo, titulo: String, l: List<Item>, numerada: Boolean = false) {
    if (l.isEmpty()) return
    val estado = rememberLazyListState()
    var cual by remember { mutableIntStateOf(-1) }
    var ficha by remember { mutableStateOf<Ficha?>(null) }
    val i = l.getOrNull(cual)
    LaunchedEffect(cual) {
        if (cual < 0) return@LaunchedEffect
        m.filaAbierta = titulo
        estado.animateScrollToItem(cual)
        delay(260); estado.animateScrollToItem(cual) // el anterior ya terminó de encogerse
    }
    LaunchedEffect(m.filaAbierta) { if (m.filaAbierta != titulo) cual = -1 }
    LaunchedEffect(i?.id) {
        ficha = i?.let { m.fichaLista(it) }
        if (i != null && ficha == null) { delay(420); ficha = m.fichaRapida(i) }
    }
    Column(Modifier.onFocusChanged { if (!it.hasFocus) cual = -1 }) {
        Titulo(titulo, Modifier.padding(horizontal = 20.dp))
        CompositionLocalProvider(LocalBringIntoViewSpec provides sinMover) {
            LazyRow(Modifier.sinSalir(), estado, contentPadding = PaddingValues(20.dp, 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                itemsIndexed(l, { _, x -> x.id }) { n, x ->
                    Row(verticalAlignment = Alignment.Bottom) {
                        if (numerada) Numero(n + 1, 120)
                        TarjetaCine(m, x, n == cual, if (n == cual) ficha else null, Modifier.onFocusChanged { if (it.isFocused) cual = n }.recordar(m, "$titulo${x.cuenta}${x.tipo}${x.ext}")) { cual = n }
                    }
                }
            }
        }
        AnimatedVisibility(i != null, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            Column(Modifier.padding(horizontal = 22.dp).widthIn(max = 620.dp).heightIn(min = 74.dp)) {
                val f = ficha
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(listOfNotNull(if (i?.tipo == Tipo.SERIE) "Serie" else "Película", f?.genero?.split(",", "/")?.first()?.trim()?.ifEmpty { null }, f?.anio?.ifEmpty { null }, f?.duracion?.takeIf { it > 0 }?.let(::duracion)).joinToString("  ·  "),
                        fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                    Nota(f ?: Ficha(nota = i?.nota.orEmpty()))
                }
                Spacer(Modifier.height(4.dp))
                Text(f?.sinopsis?.ifEmpty { null } ?: " ", color = Color(0xFFD5DCF2), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun Numero(n: Int, alto: Int) = Text("$n", Modifier.offset(x = 8.dp), style = TextStyle(fontSize = alto.sp, lineHeight = alto.sp, fontWeight = FontWeight.Bold, letterSpacing = (-8).sp, brush = Brush.verticalGradient(listOf(Color.White, Color(0x405C7FE0))), fontFamily = MaterialTheme.typography.titleLarge.fontFamily))

@Composable
private fun TarjetaCine(m: Modelo, i: Item, foco: Boolean, ficha: Ficha?, mod: Modifier, abrirse: () -> Unit) {
    val alto = 222.dp
    val ancho by animateDpAsState(if (foco) alto * 16 / 9 else alto * 2 / 3, tween(260), label = "ancho")
    val modo by m.ajustes.previas.collectAsStateWithLifecycle()
    var poner by remember { mutableStateOf(false) }
    var suena by remember { mutableStateOf(false) }
    val trailer = ficha?.trailer.orEmpty()
    LaunchedEffect(foco, trailer, modo) { poner = false; suena = false; if (foco && trailer.isNotEmpty() && modo > 0) { delay(1100); poner = true } }
    val velo by animateFloatAsState(if (suena) 0f else 1f, tween(450), label = "velo")
    Box(mod.then(if (suena) Modifier.semantics { contentDescription = "Tráiler en la tarjeta" } else Modifier).size(ancho, alto).pulsable(RoundedCornerShape(16.dp), 1f, { m.favorito(i) }) { if (foco) m.abrir(i) else abrirse() }.background(Superficie)) {
        if (poner) Trailer(trailer, modo == 2, Modifier.fillMaxSize(), { suena = true }) { poner = false; suena = false }
        Box(Modifier.fillMaxSize().alpha(velo).background(Superficie)) {
            if (!foco) {
                Icon(Icons.Default.Movie, null, tint = Color(0x44FFFFFF), modifier = Modifier.align(Alignment.Center).size(36.dp))
                if (i.logo.isNotBlank()) AsyncImage(i.logo, i.nombre, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else Text(i.nombre, Modifier.align(Alignment.BottomStart).padding(12.dp), fontWeight = FontWeight.SemiBold, maxLines = 3)
            } else {
                Difuso(i.logo, Modifier.fillMaxSize())
                if (ficha?.fondo.isNullOrEmpty()) AsyncImage(i.logo, null, Modifier.align(Alignment.CenterEnd).fillMaxHeight().aspectRatio(2f / 3), contentScale = ContentScale.Crop)
                else AsyncImage(ficha!!.fondo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color(0xE6040816))))
                Column(Modifier.align(Alignment.BottomStart).padding(18.dp, 14.dp).fillMaxWidth(0.62f)) {
                    if (ficha?.titulo.isNullOrEmpty()) Text(i.nombre, color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    else AsyncImage(ficha!!.titulo, i.nombre, Modifier.heightIn(max = 64.dp).widthIn(max = 230.dp), contentScale = ContentScale.Fit, alignment = Alignment.BottomStart)
                }
            }
        }
    }
}

/** Películas o series: filas al estilo de las apps de cine, o una cuadrícula al escoger una categoría. */
@Composable
fun PantallaCine(m: Modelo, tipo: String, ancha: Boolean) {
    val todas by m.categorias(tipo).collectAsStateWithLifecycle()
    val cats = remember(todas) { todas.filter { !it.deporte && it.seccion.isEmpty() } }
    val elegida by m.elegida(tipo).collectAsStateWithLifecycle()
    val favs by m.favoritos(tipo).collectAsStateWithLifecycle()
    val rejilla = rememberLazyGridState()
    CuidarElegida(m, tipo, cats, rejilla)
    Column(Modifier.fillMaxSize()) {
        Filtros(m, tipo, cats, elegida)
        if (elegida == null) { FilasCine(m, tipo, cats, ancha); return@Column }
        val items = m.items(tipo).collectAsLazyPagingItems()
        val fav = elegida == FAVORITOS
        val total = if (fav) favs.size else items.itemCount
        if (total == 0) Vacio(if (fav) Icons.Default.FavoriteBorder else Icons.Default.Inbox, if (fav) "Mantén presionado un póster para añadirlo a favoritos." else "No hay nada en esta categoría.")
        else LazyVerticalGrid(
            GridCells.Adaptive(if (ancha) 128.dp else 105.dp), Modifier.fillMaxSize().sinSalir(), rejilla,
            contentPadding = PaddingValues(20.dp, 10.dp, 20.dp, 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(total) { n ->
                val i = if (fav) favs.getOrNull(n) else items[n]
                if (i == null) Tarjeta("", "", false) {}
                else key(i.id) { Tarjeta(i.nombre, i.logo, false, Modifier.recordar(m, "lista${i.tipo}${i.ext}"), nota = i.nota, largo = { m.favorito(i) }) { m.abrir(i) } }
            }
        }
    }
}

@Composable
private fun FilasCine(m: Modelo, tipo: String, cats: List<Categoria>, ancha: Boolean) {
    val vista by m.vista.collectAsStateWithLifecycle()
    val vistos by m.vistos(tipo).collectAsStateWithLifecycle()
    val nuevas by (if (tipo == Tipo.PELI) m.pelisNuevas else m.seriesNuevas).collectAsStateWithLifecycle()
    val diez by produceState("" to emptyList<Item>(), vista, nuevas.isNotEmpty()) { if (vista.cuenta != 0L) value = m.diez(tipo, vista) }
    val abiertas = cats.filter { vista.todo || !it.bloqueada }.take(25)
    if (nuevas.isEmpty() && abiertas.isEmpty()) return Vacio(Icons.Default.Movie, if (tipo == Tipo.PELI) "Este servidor no tiene películas." else "Este servidor no tiene series.")
    val filas: @Composable () -> Unit = {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = if (ancha) 160.dp else 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // Ancla la lista arriba: lo que carga después no queda escondido por encima.
            item("tope") { Spacer(Modifier.height(1.dp)) }
            if (!ancha) nuevas.filter { it.logo.isNotBlank() }.take(6).takeIf { it.isNotEmpty() }?.let { l -> item("portada") { Portada(m, l) } }
            if (vistos.isNotEmpty()) item("vistos") { Fila(m, "Recién vistas", vistos, ancha) }
            if (diez.second.size >= 5) item("diez") { Fila(m, diez.first, diez.second, ancha, true) }
            if (nuevas.isNotEmpty()) item("nuevas") { Fila(m, "Recién añadidas", nuevas, ancha) }
            items(abiertas, { it.cat }) { c ->
                val l by produceState(m.filaLista(c), c.cat, vista) { value = m.fila(c) }
                // Con el hueco del tamaño real no se cargan todas las filas de una vez.
                if (l == null) Spacer(Modifier.height(280.dp)) else Fila(m, c.titulo, l!!, ancha)
            }
        }
    }
    if (ancha) FilasTv(filas) else filas()
}

@Composable
fun Fila(m: Modelo, titulo: String, l: List<Item>, ancha: Boolean, numerada: Boolean = false) {
    if (ancha) FilaCine(m, titulo, l, numerada)
    else if (l.isNotEmpty()) Column {
        Titulo(titulo, Modifier.padding(horizontal = 20.dp))
        LazyRow(contentPadding = PaddingValues(20.dp, 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            itemsIndexed(l, { _, x -> x.id }) { n, i ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (numerada) Numero(n + 1, 96)
                    Tarjeta(i.nombre, i.logo, false, Modifier.width(130.dp).recordar(m, "$titulo${i.cuenta}${i.tipo}${i.ext}"), nota = i.nota, largo = { m.favorito(i) }) { m.abrir(i) }
                }
            }
        }
    }
}

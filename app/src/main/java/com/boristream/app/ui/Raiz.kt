package com.boristream.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.boristream.app.BuildConfig
import com.boristream.app.R
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.boristream.app.datos.Propia

private fun icono(s: Seccion): ImageVector = when (s) {
    Seccion.INICIO -> Icons.Default.Home; Seccion.SERVIDORES -> Icons.Default.Dns; Seccion.TV -> Icons.Default.LiveTv; Seccion.DEPORTES -> Icons.Default.SportsBasketball; Seccion.PELIS -> Icons.Default.Movie
    Seccion.SERIES -> Icons.Default.VideoLibrary; Seccion.BUSCAR -> Icons.Default.Search; Seccion.AJUSTES -> Icons.Default.Settings; Seccion.COLECCIONES -> Icons.Default.CollectionsBookmark; Seccion.PROPIA -> Icons.Default.Star
}

@Composable
fun Raiz(m: Modelo = viewModel()) {
    val cuentas by m.cuentas.collectAsStateWithLifecycle()
    val minima by m.ajustes.minima.collectAsStateWithLifecycle()
    val ventana = (LocalContext.current as android.app.Activity).window
    val fondo = Noche
    @Suppress("DEPRECATION")
    LaunchedEffect(fondo) { fondo.toArgb().let { ventana.statusBarColor = it; ventana.navigationBarColor = it; ventana.decorView.setBackgroundColor(it) } }
    val guardado = rememberSaveableStateHolder()
    androidx.lifecycle.compose.LifecycleStartEffect(Unit) { m.alVolver(); onStopOrDispose { } }
    BoxWithConstraints(Modifier.fillMaxSize().background(Noche).systemBarsPadding().imePadding()) {
        val ancha = maxWidth >= 700.dp
        when {
            cuentas == null -> {}
            // Solo se cierra el paso si esa versión de verdad se puede descargar.
            minima > BuildConfig.VERSION_CODE && (m.version?.numero ?: 0) >= minima -> PantallaActualizar(m)
            m.eligiendo -> PantallaPerfiles(m)
            m.fichas.isNotEmpty() -> {
                BackHandler { m.fichas.removeAt(m.fichas.lastIndex) }
                val i = m.fichas.last()
                key(i.tipo, i.ext) { PantallaFicha(m, i, ancha) }
            }
            else -> {
                var salir by remember { mutableStateOf(false) }
                BackHandler { if (m.seccion != Seccion.INICIO) m.seccion = Seccion.INICIO else salir = true }
                if (salir) { val a = LocalContext.current as android.app.Activity; Confirmar("¿Salir de Boristream?", "Puedes volver cuando quieras.", "Salir", { salir = false }) { a.finish() } }
                val cuerpo: @Composable (Modifier) -> Unit = { mod ->
                    // Cada sección entra con un movimiento corto.
                    val entrada = remember(m.seccion) { Animatable(0f) }
                    LaunchedEffect(m.seccion) { entrada.animateTo(1f, tween(240)) }
                    Box(mod.graphicsLayer { alpha = entrada.value; translationY = (1 - entrada.value) * 18.dp.toPx() }) {
                        val propia = if (m.seccion == Seccion.PROPIA) m.corte.collectAsStateWithLifecycle().value.seccion else ""
                        guardado.SaveableStateProvider(m.seccion.name + propia) {
                            when (m.seccion) {
                                Seccion.INICIO -> PantallaInicio(m, ancha)
                                Seccion.SERVIDORES -> PantallaServidores(m)
                                Seccion.TV -> PantallaTv(m, ancha)
                                Seccion.DEPORTES -> PantallaDeportes(m, ancha)
                                Seccion.PELIS -> PantallaCine(m, com.boristream.app.datos.Tipo.PELI, ancha)
                                Seccion.SERIES -> PantallaCine(m, com.boristream.app.datos.Tipo.SERIE, ancha)
                                Seccion.BUSCAR -> PantallaBuscar(m)
                                Seccion.AJUSTES -> PantallaAjustes(m)
                                Seccion.PROPIA -> PantallaPropia(m, ancha)
                                Seccion.COLECCIONES -> PantallaColecciones(m, ancha)
                            }
                        }
                    }
                }
                if (ancha) Column(Modifier.fillMaxSize().resplandor()) { Barra(m); cuerpo(Modifier.weight(1f).fillMaxWidth()) }
                else Column(Modifier.fillMaxSize()) {
                    cuerpo(Modifier.weight(1f).fillMaxWidth())
                    BarraInferior(m)
                }
            }
        }
        Avisos(m)
    }
    m.opciones?.let { (e, l) -> ElegirCanal(m, e, l) }
    m.pidiendo?.let { Pedir(m, it) { m.pidiendo = null } }
    m.pidiendoPin?.let { (motivo, _) -> TecladoPin(motivo, m.errorPin, { m.pidiendoPin = null }, m::escribirPin) }
}

/** El panel pidió una versión más nueva que esta. */
@Composable
private fun PantallaActualizar(m: Modelo) {
    val v = m.version ?: return
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(100); runCatching { foco.requestFocus() } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(28.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Image(painterResource(R.drawable.logo), null, Modifier.size(96.dp)); Spacer(Modifier.height(20.dp))
        Text("Actualiza Boristream", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text("Para seguir viendo hace falta la versión ${v.nombre}. Tus favoritos y lo que estabas viendo se conservan.", Modifier.widthIn(max = 420.dp), color = Suave, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        m.avance?.let { a -> LinearProgressIndicator({ a }, Modifier.widthIn(max = 320.dp).fillMaxWidth(), BanderaRojo, Alta); Spacer(Modifier.height(16.dp)) }
        Boton(m.avance?.let { "Descargando ${(it * 100).toInt()} %" } ?: "Actualizar ahora", Modifier.focusRequester(foco)) { m.instalar(v) }
    }
}

/** Menú del celular: barra flotante azul; lo elegido va en rojo. */
@Composable
private fun BarraInferior(m: Modelo) {
    val forma = RoundedCornerShape(28.dp)
    Row(
        Modifier.padding(10.dp, 4.dp, 10.dp, 10.dp).fillMaxWidth().clip(forma).background(Brush.horizontalGradient(listOf(BanderaAzul, BanderaAzulHondo)))
            .estrellaDeFondo(0.08f).border(1.dp, Color(0x33FFFFFF), forma).padding(6.dp),
    ) {
        // En el celular solo caben seis: Servidores y Ajustes se abren desde Inicio, y Colecciones desde Inicio y Películas.
        Seccion.entries.filter { it != Seccion.SERVIDORES && it != Seccion.AJUSTES && it != Seccion.PROPIA && it != Seccion.COLECCIONES }.forEach { s ->
            val si = s == m.seccion
            val fondo by animateColorAsState(if (si) BanderaRojo else Color.Transparent, tween(220), label = "menu")
            Column(Modifier.weight(1f).pulsable(RoundedCornerShape(22.dp), 1f) { m.seccion = s }.background(fondo).padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(icono(s), null, tint = Color.White, modifier = Modifier.size(24.dp))
                Text(if (s == Seccion.TV) "TV" else s.titulo, color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = if (si) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Clip)
            }
        }
    }
}

/** Menú de arriba en pantallas grandes, con los colores de Puerto Rico. */
@Composable
private fun Barra(m: Modelo) {
    val tv = esTv()
    val extras by m.ajustes.extras.collectAsStateWithLifecycle()
    val corte by m.corte.collectAsStateWithLifecycle()
    val cuenta by m.cuenta.collectAsStateWithLifecycle()
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (tv && m.ultimoFoco == null) { delay(100); runCatching { foco.requestFocus() } } }
    // Las secciones propias van después de Deportes.
    val menu = listOf(Seccion.INICIO, Seccion.TV, Seccion.DEPORTES).map { it to null as Propia? } + extras.secciones.map { Seccion.PROPIA to it } + listOf(Seccion.PELIS, Seccion.SERIES, Seccion.COLECCIONES).map { it to null as Propia? }
    val forma = RoundedCornerShape(30.dp)
    Row(
        Modifier.padding(16.dp, 10.dp, 16.dp, 4.dp).fillMaxWidth().height(56.dp).clip(forma).background(Brush.horizontalGradient(listOf(BanderaAzul, BanderaAzulHondo))).border(1.dp, Color(0x33FFFFFF), forma).padding(end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(86.dp).fillMaxHeight().banderaPr())
        Row(
            Modifier.padding(start = 6.dp).widthIn(max = 180.dp).height(44.dp).semantics { contentDescription = "Cambiar servidor" }.pulsable(CircleShape, 1.03f) { m.ultimoFoco = null; m.seccion = Seccion.SERVIDORES }
                .background(if (m.seccion == Seccion.SERVIDORES) BanderaRojo else Color.Transparent).padding(14.dp, 0.dp, 8.dp, 0.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(cuenta?.nombre ?: "Servidores", Modifier.weight(1f, false), color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(Icons.Default.ArrowDropDown, null, tint = Color.White)
        }
        androidx.compose.foundation.lazy.LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically, contentPadding = PaddingValues(horizontal = 6.dp)) {
            items(menu.size) { n ->
                val (s, propia) = menu[n]
                val si = s == m.seccion && (propia == null || propia.id == corte.seccion)
                val fondo by animateColorAsState(if (si) BanderaRojo else Color.Transparent, tween(220), label = "menu")
                Box((if (si) Modifier.focusRequester(foco) else Modifier).height(44.dp).pulsable(CircleShape, 1.03f) { if (propia != null) m.irA(propia) else if (s == Seccion.COLECCIONES) m.irAColecciones() else { m.ultimoFoco = null; m.seccion = s } }.background(fondo).padding(horizontal = 12.dp), Alignment.Center) {
                    Text(propia?.nombre ?: s.titulo, color = Color.White, fontWeight = if (si) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
                }
            }
        }
        val perfil by m.perfil.collectAsStateWithLifecycle()
        for (s in listOf(Seccion.BUSCAR, Seccion.AJUSTES)) Box(Modifier.size(44.dp).pulsable(CircleShape, 1.05f) { if (s == Seccion.AJUSTES) m.irAjustes() else { m.ultimoFoco = null; m.seccion = s } }.background(if (m.seccion == s) BanderaRojo else Color.Transparent), Alignment.Center) {
            Icon(icono(s), s.titulo, tint = Color.White, modifier = Modifier.size(23.dp))
        }
        BotonPerfil(m, perfil)
    }
}

@Composable
private fun BoxScope.Avisos(m: Modelo) {
    LaunchedEffect(m.aviso) { if (m.aviso != null) { delay(4_000); m.aviso = null } }
    val t = m.aviso ?: m.sincronizando?.takeIf { m.cuentas.value?.isNotEmpty() == true }
    if (t != null) Row(
        Modifier.align(Alignment.BottomCenter).padding(bottom = 104.dp, start = 16.dp, end = 16.dp).background(Alta, RoundedCornerShape(24.dp)).padding(18.dp, 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (m.aviso == null) { CircularProgressIndicator(Modifier.size(18.dp), color = Turquesa, strokeWidth = 2.dp); Spacer(Modifier.width(12.dp)) }
        Text(t)
    }
}

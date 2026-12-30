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

private fun icono(s: Seccion): ImageVector = when (s) {
    Seccion.INICIO -> Icons.Default.Home; Seccion.SERVIDORES -> Icons.Default.Dns; Seccion.TV -> Icons.Default.LiveTv; Seccion.DEPORTES -> Icons.Default.SportsBasketball; Seccion.PELIS -> Icons.Default.Movie
    Seccion.SERIES -> Icons.Default.VideoLibrary; Seccion.BUSCAR -> Icons.Default.Search; Seccion.AJUSTES -> Icons.Default.Settings; Seccion.PROPIA -> Icons.Default.Star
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
                                Seccion.TV -> PantallaLista(m, com.boristream.app.datos.Tipo.VIVO, ancha)
                                Seccion.DEPORTES -> PantallaDeportes(m, ancha)
                                Seccion.PELIS -> PantallaLista(m, com.boristream.app.datos.Tipo.PELI, ancha)
                                Seccion.SERIES -> PantallaLista(m, com.boristream.app.datos.Tipo.SERIE, ancha)
                                Seccion.BUSCAR -> PantallaBuscar(m)
                                Seccion.AJUSTES -> PantallaAjustes(m)
                                Seccion.PROPIA -> PantallaPropia(m, ancha)
                            }
                        }
                    }
                }
                if (ancha) Row(Modifier.fillMaxSize()) { Barra(m); cuerpo(Modifier.weight(1f).fillMaxHeight()) }
                else Column(Modifier.fillMaxSize()) {
                    cuerpo(Modifier.weight(1f).fillMaxWidth())
                    BarraInferior(m)
                }
            }
        }
        Avisos(m)
    }
    m.opciones?.let { (e, l) -> ElegirCanal(m, e, l) }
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
        // En el celular solo caben seis: Servidores y Ajustes se abren desde Inicio.
        Seccion.entries.filter { it != Seccion.SERVIDORES && it != Seccion.AJUSTES && it != Seccion.PROPIA }.forEach { s ->
            val si = s == m.seccion
            val fondo by animateColorAsState(if (si) BanderaRojo else Color.Transparent, tween(220), label = "menu")
            Column(Modifier.weight(1f).pulsable(RoundedCornerShape(22.dp), 1f) { m.seccion = s }.background(fondo).padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(icono(s), null, tint = Color.White, modifier = Modifier.size(24.dp))
                Text(if (s == Seccion.TV) "TV" else s.titulo, color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = if (si) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Clip)
            }
        }
    }
}

/** Menú de TV y tablet: la bandera arriba y las secciones sobre azul. */
@Composable
private fun Barra(m: Modelo) {
    val tv = esTv()
    val extras by m.ajustes.extras.collectAsStateWithLifecycle()
    val corte by m.corte.collectAsStateWithLifecycle()
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (tv && m.ultimoFoco == null) { delay(100); runCatching { foco.requestFocus() } } }
    Column(Modifier.padding(12.dp).fillMaxHeight().width(196.dp).clip(RoundedCornerShape(28.dp)).background(Brush.verticalGradient(listOf(BanderaAzul, BanderaAzulHondo))).estrellaDeFondo(0.75f)) {
        Box(Modifier.fillMaxWidth().height(66.dp).banderaPr())
        Text("Boristream", Modifier.padding(20.dp, 8.dp, 12.dp, 2.dp), color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 4.dp), Arrangement.spacedBy(2.dp)) {
            // Las secciones propias van entre Deportes y Películas.
            val menu = Seccion.entries.filter { it != Seccion.PROPIA }.flatMap { s -> listOf(s to null) + if (s == Seccion.DEPORTES) extras.secciones.map { Seccion.PROPIA to it } else emptyList() }
            menu.forEach { (s, propia) ->
                val si = s == m.seccion && (propia == null || propia.id == corte.seccion)
                val fondo by animateColorAsState(if (si) BanderaRojo else Color.Transparent, tween(220), label = "menu")
                Row(
                    (if (si) Modifier.focusRequester(foco) else Modifier).fillMaxWidth().heightIn(min = 44.dp)
                        .pulsable(CircleShape, 1.03f) { if (propia != null) m.irA(propia) else { m.ultimoFoco = null; m.seccion = s } }
                        .background(fondo).padding(14.dp, 10.dp), verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(propia?.let { iconoPropio(it.icono) } ?: icono(s), null, tint = Color.White, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(12.dp))
                    Text(propia?.nombre ?: s.titulo, color = Color.White, fontWeight = if (si) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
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

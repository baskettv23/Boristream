package com.boristream.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.boristream.app.R
import kotlinx.coroutines.delay

private fun icono(s: Seccion): ImageVector = when (s) {
    Seccion.INICIO -> Icons.Default.Home; Seccion.SERVIDORES -> Icons.Default.Dns; Seccion.TV -> Icons.Default.LiveTv; Seccion.PELIS -> Icons.Default.Movie
    Seccion.SERIES -> Icons.Default.VideoLibrary; Seccion.BUSCAR -> Icons.Default.Search; Seccion.AJUSTES -> Icons.Default.Settings
}

@Composable
fun Raiz(m: Modelo = viewModel()) {
    val cuentas by m.cuentas.collectAsStateWithLifecycle()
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
            m.agregando -> PantallaCuenta(m)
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
                    Box(mod) {
                        guardado.SaveableStateProvider(m.seccion.name) {
                            when (m.seccion) {
                                Seccion.INICIO -> PantallaInicio(m, ancha)
                                Seccion.SERVIDORES -> PantallaServidores(m)
                                Seccion.TV -> PantallaLista(m, com.boristream.app.datos.Tipo.VIVO, ancha)
                                Seccion.PELIS -> PantallaLista(m, com.boristream.app.datos.Tipo.PELI, ancha)
                                Seccion.SERIES -> PantallaLista(m, com.boristream.app.datos.Tipo.SERIE, ancha)
                                Seccion.BUSCAR -> PantallaBuscar(m)
                                Seccion.AJUSTES -> PantallaAjustes(m)
                            }
                        }
                    }
                }
                if (ancha) Row(Modifier.fillMaxSize()) { Barra(m); cuerpo(Modifier.weight(1f).fillMaxHeight()) }
                else Column(Modifier.fillMaxSize()) {
                    cuerpo(Modifier.weight(1f).fillMaxWidth())
                    Row(Modifier.fillMaxWidth().background(Superficie).padding(4.dp), Arrangement.SpaceEvenly) {
                        // En el celular no caben siete: Servidores se abre desde Inicio.
                        Seccion.entries.filter { it != Seccion.SERVIDORES }.forEach { s ->
                            val si = s == m.seccion
                            Column(Modifier.weight(1f).pulsable(RoundedCornerShape(12.dp), 1f) { m.seccion = s }.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(icono(s), null, tint = if (si) Turquesa else Suave)
                                Text(if (s == Seccion.TV) "TV" else s.titulo, color = if (si) Turquesa else Suave, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
        Avisos(m)
    }
    m.pidiendoPin?.let { (motivo, _) -> TecladoPin(motivo, m.errorPin, { m.pidiendoPin = null }, m::escribirPin) }
}

@Composable
private fun Barra(m: Modelo) {
    val tv = esTv()
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (tv && m.ultimoFoco == null) { delay(100); runCatching { foco.requestFocus() } } }
    Column(Modifier.fillMaxHeight().width(184.dp).background(Superficie).padding(12.dp), Arrangement.spacedBy(6.dp)) {
        Row(Modifier.padding(8.dp, 8.dp, 0.dp, 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.logo), null, Modifier.size(32.dp)); Spacer(Modifier.width(8.dp))
            Text("Boristream", style = MaterialTheme.typography.titleMedium, maxLines = 1)
        }
        Seccion.entries.forEach { s ->
            val si = s == m.seccion
            Row(
                (if (si) Modifier.focusRequester(foco) else Modifier).fillMaxWidth().heightIn(min = 48.dp)
                    .pulsable(RoundedCornerShape(12.dp), 1.03f) { m.ultimoFoco = null; m.seccion = s }
                    .background(if (si) Alta else Superficie).padding(12.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icono(s), null, tint = if (si) Turquesa else Suave); Spacer(Modifier.width(12.dp))
                Text(s.titulo, color = if (si) Claro else Suave, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun BoxScope.Avisos(m: Modelo) {
    LaunchedEffect(m.aviso) { if (m.aviso != null) { delay(4_000); m.aviso = null } }
    val t = m.aviso ?: m.sincronizando?.takeIf { !m.agregando && m.cuentas.value?.isNotEmpty() == true }
    if (t != null) Row(
        Modifier.align(Alignment.BottomCenter).padding(bottom = 88.dp, start = 16.dp, end = 16.dp).background(Alta, RoundedCornerShape(24.dp)).padding(18.dp, 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (m.aviso == null) { CircularProgressIndicator(Modifier.size(18.dp), color = Turquesa, strokeWidth = 2.dp); Spacer(Modifier.width(12.dp)) }
        Text(t)
    }
}

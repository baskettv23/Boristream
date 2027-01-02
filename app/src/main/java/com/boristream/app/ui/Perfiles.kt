package com.boristream.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.boristream.app.datos.Perfil

private val colores = listOf(Color(0xFFD81E34), Color(0xFF1B5BD0), Color(0xFF118A4E), Color(0xFF8E3FC0), Color(0xFFC46210), Color(0xFF0E7C86))
private val iconos = listOf(Icons.Default.Person, Icons.Default.Face, Icons.Default.ChildCare, Icons.Default.Pets, Icons.Default.SportsBasketball, Icons.Default.MusicNote, Icons.Default.Star, Icons.Default.SportsEsports)

@Composable
fun Avatar(p: Perfil, tam: Dp) = Box(Modifier.size(tam).background(colores[p.color.mod(colores.size)], CircleShape), Alignment.Center) {
    Icon(iconos[p.icono.mod(iconos.size)], null, tint = Color.White, modifier = Modifier.size(tam * 0.58f))
}

@Composable
fun BotonPerfil(m: Modelo, p: Perfil) = Box(Modifier.size(44.dp).semantics { contentDescription = "Cambiar perfil" }.pulsable(CircleShape, 1.05f) { m.ultimoFoco = null; m.eligiendo = true }, Alignment.Center) { Avatar(p, 32.dp) }

/** ¿Quién está viendo? */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PantallaPerfiles(m: Modelo) {
    val l by m.ajustes.perfiles.collectAsStateWithLifecycle()
    val actual by m.perfil.collectAsStateWithLifecycle()
    var editando by remember { mutableStateOf(false) }
    var abierto by remember { mutableStateOf<Perfil?>(null) }
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { withFrameNanos { }; runCatching { foco.requestFocus() } }
    BackHandler { if (editando) editando = false else m.eligiendo = false }
    Column(Modifier.fillMaxSize().resplandor().verticalScroll(rememberScrollState()).padding(20.dp), Arrangement.spacedBy(28.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Text(if (editando) "Toca el perfil que quieras cambiar" else "¿Quién está viendo?", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            l.forEach { p ->
                Casilla(m.nombrePerfil(p), if (p.ninos) "Niños" else "", if (p.id == actual.id) Modifier.focusRequester(foco) else Modifier, { if (editando) abierto = p else m.usarPerfil(p) }) {
                    Avatar(p, 92.dp); if (editando) Box(Modifier.size(92.dp).background(Color(0x99000000), CircleShape), Alignment.Center) { Icon(Icons.Default.Edit, null, tint = Color.White) }
                }
            }
            if (!actual.ninos && l.size < 6) Casilla("Añadir", "", Modifier, { abierto = Perfil(java.util.UUID.randomUUID().toString().take(8), "", l.size, l.size) }) {
                Box(Modifier.size(92.dp).border(2.dp, Suave, CircleShape), Alignment.Center) { Icon(Icons.Default.Add, null, tint = Claro, modifier = Modifier.size(38.dp)) }
            }
        }
        if (!actual.ninos) Boton(if (editando) "Listo" else "Editar perfiles", icono = if (editando) Icons.Default.Check else Icons.Default.Edit, principal = false) { editando = !editando }
    }
    abierto?.let { p -> EditarPerfil(m, p, l.any { it.id == p.id }) { abierto = null } }
}

@Composable
private fun Casilla(nombre: String, detalle: String, mod: Modifier, alPulsar: () -> Unit, cara: @Composable BoxScope.() -> Unit) = Column(Modifier.width(116.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Box(mod.semantics { contentDescription = nombre }.pulsable(CircleShape, 1.08f) { alPulsar() }, Alignment.Center, content = cara)
    Spacer(Modifier.height(10.dp)); Text(nombre, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (detalle.isNotEmpty()) Text(detalle, color = Suave, style = MaterialTheme.typography.bodySmall)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditarPerfil(m: Modelo, p: Perfil, existe: Boolean, cerrar: () -> Unit) {
    var x by remember { mutableStateOf(p.copy(nombre = if (existe) m.nombrePerfil(p) else "")) }
    var error by remember { mutableStateOf(false) }
    var borrar by remember { mutableStateOf(false) }
    Ventana(cerrar, 460.dp) {
        Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) { Avatar(x, 56.dp); Campo(x.nombre, "Nombre", Modifier.weight(1f), fin = {}) { x = x.copy(nombre = it.take(20)); error = false } }
            if (error) Text("Escribe un nombre.", color = Coral)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                colores.forEachIndexed { n, c -> Box(Modifier.size(44.dp).semantics { contentDescription = "Color ${n + 1}" }.pulsable(CircleShape) { x = x.copy(color = n) }.background(c), Alignment.Center) { if (x.color.mod(colores.size) == n) Icon(Icons.Default.Check, null, tint = Color.White) } }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                iconos.forEachIndexed { n, i -> Box(Modifier.size(44.dp).semantics { contentDescription = "Dibujo ${n + 1}" }.pulsable(CircleShape) { x = x.copy(icono = n) }.background(if (x.icono.mod(iconos.size) == n) BanderaRojo else Alta), Alignment.Center) { Icon(i, null, tint = Color.White) } }
            }
            // El principal no puede ser de niños: siempre tiene que quedar uno que lo vea todo.
            if (p.id.isNotEmpty()) Opcion("Perfil de niños", x.ninos, icono = Icons.Default.ChildCare, detalle = "Solo enseña las categorías infantiles. Con un PIN, no pueden salir de él") { x = x.copy(ninos = !x.ninos) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (existe && p.id.isNotEmpty()) Boton("Borrar", principal = false) { borrar = true }
                Boton("Cancelar", principal = false) { cerrar() }
                Boton("Guardar") { if (x.nombre.isBlank()) error = true else { m.guardarPerfil(x.copy(nombre = x.nombre.trim())); cerrar() } }
            }
        }
    }
    if (borrar) Confirmar("¿Borrar a ${m.nombrePerfil(p)}?", "Se borran sus favoritos y lo que estaba viendo.", "Borrar", { borrar = false }) { m.borrarPerfil(p); cerrar() }
}

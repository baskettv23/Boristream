package com.boristream.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.boristream.app.BuildConfig
import com.boristream.app.R
import com.boristream.app.datos.*
import java.text.DateFormat
import java.util.Date

@Composable
fun PantallaCuenta(m: Modelo, sinCuentas: Boolean) {
    val primera = remember { sinCuentas }
    val inicial = remember { m.elegido.also { m.elegido = null } }
    var xtream by remember { mutableStateOf(inicial?.tipo != "m3u") }
    var nombre by remember { mutableStateOf(inicial?.nombre.orEmpty()) }
    var url by remember { mutableStateOf(inicial?.url.orEmpty()) }
    var usuario by remember { mutableStateOf("") }
    var clave by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var servidores by remember { mutableStateOf(emptyList<Servidor>()) }
    LaunchedEffect(Unit) { servidores = m.servidores() }
    val ocupado = m.sincronizando
    BackHandler(!primera || ocupado != null) { if (ocupado != null) m.cancelar() else m.agregando = false }
    val entrar = {
        error = null
        if (url.isBlank() || (xtream && (usuario.isBlank() || clave.isBlank()))) error = "Completa todos los campos."
        else m.agregar(nombre.trim(), if (xtream) Acceso(url.trim(), usuario.trim(), clave.trim()) else Acceso(url.trim()), xtream) { error = it }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 520.dp), Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.logo), null, Modifier.size(52.dp)); Spacer(Modifier.width(14.dp))
                Column {
                    Text(if (primera) "Boristream" else "Añadir servidor", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("Escribe los datos que te dio tu proveedor", color = Suave)
                }
            }
            if (ocupado != null) {
                Spacer(Modifier.height(24.dp))
                LinearProgressIndicator(Modifier.fillMaxWidth(), color = Turquesa, trackColor = Superficie)
                Text(ocupado, Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                Text("Las listas grandes pueden tardar unos minutos.", Modifier.fillMaxWidth(), color = Suave, textAlign = TextAlign.Center)
                Boton("Cancelar", Modifier.fillMaxWidth(), principal = false) { m.cancelar() }
                return@Column
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Boton("Xtream", Modifier.weight(1f), principal = xtream) { xtream = true }
                Boton("Enlace M3U", Modifier.weight(1f), principal = !xtream) { xtream = false }
            }
            if (servidores.isNotEmpty()) {
                Titulo("Servidores")
                servidores.forEach { s -> Opcion(s.nombre, s.url == url, icono = Icons.Default.Dns) { xtream = s.tipo != "m3u"; url = s.url; if (nombre.isBlank()) nombre = s.nombre } }
            }
            Campo(nombre, "Nombre (opcional)") { nombre = it }
            if (xtream) {
                Campo(url, "Servidor (dirección y puerto)", enlace = true) { url = it }
                Campo(usuario, "Usuario") { usuario = it }
                Campo(clave, "Clave", clave = true, fin = entrar) { clave = it }
            } else Campo(url, "Enlace de la lista M3U", enlace = true, fin = entrar) { url = it }
            error?.let { Text(it, color = Coral) }
            Boton("Entrar", Modifier.fillMaxWidth()) { entrar() }
            if (!primera) Boton("Cancelar", Modifier.fillMaxWidth(), principal = false) { m.agregando = false }
            Text("Tu cuenta se guarda cifrada y solo en este equipo. Boristream no incluye canales: usa listas que tengas derecho a ver.", color = Suave, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun PantallaAjustes(m: Modelo) {
    val cuentas by m.cuentas.collectAsStateWithLifecycle()
    val activa by m.cuenta.collectAsStateWithLifecycle()
    val hayPin by m.ajustes.hayPin.collectAsStateWithLifecycle()
    val abierto by m.abierto.collectAsStateWithLifecycle()
    val formato by m.ajustes.formatoVivo.collectAsStateWithLifecycle()
    val vlc by m.ajustes.primeroVlc.collectAsStateWithLifecycle()
    var borrar by remember { mutableStateOf<Cuenta?>(null) }
    var historial by remember { mutableStateOf(false) }
    var nuevo by remember { mutableStateOf(false) }
    var bloqueos by remember { mutableStateOf(false) }
    if (bloqueos) { BackHandler { bloqueos = false }; Bloqueos(m) { bloqueos = false }; return }

    LazyColumn(Modifier.widthIn(max = 720.dp).fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item { Titulo("Servidores") }
        items(cuentas.orEmpty(), { it.id }) { c ->
            val f = DateFormat.getDateInstance(DateFormat.MEDIUM, java.util.Locale("es"))
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Opcion(c.nombre, c.id == activa?.id, icono = Icons.Default.AccountCircle,
                    detalle = listOfNotNull(if (c.xtream) "Xtream" else "M3U", if (c.vence > 0) "Vence ${f.format(Date(c.vence))}" else null).joinToString(" · ")) { m.ajustes.activar(c.id) }
                Row(Modifier.padding(start = 14.dp, top = 6.dp), Arrangement.spacedBy(10.dp)) {
                    Boton("Actualizar lista", icono = Icons.Default.Refresh, principal = false) { m.actualizarLista(c.id) }
                    Boton("Borrar", icono = Icons.Default.Delete, principal = false) { m.conPin("Escribe el PIN para borrar") { borrar = c } }
                }
            }
        }
        item { Opcion("Añadir otro servidor", false, icono = Icons.Default.Add) { m.anadir(null) } }

        item { Titulo("Control parental") }
        if (!hayPin) item { Opcion("Crear PIN", false, icono = Icons.Default.Lock, detalle = "Esconde las categorías de adultos y las que tú elijas") { nuevo = true } }
        else {
            item { Opcion("Categorías bloqueadas", false, icono = Icons.Default.Lock, detalle = "Elige qué se esconde") { m.conPin("Escribe el PIN") { bloqueos = true } } }
            if (abierto) item { Opcion("Bloquear ahora", false, icono = Icons.Default.LockClock, detalle = "Está desbloqueado hasta que cierres la app") { m.abierto.value = false } }
            item { Opcion("Cambiar PIN", false, icono = Icons.Default.Password) { m.conPin("Escribe el PIN actual", true) { nuevo = true } } }
            item { Opcion("Quitar PIN", false, icono = Icons.Default.LockOpen) { m.conPin("Escribe el PIN actual", true) { m.ajustes.quitarPin(); m.abierto.value = false } } }
        }

        item { Titulo("Reproductor") }
        item { Opcion("ExoPlayer primero", !vlc, icono = Icons.Default.PlayCircle, detalle = "Recomendado. Si falla, prueba VLC solo") { m.ajustes.ponerVlc(false) } }
        item { Opcion("VLC primero", vlc, icono = Icons.Default.PlayCircle, detalle = "Úsalo si muchos canales no abren") { m.ajustes.ponerVlc(true) } }
        item { Opcion("Canales en formato TS", formato == "ts", icono = Icons.Default.LiveTv, detalle = "Solo cuentas Xtream") { m.ajustes.ponerFormato("ts") } }
        item { Opcion("Canales en formato HLS", formato == "m3u8", icono = Icons.Default.LiveTv, detalle = "Prueba este si los canales se cortan") { m.ajustes.ponerFormato("m3u8") } }

        item { Titulo("Aplicación") }
        val v = m.version
        if (v != null) item { Opcion(m.avance?.let { "Descargando ${(it * 100).toInt()} %" } ?: "Instalar la versión ${v.nombre}", true, icono = Icons.Default.SystemUpdate, detalle = v.notas.take(200)) { m.instalar(v) } }
        else item { Opcion("Buscar actualización", false, icono = Icons.Default.SystemUpdate, detalle = "Versión ${BuildConfig.VERSION_NAME}") { m.buscarVersion() } }
        item { Opcion("Borrar historial", false, icono = Icons.Default.DeleteSweep, detalle = "Seguir viendo y últimos canales") { historial = true } }
    }

    borrar?.let { c -> Confirmar("¿Borrar ${c.nombre}?", "Se borran también sus favoritos y su historial en este equipo.", "Borrar", { borrar = null }) { m.borrar(c) } }
    if (historial) Confirmar("¿Borrar historial?", "No se puede deshacer.", "Borrar", { historial = false }) { m.borrarHistorial() }
    if (nuevo) NuevoPin({ nuevo = false }) { m.ajustes.crearPin(it); m.abierto.value = false; nuevo = false; m.aviso = "PIN guardado." }
}

@Composable
private fun NuevoPin(cerrar: () -> Unit, listo: (String) -> Unit) {
    var primero by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    TecladoPin(if (primero == null) "Crea un PIN de 4 números" else "Repite el PIN", error, cerrar) {
        when (primero) { null -> { primero = it; error = null }; it -> listo(it); else -> { primero = null; error = "No coinciden. Empieza otra vez." } }
    }
}

@Composable
private fun Bloqueos(m: Modelo, cerrar: () -> Unit) {
    val grupos = listOf("TV en vivo" to Tipo.VIVO, "Películas" to Tipo.PELI, "Series" to Tipo.SERIE)
    val listas = grupos.map { m.categorias(it.second).collectAsStateWithLifecycle().value }
    LazyColumn(Modifier.widthIn(max = 720.dp).fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item { Boton("Listo") { cerrar() } }
        item { Text("Toca una categoría para bloquearla o desbloquearla.", color = Suave) }
        grupos.forEachIndexed { n, (titulo, tipo) ->
            if (listas[n].isNotEmpty()) item { Titulo(titulo) }
            items(listas[n], { tipo + it.cat }) { c ->
                Opcion(c.nombre, c.bloqueada, icono = if (c.bloqueada) Icons.Default.Lock else Icons.Default.LockOpen) { m.bloquear(c, !c.bloqueada) }
            }
        }
    }
}

package com.boristream.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.boristream.app.BuildConfig
import com.boristream.app.datos.*
import java.text.DateFormat
import java.util.Date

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
    var codigo by remember { mutableStateOf(false) }
    var paquete by remember { mutableStateOf<Pair<String, String>?>(null) }
    var bloqueos by remember { mutableStateOf(false) }
    var ninos by remember { mutableStateOf(false) }
    val perfiles by m.ajustes.perfiles.collectAsStateWithLifecycle()
    if (ninos) { BackHandler { ninos = false }; Bloqueos(m, true) { ninos = false }; return }
    if (bloqueos) { BackHandler { bloqueos = false }; Bloqueos(m) { bloqueos = false }; return }

    LazyColumn(Modifier.widthIn(max = 720.dp).fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // Las que se añadieron a mano antes de que todo pasara al panel.
        val propias = cuentas.orEmpty().filter { it.origen.isEmpty() }
        if (propias.isNotEmpty()) item { Titulo("Listas de este equipo") }
        items(propias, { it.id }) { c ->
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

        item { Titulo("Servidores") }
        item {
            val persona by m.ajustes.persona.collectAsStateWithLifecycle()
            val vence by m.ajustes.vence.collectAsStateWithLifecycle()
            val fecha = remember(vence) { runCatching { java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).parse(vence) }.getOrNull()?.let { DateFormat.getDateInstance(DateFormat.LONG, java.util.Locale("es")).format(it) } }
            Opcion("Escribir mi código", false, icono = Icons.Default.Key,
                detalle = listOfNotNull(persona.ifEmpty { null }, fecha?.let { "vence el $it" }).joinToString(" · ").ifEmpty { "Carga los servidores que te compartieron" }) { codigo = true }
        }
        if (cuentas.orEmpty().any { it.origen.startsWith("grupo:") }) item {
            val copia = androidx.compose.ui.platform.LocalClipboardManager.current
            Opcion("Copiar categorías para el panel", false, icono = Icons.Default.ContentCopy, detalle = "Para quien administra la app. No lleva claves") { m.copiarCategorias { copia.setText(androidx.compose.ui.text.AnnotatedString(it)) } }
        }
        if (propias.isNotEmpty()) item { Opcion("Pasar mis listas al panel", false, icono = Icons.Default.GroupAdd, detalle = "Para quien administra la app") { m.conPin("Escribe el PIN") { m.compartir { c, t -> paquete = c to t } } } }

        item { Titulo("Perfiles") }
        item { Opcion("Cambiar o añadir perfiles", false, icono = Icons.Default.People, detalle = "Cada uno con sus favoritos y lo que está viendo") { m.eligiendo = true } }
        if (perfiles.any { it.ninos }) item { Opcion("Categorías para niños", false, icono = Icons.Default.ChildCare, detalle = "Elige qué sale en los perfiles de niños") { ninos = true } }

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

        item { m.ajustes.relevo.collectAsStateWithLifecycle().value.let { r -> Opcion("Cambiar de servidor solo", r, icono = Icons.Default.SwapHoriz, detalle = "Si un canal no abre, lo busca en otro de tus servidores") { m.ajustes.ponerRelevo(!r) } } }

        item { Titulo("Vistas previas") }
        val previas = listOf(Triple(1, "Sin sonido", "Canales y tráilers en movimiento, callados"), Triple(2, "Con sonido", "Suenan al quedarte en uno"), Triple(0, "Apagadas", "Gasta menos internet y no ocupa pantallas de tu cuenta"))
        items(previas, { "previa${it.first}" }) { (n, t, d2) -> Opcion(t, m.ajustes.previas.collectAsStateWithLifecycle().value == n, icono = Icons.Default.Theaters, detalle = d2) { m.ajustes.ponerPrevias(n) } }
        item { Titulo("En los pósters") }
        val posters = listOf(Triple(0, "La película o serie", "Un pedazo, con el reproductor de la app. Usa una pantalla de tu cuenta"), Triple(1, "Tráiler de YouTube", "En algunos equipos sale negro"))
        items(posters, { "poster${it.first}" }) { (n, t, d2) -> Opcion(t, m.ajustes.posters.collectAsStateWithLifecycle().value == n, icono = Icons.Default.LocalMovies, detalle = d2) { m.ajustes.ponerPosters(n) } }
        item {
            val estado by produceState("Comprobando…", m.usaTmdb) { value = m.estadoTmdb() }
            Column(Modifier.padding(14.dp, 8.dp, 14.dp, 0.dp), Arrangement.spacedBy(4.dp)) {
            Text("TMDB: $estado", style = MaterialTheme.typography.bodyMedium)
            if (EstadoTrailer.texto.isNotEmpty()) Text("Última vista previa: ${EstadoTrailer.texto}", color = Suave, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (m.usaTmdb) item { Text("Este producto usa la API de TMDB, pero no está avalado ni certificado por TMDB.", Modifier.padding(14.dp, 6.dp), color = Suave, style = MaterialTheme.typography.bodySmall) }

        item { Titulo("Aplicación") }
        val v = m.version
        if (v != null) item { Opcion(m.avance?.let { "Descargando ${(it * 100).toInt()} %" } ?: "Instalar la versión ${v.nombre}", true, icono = Icons.Default.SystemUpdate, detalle = v.notas.take(200)) { m.instalar(v) } }
        else item { Opcion("Buscar actualización", false, icono = Icons.Default.SystemUpdate, detalle = "Versión ${BuildConfig.VERSION_NAME}") { m.buscarVersion() } }
        item { Opcion("Borrar historial", false, icono = Icons.Default.DeleteSweep, detalle = "Seguir viendo y últimos canales") { historial = true } }
    }

    if (codigo) CodigoGrupo(m) { codigo = false }
    paquete?.let { (c, t) -> Compartir(c, t) { paquete = null } }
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
private fun Bloqueos(m: Modelo, ninos: Boolean = false, cerrar: () -> Unit) {
    val grupos = listOf("TV en vivo" to Tipo.VIVO, "Películas" to Tipo.PELI, "Series" to Tipo.SERIE)
    val listas = grupos.map { m.categorias(it.second).collectAsStateWithLifecycle().value }
    LazyColumn(Modifier.widthIn(max = 720.dp).fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item { Boton("Listo") { cerrar() } }
        item { Text(if (ninos) "Marca las que pueden ver los niños. Ya van marcadas las que lo dicen en el nombre." else "Toca una categoría para bloquearla o desbloquearla.", color = Suave) }
        grupos.forEachIndexed { n, (titulo, tipo) ->
            if (listas[n].isNotEmpty()) item { Titulo(titulo) }
            items(listas[n], { tipo + it.cat }) { c ->
                if (ninos) Opcion(c.titulo, c.nino, icono = Icons.Default.ChildCare) { m.marcarNino(c, !c.nino) }
                else Opcion(c.titulo, c.bloqueada, icono = if (c.bloqueada) Icons.Default.Lock else Icons.Default.LockOpen) { m.bloquear(c, !c.bloqueada) }
            }
        }
    }
}

@Composable
fun CodigoGrupo(m: Modelo, cerrar: () -> Unit) {
    var c by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var ocupado by remember { mutableStateOf(false) }
    val usar = { if (!ocupado) { ocupado = true; error = null; m.usarCodigo(c, { error = it; ocupado = false }) { cerrar() } } }
    Ventana(cerrar) {
        Text("Mi código", style = MaterialTheme.typography.titleLarge)
        Text("Escribe el código que te dio quien administra la app.", color = Suave, textAlign = TextAlign.Center)
        Campo(c, "Código", fin = { usar() }) { c = it.uppercase().take(16) }
        error?.let { Text(it, color = Coral, textAlign = TextAlign.Center) }
        Boton(if (ocupado) "Comprobando…" else "Cargar servidores", Modifier.fillMaxWidth()) { usar() }
        Boton("Cancelar", Modifier.fillMaxWidth(), principal = false) { cerrar() }
    }
}

@Composable
private fun Compartir(codigo: String, texto: String, cerrar: () -> Unit) {
    val copia = androidx.compose.ui.platform.LocalClipboardManager.current
    val web = androidx.compose.ui.platform.LocalUriHandler.current
    var copiado by remember { mutableStateOf(false) }
    Ventana(cerrar, 420.dp) {
        Text("Pasar al panel", style = MaterialTheme.typography.titleLarge)
        Text("Código de este texto:", color = Suave)
        Text(codigo, color = Turquesa, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text("1. Apunta el código y copia el texto cifrado.\n2. Abre el panel y toca Importar.\n3. Pega el texto, escribe este código y guarda.", color = Suave)
        Boton(if (copiado) "Copiado" else "Copiar texto cifrado", Modifier.fillMaxWidth(), Icons.Default.ContentCopy) { copia.setText(androidx.compose.ui.text.AnnotatedString(texto)); copiado = true }
        Boton("Abrir el panel", Modifier.fillMaxWidth(), Icons.Default.OpenInNew, principal = false) { runCatching { web.openUri("https://baskettv23.github.io/Boristream/") } }
        Boton("Listo", Modifier.fillMaxWidth(), principal = false) { cerrar() }
    }
}

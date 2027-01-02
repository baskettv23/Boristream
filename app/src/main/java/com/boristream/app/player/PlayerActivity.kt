package com.boristream.app.player

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.boristream.app.App
import com.boristream.app.BuildConfig
import com.boristream.app.datos.*
import com.boristream.app.ui.*
import kotlinx.coroutines.*

/** Algo que se puede reproducir. En los episodios [serie] es el id de la serie. */
data class Pase(
    val cuenta: Long, val tipo: String, val ext: String, val nombre: String, val logo: String,
    val cat: String, val url: String, val formato: String, val serie: String = "", val nombreSerie: String = "",
    val temporada: Int = 0, val numero: Int = 0,
)

/** Temporizador para dormir. Vive fuera del reproductor para que siga contando si se cambia de canal o de película. */
object Dormir {
    var hasta by mutableLongStateOf(0L); private set
    var minutos by mutableIntStateOf(0); private set
    fun en(m: Int) { minutos = m; hasta = if (m == 0) 0 else android.os.SystemClock.elapsedRealtime() + m * BuildConfig.MINUTO }
    val falta get() = if (hasta == 0L) Long.MAX_VALUE else hasta - android.os.SystemClock.elapsedRealtime()
}

object Cola { var pases: List<Pase> = emptyList(); var indice = 0 }

class PlayerActivity : ComponentActivity(), Motor.Oyente {
    private val app get() = application as App
    private lateinit var marco: FrameLayout
    private var motor: Motor? = null
    private var tarea: Job? = null
    private var intentos = 0
    private var codigo: Int? = null
    private var otroFormato = false
    private var restante = 0L
    private var visible = false

    private var pase by mutableStateOf<Pase?>(null)
    private var cargando by mutableStateOf(true)
    private var sonando by mutableStateOf(true)
    private var error by mutableStateOf<String?>(null)
    private var controles by mutableStateOf(true)
    private var toque by mutableIntStateOf(0)
    private var posicion by mutableLongStateOf(0L)
    private var duracion by mutableLongStateOf(0L)
    private var velocidad by mutableFloatStateOf(1f)
    private var aspecto by mutableIntStateOf(0)
    private var otros by mutableStateOf<List<Pair<Cuenta, Item>>>(emptyList())
    private var hoja by mutableStateOf(false)
    /** Mensaje corto que se quita solo. */
    private var nota by mutableStateOf("")
    /** Servidores donde este canal ya no abrió, y el canal que se escogió al principio. */
    private val probados = HashSet<Long>()
    private var origen: Pair<List<Pase>, Int>? = null
    private var codigoOrigen: Int? = null
    private var avisado = false
    // Subtítulos de los addons: se dibujan aquí, igual con ExoPlayer que con VLC.
    private var ajenos by mutableStateOf<List<Sub>?>(null)
    private var buscandoSubs by mutableStateOf(false)
    private var ajeno by mutableStateOf<Sub?>(null)
    private var lineas by mutableStateOf<List<Linea>>(emptyList())
    private var desfase by mutableLongStateOf(0L)
    private val vivo get() = pase?.tipo == Tipo.VIVO

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        if (Cola.pases.isEmpty()) { finish(); return }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars())
        }
        marco = FrameLayout(this).apply { setBackgroundColor(android.graphics.Color.BLACK) }
        setContent { Tema { Pantalla() } }
    }

    override fun onStart() {
        super.onStart()
        visible = true
        if (Cola.pases.isNotEmpty()) { pase = null; ir(Cola.indice) }
        lifecycleScope.launch {
            var n = 0
            while (visible) {
                delay(500)
                motor?.let { posicion = it.posicion; duracion = it.duracion }
                // Tras un minuto estable se perdonan los fallos anteriores.
                if (!cargando && error == null && ++n % 120 == 0) { intentos = 0; probados.clear(); origen = null }
                when (Dormir.falta) {
                    in Long.MIN_VALUE..0L -> { Dormir.en(0); dormir(); break }
                    in 1L..BuildConfig.MINUTO -> if (!avisado) { avisado = true; nota = "Se apaga en 1 minuto. Puedes cambiarlo en Opciones." }
                    else -> avisado = false
                }
                if (n % 20 == 19) guardar()
            }
        }
    }

    override fun onStop() {
        super.onStop()
        guardar(); visible = false; tarea?.cancel(); quitarMotor()
    }

    /** Cierra el reproductor y deja la TV en su pantalla de inicio, para que se duerma sola. */
    private fun dormir() { finish(); app.primera?.moveTaskToBack(true) }

    private fun quitarMotor() { motor?.soltar(); motor = null; marco.removeAllViews() }

    private fun ir(i: Int, solo: Boolean = false) {
        val p = Cola.pases.getOrNull(i) ?: return
        if (!solo) { probados.clear(); origen = null; nota = "" }
        if (pase != null) guardar()
        Cola.indice = i; pase = p; intentos = 0; codigo = null; otroFormato = false; restante = 0; posicion = 0; duracion = 0; velocidad = 1f; otros = emptyList()
        ajenos = null; ajeno = null; lineas = emptyList(); desfase = 0; buscandoSubs = false
        mostrar()
        if (p.tipo == Tipo.VIVO) lifecycleScope.launch {
            delay(600)
            if (pase == p) { val l = app.repo.enOtros(p.cuenta, p.nombre, app.todoVisible); if (pase == p) otros = l }
        }
        tarea?.cancel()
        tarea = lifecycleScope.launch {
            // Al pasar canales rápido no se abre cada uno.
            if (motor != null && p.tipo == Tipo.VIVO) { motor?.pausar(); cargando = true; delay(350) }
            val g = withContext(Dispatchers.IO) { app.repo.datos.progreso(p.cuenta, p.tipo, p.ext) }
            restante = if (p.tipo == Tipo.VIVO) 0 else g?.posicion ?: 0
            if (p.tipo == Tipo.VIVO) guardar()
            abrir(app.ajustes.primeroVlc.value)
        }
    }

    /** El de Ajustes, o el que ya funcionó con este servidor; [otroFormato] prueba el contrario. */
    private fun formatoVivo(p: Pase): String {
        val f = app.formatoBueno[p.cuenta] ?: app.ajustes.formatoVivo.value
        return if (!otroFormato) f else if (f == "ts") "m3u8" else "ts"
    }

    private suspend fun abrir(vlc: Boolean) {
        val p = pase ?: return
        error = null; cargando = true
        try {
            val url = app.repo.enlace(p.cuenta, p.tipo, p.ext, p.url, p.formato, formatoVivo(p))
            if (!visible) return
            quitarMotor()
            val m = if (vlc) MotorVlc(this, this) else MotorExo(this, this)
            motor = m
            marco.addView(m.vista, FrameLayout.LayoutParams(-1, -1))
            m.aspecto(aspecto)
            m.abrir(url, restante)
            if (velocidad != 1f) m.velocidad(velocidad)
        } catch (e: CancellationException) { throw e } catch (e: Throwable) {
            cargando = false; error = Repositorio.mensaje(e)
        }
    }

    override fun alEstado(cargando: Boolean, sonando: Boolean) {
        this.cargando = cargando; this.sonando = sonando
        val p = pase
        if (!cargando && sonando && vivo && otroFormato && p != null) { app.formatoBueno[p.cuenta] = formatoVivo(p); otroFormato = false }
    }

    override fun alFallar(codigo: Int?) {
        val m = motor ?: return
        val p = pase ?: return
        if (!vivo && m.posicion > 0) restante = m.posicion
        val eraVlc = m is MotorVlc
        intentos++
        if (codigo != null) this.codigo = codigo
        tarea?.cancel()
        // Se suelta ya: con cuentas de una sola pantalla, la conexión vieja bloquearía a la nueva.
        quitarMotor(); cargando = true
        // Con los dos formatos probados, otro servidor suele arreglarlo antes que seguir insistiendo.
        if (intentos >= (if (codigo != null) 2 else 3) && relevar(p)) return
        tarea = lifecycleScope.launch {
            if (codigo != null && intentos <= if (vivo) 3 else 1) {
                // El servidor contestó que no: cambiar de reproductor no ayuda, cambiar de formato y esperar sí.
                delay(intentos * 2_000L)
                if (vivo) otroFormato = !otroFormato
                abrir(eraVlc)
            } else if (codigo == null && intentos <= if (vivo) 5 else 1) {
                if (vivo) otroFormato = intentos == 2 || intentos == 3
                if (intentos > 1) delay(2_000)
                abrir(!eraVlc)
            } else {
                // Si tampoco abrió en los demás, se vuelve al que se escogió y se explica ese.
                val q = origen?.takeIf { probados.size > 1 }?.let { (l, n) ->
                    Cola.pases = l; Cola.indice = n; this@PlayerActivity.codigo = codigoOrigen; nota = "Lo probé en ${probados.size} servidores."
                    l[n].also { pase = it; otros = app.repo.enOtros(it.cuenta, it.nombre, app.todoVisible) }
                } ?: p
                val porque = withTimeoutOrNull(12_000) { app.repo.diagnostico(q.cuenta, vivo, this@PlayerActivity.codigo) }
                cargando = false; mostrar()
                error = porque ?: "El servidor no responde. Puede estar caído o tu internet está lento."
            }
        }
    }

    override fun alTerminar() {
        if (vivo) return alFallar(null)
        val p = pase ?: return
        // Un corte de red puede parecer el final.
        if (duracion > 0 && posicion < duracion * 0.9 && intentos == 0) return alFallar(null)
        app.alcance.launch { app.repo.datos.quitarProgreso(p.cuenta, p.tipo, p.ext) }
        pase = null
        if (p.tipo == Tipo.EPISODIO && Cola.indice + 1 < Cola.pases.size) lifecycleScope.launch { ir(Cola.indice + 1) } else finish()
    }

    private fun guardar() {
        val p = pase ?: return
        val pos = motor?.posicion ?: 0
        val dur = motor?.duracion ?: 0
        val ahora = System.currentTimeMillis()
        val g = Progreso(p.cuenta, p.tipo, p.ext, if (p.nombreSerie.isEmpty()) p.nombre else "${p.nombreSerie} · ${p.nombre}", p.logo, p.cat, p.serie, pos, dur, ahora)
        app.alcance.launch {
            when {
                p.tipo == Tipo.VIVO -> app.repo.datos.ponerProgreso(g.copy(posicion = 0, duracion = 0))
                dur <= 0 || pos < 10_000 -> {}
                pos > dur * 0.95 -> app.repo.datos.quitarProgreso(p.cuenta, p.tipo, p.ext)
                else -> app.repo.datos.ponerProgreso(g)
            }
        }
    }

    /** Pasa solo al mismo canal en un servidor que no se haya probado. */
    private fun relevar(p: Pase): Boolean {
        if (!vivo || !app.ajustes.relevo.value) return false
        if (origen == null) { origen = Cola.pases to Cola.indice; codigoOrigen = codigo }
        probados += p.cuenta
        val (c, i) = otros.firstOrNull { it.first.id !in probados } ?: return false
        nota = "No abre aquí. Probando en ${c.nombre}…"
        cambiar(i, true)
        return true
    }

    /** Sigue viendo el mismo canal desde otro servidor. */
    private fun cambiar(i: Item, solo: Boolean = false) {
        hoja = false
        lifecycleScope.launch {
            val l = app.repo.datos.canales(i.cuenta, i.cat).ifEmpty { listOf(i) }
            guardar(); pase = null
            Cola.pases = l.map { Pase(it.cuenta, it.tipo, it.ext, it.nombre, it.logo, it.cat, it.url, it.formato) }
            ir(l.indexOfFirst { it.ext == i.ext }.coerceAtLeast(0), solo)
        }
    }

    private fun buscarSubs() {
        val p = pase ?: return
        buscandoSubs = true
        lifecycleScope.launch {
            val l = try { if (p.tipo == Tipo.EPISODIO) app.repo.subtitulos(p.cuenta, Tipo.SERIE, p.serie, p.temporada, p.numero, app.ajustes.extras.value.addons) else app.repo.subtitulos(p.cuenta, p.tipo, p.ext, 0, 0, app.ajustes.extras.value.addons) }
            catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }
            if (pase == p) { ajenos = l; buscandoSubs = false }
        }
    }
    private fun ponerAjeno(s: Sub?) {
        ajeno = s; lineas = emptyList(); desfase = 0
        if (s == null) return
        motor?.ponerSubtitulo(null)
        lifecycleScope.launch {
            val l = try { app.repo.lineas(s) } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }
            if (ajeno != s) return@launch
            if (l.isEmpty()) { ajeno = null; ajenos = ajenos?.minus(s); android.widget.Toast.makeText(this@PlayerActivity, "Ese no se pudo abrir. Prueba otro.", android.widget.Toast.LENGTH_SHORT).show() } else lineas = l
        }
    }

    private fun mostrar() { controles = true; toque++ }
    private fun saltar(ms: Long) {
        val m = motor ?: return
        if (duracion <= 0) return
        val a = (m.posicion + ms).coerceIn(0, (duracion - 1000).coerceAtLeast(0)); m.irA(a); posicion = a; mostrar()
    }
    private fun alternar() { motor?.let { if (it.sonando) it.pausar() else it.seguir() }; mostrar() }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        val baja = e.action == KeyEvent.ACTION_DOWN
        when (e.keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_SPACE -> { if (baja && e.repeatCount == 0) alternar(); return true }
            KeyEvent.KEYCODE_MEDIA_PLAY -> { if (baja) motor?.seguir(); return true }
            KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_MEDIA_STOP -> { if (baja) motor?.pausar(); return true }
            KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { if (baja) saltar(30_000); return true }
            KeyEvent.KEYCODE_MEDIA_REWIND -> { if (baja) saltar(-10_000); return true }
            KeyEvent.KEYCODE_CHANNEL_UP, KeyEvent.KEYCODE_MEDIA_NEXT -> { if (baja) ir(Cola.indice + 1); return true }
            KeyEvent.KEYCODE_CHANNEL_DOWN, KeyEvent.KEYCODE_MEDIA_PREVIOUS -> { if (baja) ir(Cola.indice - 1); return true }
        }
        if (!controles && !hoja) {
            val usada = when (e.keyCode) {
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER, KeyEvent.KEYCODE_MENU -> {
                    // Se abre al soltar para que la misma pulsación no active un botón.
                    if (!baja) mostrar(); true
                }
                KeyEvent.KEYCODE_DPAD_UP -> { if (baja) { if (vivo) ir(Cola.indice + 1) else mostrar() }; true }
                KeyEvent.KEYCODE_DPAD_DOWN -> { if (baja) { if (vivo) ir(Cola.indice - 1) else mostrar() }; true }
                KeyEvent.KEYCODE_DPAD_RIGHT -> { if (baja) { if (vivo) mostrar() else saltar(10_000) }; true }
                KeyEvent.KEYCODE_DPAD_LEFT -> { if (baja) { if (vivo) mostrar() else saltar(-10_000) }; true }
                else -> false
            }
            if (usada) return true
        } else if (baja) toque++
        return super.dispatchKeyEvent(e)
    }

    @Composable
    private fun Pantalla() {
        Box(Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) {
            detectTapGestures(onTap = { if (controles && error == null) controles = false else mostrar() },
                onDoubleTap = { p -> saltar(if (p.x > size.width / 2) 10_000 else -10_000) })
        }) {
            AndroidView({ marco }, Modifier.fillMaxSize())
            if (lineas.isNotEmpty()) {
                var texto by remember { mutableStateOf("") }
                LaunchedEffect(lineas) { while (true) { motor?.let { texto = Addons.en(lineas, it.posicion - desfase) }; delay(120) } }
                if (texto.isNotEmpty()) Text(texto, Modifier.align(Alignment.BottomCenter).padding(24.dp, 0.dp, 24.dp, if (controles) 150.dp else 30.dp).background(Color(0x99000000), androidx.compose.foundation.shape.RoundedCornerShape(8.dp)).padding(12.dp, 4.dp),
                    color = Color.White, style = MaterialTheme.typography.titleLarge, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
            if (cargando && error == null) CircularProgressIndicator(Modifier.align(Alignment.Center), color = Turquesa)
            LaunchedEffect(toque, controles, hoja, sonando, error) {
                if (controles && !hoja && sonando && error == null) { delay(5_000); controles = false }
            }
            BackHandler(hoja || (controles && error == null)) { if (hoja) hoja = false else controles = false }
            LaunchedEffect(nota) { if (nota.isNotEmpty()) { delay(7_000); nota = "" } }
            if (nota.isNotEmpty()) Text(nota, Modifier.align(Alignment.TopCenter).padding(top = if (controles) 84.dp else 24.dp).background(Color(0xDD0E1A3F), androidx.compose.foundation.shape.RoundedCornerShape(20.dp)).padding(18.dp, 10.dp), color = Color.White)
            if (controles) Controles()
            if (hoja) Opciones()
        }
    }

    @Composable
    private fun BoxScope.Controles() {
        val p = pase ?: return
        val foco = remember { FocusRequester() }
        LaunchedEffect(error, hoja) { if (!hoja) { withFrameNanos { }; runCatching { foco.requestFocus() } } }
        Row(
            Modifier.align(Alignment.TopStart).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color(0xCC000000), Color.Transparent))).padding(20.dp, 16.dp, 20.dp, 32.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BotonIcono(Icons.AutoMirrored.Filled.ArrowBack, "Volver") { finish() }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(p.nombre, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val sub = if (vivo) "EN VIVO" else p.nombreSerie
                if (sub.isNotEmpty()) Text(sub, color = if (vivo) Coral else Suave, style = MaterialTheme.typography.bodyMedium)
            }
        }
        error?.let { e ->
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.CloudOff, null, tint = Coral, modifier = Modifier.size(48.dp))
                Spacer(Modifier.height(8.dp)); Text(e, Modifier.widthIn(max = 460.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center); Spacer(Modifier.height(16.dp))
                Boton("Reintentar", Modifier.focusRequester(foco)) {
                    intentos = 0; codigo = null; otroFormato = false; tarea?.cancel(); tarea = lifecycleScope.launch { abrir(app.ajustes.primeroVlc.value) }
                }
                otros.take(3).forEach { (c, i) -> Spacer(Modifier.height(10.dp)); Boton("Ver en ${c.nombre}", icono = Icons.Default.Dns, principal = false) { cambiar(i) } }
            }
            return
        }
        Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xDD000000)))).padding(24.dp, 40.dp, 24.dp, 16.dp),
        ) {
            if (!vivo && duracion > 0) {
                var arrastre by remember { mutableStateOf<Float?>(null) }
                Slider(
                    arrastre ?: (posicion.toFloat() / duracion).coerceIn(0f, 1f),
                    { arrastre = it; toque++ },
                    onValueChangeFinished = { arrastre?.let { motor?.irA((it * duracion).toLong()); posicion = (it * duracion).toLong() }; arrastre = null },
                    colors = SliderDefaults.colors(thumbColor = Coral, activeTrackColor = Coral, inactiveTrackColor = Color(0x55FFFFFF)),
                    modifier = Modifier.height(28.dp).sinFocoTv(),
                )
                Text("${reloj(arrastre?.let { (it * duracion).toLong() } ?: posicion)} / ${reloj(duracion)}", style = MaterialTheme.typography.bodySmall, color = Suave)
                Spacer(Modifier.height(6.dp))
            }
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                val varios = Cola.pases.size > 1
                if (varios) BotonIcono(Icons.Default.SkipPrevious, if (vivo) "Canal anterior" else "Anterior") { ir(Cola.indice - 1) }
                if (!vivo) BotonIcono(Icons.Default.Replay10, "Atrás 10 segundos") { saltar(-10_000) }
                BotonIcono(if (sonando) Icons.Default.Pause else Icons.Default.PlayArrow, if (sonando) "Pausa" else "Reproducir", Modifier.focusRequester(foco), grande = true) { alternar() }
                if (!vivo) BotonIcono(Icons.Default.Forward10, "Adelante 10 segundos") { saltar(10_000) }
                if (varios) BotonIcono(Icons.Default.SkipNext, if (vivo) "Canal siguiente" else "Siguiente") { ir(Cola.indice + 1) }
                BotonIcono(Icons.Default.AspectRatio, "Tamaño: " + listOf("Ajustar", "Recortar", "Estirar")[aspecto]) { aspecto = (aspecto + 1) % 3; motor?.aspecto(aspecto) }
                BotonIcono(Icons.Default.Tune, "Opciones") { hoja = true }
            }
        }
    }

    @Composable
    private fun BoxScope.Opciones() {
        val m = motor ?: return
        var vuelta by remember { mutableIntStateOf(0) }
        val audios = remember(vuelta) { m.audios() }
        val subs = remember(vuelta) { m.subtitulos() }
        val foco = remember { FocusRequester() }
        LaunchedEffect(Unit) { withFrameNanos { }; runCatching { foco.requestFocus() } }
        LaunchedEffect(vuelta) { if (vuelta % 2 == 1) { delay(400); vuelta++ } }
        Column(
            Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(320.dp).background(Superficie)
                .pointerInput(Unit) { detectTapGestures { } }.verticalScroll(rememberScrollState()).padding(20.dp),
            Arrangement.spacedBy(6.dp),
        ) {
            Titulo("Reproductor")
            Opcion("Usar ${if (m is MotorVlc) "ExoPlayer" else "VLC"}", false, Modifier.focusRequester(foco)) {
                hoja = false; if (!vivo) restante = m.posicion
                tarea?.cancel(); tarea = lifecycleScope.launch { abrir(m !is MotorVlc) }
            }
            if (otros.isNotEmpty()) {
                Titulo("Este canal en otro servidor")
                otros.forEach { (c, i) -> Opcion(c.nombre, false, icono = Icons.Default.Dns, detalle = i.nombre) { cambiar(i) } }
            }
            if (audios.isNotEmpty()) { Titulo("Audio"); audios.forEach { a -> Opcion(a.nombre, a.activa) { m.ponerAudio(a.id); vuelta++ } } }
            val conAddon = !vivo && app.ajustes.extras.value.addons.any { it.subs }
            if (subs.isNotEmpty() || conAddon) {
                Titulo("Subtítulos")
                Opcion("Sin subtítulos", ajeno == null && subs.none { it.activa }) { ponerAjeno(null); m.ponerSubtitulo(null); vuelta++ }
                subs.forEach { a -> Opcion(a.nombre, ajeno == null && a.activa) { ponerAjeno(null); m.ponerSubtitulo(a.id); vuelta++ } }
                if (conAddon) {
                    val l = ajenos
                    if (l == null) Opcion(if (buscandoSubs) "Buscando…" else "Buscar subtítulos", false, icono = Icons.Default.Search) { if (!buscandoSubs) buscarSubs() }
                    else if (l.isEmpty()) Text("No encontré subtítulos para esto.", Modifier.padding(14.dp, 8.dp), color = Suave)
                    l?.forEach { s -> Opcion(s.nombre, s == ajeno) { ponerAjeno(s); vuelta++ } }
                    if (lineas.isNotEmpty()) {
                        Text(if (desfase == 0L) "Van a tiempo" else "%.1f s %s".format(java.util.Locale.US, kotlin.math.abs(desfase) / 1000f, if (desfase > 0) "más tarde" else "más temprano"), Modifier.padding(14.dp, 8.dp, 14.dp, 0.dp), color = Suave)
                        Opcion("Salen muy pronto: atrasar", false, icono = Icons.Default.Add) { desfase += 500 }
                        Opcion("Salen muy tarde: adelantar", false, icono = Icons.Default.Remove) { desfase -= 500 }
                    }
                }
            }
            Titulo("Apagar en")
            if (Dormir.minutos > 0) Text("Faltan ${(Dormir.falta / BuildConfig.MINUTO + 1).coerceAtLeast(1)} min", Modifier.padding(14.dp, 4.dp), color = Suave)
            listOf(0 to "No apagar", 30 to "30 minutos", 60 to "1 hora", 90 to "1 hora y media").forEach { (n, t) -> Opcion(t, Dormir.minutos == n, icono = Icons.Default.Bedtime) { Dormir.en(n); avisado = false } }
            if (!vivo) {
                Titulo("Velocidad")
                listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { v -> Opcion("${v}x", v == velocidad) { velocidad = v; m.velocidad(v) } }
            }
        }
    }

    companion object {
        /** Formato que sí abrió en cada servidor, mientras la app siga viva. */
        fun abrir(c: Context, pases: List<Pase>, indice: Int) {
            Cola.pases = pases; Cola.indice = indice.coerceAtLeast(0)
            c.startActivity(Intent(c, PlayerActivity::class.java))
        }
        fun reloj(ms: Long): String {
            val s = ms / 1000
            return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
        }
    }
}

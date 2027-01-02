package com.boristream.app.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.boristream.app.App
import com.boristream.app.BuildConfig
import com.boristream.app.datos.*
import com.boristream.app.player.Pase
import com.boristream.app.player.PlayerActivity
import com.boristream.app.sistema.Version
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Seccion(val titulo: String) { INICIO("Inicio"), SERVIDORES("Servidores"), TV("TV en vivo"), DEPORTES("Deportes"), PELIS("Películas"), SERIES("Series"), COLECCIONES("Colecciones"), BUSCAR("Buscar"), AJUSTES("Ajustes"), PROPIA("") }

/** Lo que se ve dentro de una sección propia; con cuenta 0 salen todas sus categorías. */
data class Corte(val seccion: String, val tipo: String, val cuenta: Long = 0, val cat: String = "")

/** Cuenta activa y si se puede enseñar todo (no hay PIN, o ya se escribió). */
data class Vista(val cuenta: Long, val todo: Boolean, val perfil: String = "")
data class Filtro(val vista: Vista, val tipo: String, val cat: String?)

/** Filtro de Deportes para las categorías deportivas de películas: eventos y repeticiones. */
const val REPETICIONES = "rep"
const val FAVORITOS = "\u0000fav"
/** Todo en una sola cuadrícula; en películas y series, sin elegir nada salen las filas. */
const val TODAS = "\u0000todas"
const val PAIS = "\u0000pais:"

@OptIn(ExperimentalCoroutinesApi::class, kotlinx.coroutines.FlowPreview::class)
class Modelo(a: Application) : AndroidViewModel(a) {
    private val app = a as App
    private val repo = app.repo
    private val d = repo.datos
    val ajustes = app.ajustes

    var seccion by mutableStateOf(Seccion.INICIO)
    val fichas = mutableStateListOf<Item>()
    var aviso by mutableStateOf<String?>(null)
    var pidiendoPin by mutableStateOf<Pair<String, () -> Unit>?>(null)
    var errorPin by mutableStateOf<String?>(null)
    var sincronizando by mutableStateOf<String?>(null); private set
    var version by mutableStateOf<Version?>(null)
    var avance by mutableStateOf<Float?>(null); private set
    var ultimoFoco: String? = null

    val abierto = MutableStateFlow(false)
    val cuentas: StateFlow<List<Cuenta>?> = d.cuentas().stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val cuenta: StateFlow<Cuenta?> = combine(cuentas, ajustes.activa) { l, id -> l?.firstOrNull { it.id == id } ?: l?.firstOrNull() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    // ---- perfiles ----
    val perfil: StateFlow<Perfil> = combine(ajustes.perfiles, d.modo()) { l, m -> l.firstOrNull { it.id == m?.perfil.orEmpty() } ?: l.first() }.stateIn(viewModelScope, SharingStarted.Eagerly, ajustes.perfiles.value.first())
    fun nombrePerfil(p: Perfil) = p.nombre.ifEmpty { ajustes.persona.value.ifEmpty { "Principal" } }
    /** Con varios perfiles, al abrir la app se pregunta quién está viendo. */
    var eligiendo by mutableStateOf(ajustes.perfiles.value.size > 1)
    fun usarPerfil(p: Perfil) {
        val de = perfil.value
        val cambiar: () -> Unit = {
            viewModelScope.launch {
                d.cambiarPerfil(p.id, p.ninos); repo.olvidarIndices()
                filas.clear(); dieces.clear(); listasAddon.clear(); fichas.clear(); nuevos.clear()
                elegida.values.forEach { it.value = null }; deporte.value = ""; texto.value = ""; coleccion = null
                ultimoFoco = null; seccion = Seccion.INICIO; eligiendo = false; verNuevos()
            }
        }
        // Del perfil de niños no se sale sin el PIN, si hay uno.
        if (de.ninos && !p.ninos) conPin("Escribe el PIN para salir del perfil de niños", true, cambiar) else cambiar()
    }
    fun guardarPerfil(p: Perfil) {
        val l = ajustes.perfiles.value
        ajustes.ponerPerfiles(if (l.any { it.id == p.id }) l.map { if (it.id == p.id) p else it } else l + p)
        if (p.id == perfil.value.id) viewModelScope.launch { d.cambiarPerfil(p.id, p.ninos); repo.olvidarIndices(); filas.clear(); dieces.clear(); listasAddon.clear() }
    }
    fun borrarPerfil(p: Perfil) = viewModelScope.launch {
        if (p.id.isEmpty()) return@launch
        if (perfil.value.id == p.id) d.cambiarPerfil("", ajustes.perfiles.value.first { it.id.isEmpty() }.ninos)
        d.olvidarFavoritos(p.id); d.olvidarProgreso(p.id)
        ajustes.ponerPerfiles(ajustes.perfiles.value.filter { it.id != p.id })
    }
    fun marcarNino(c: Categoria, si: Boolean) = viewModelScope.launch { d.marcarNino(c, si) }
    /** Ajustes se protege también en los perfiles de niños. */
    fun irAjustes() { val ir = { ultimoFoco = null; seccion = Seccion.AJUSTES }; if (perfil.value.ninos) conPin("Escribe el PIN para abrir Ajustes", true) { ir() } else ir() }

    val vista: StateFlow<Vista> = combine(cuenta.map { it?.id ?: 0L }, ajustes.hayPin, abierto, perfil) { c, pin, ab, p -> Vista(c, (!pin || ab) && !p.ninos, p.id + if (p.ninos) "|n" else "") }
        .distinctUntilChanged().stateIn(viewModelScope, SharingStarted.Eagerly, Vista(0, false))

    private fun <T> lista(f: (Vista) -> Flow<List<T>>) = vista.flatMapLatest(f).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val seguir = lista { d.seguirViendo(it.cuenta, it.todo) }
    val ultimos = lista { d.ultimosCanales(it.cuenta, it.todo) }
    val canales = lista { d.recientes(it.cuenta, Tipo.VIVO, it.todo) }
    val pelisNuevas = lista { d.recientes(it.cuenta, Tipo.PELI, it.todo) }
    val seriesNuevas = lista { d.recientes(it.cuenta, Tipo.SERIE, it.todo) }
    /** Títulos que el panel puso en la portada de Inicio. */
    val portada: StateFlow<List<Item>> = combine(vista, cuenta.map { it?.sincronizada }.distinctUntilChanged(), ajustes.extras.map { it.portada }.distinctUntilChanged()) { v, _, l -> v to l }
        .mapLatest { (v, l) -> if (l.isEmpty()) emptyList() else cuenta.value?.takeIf { it.id == v.cuenta }?.let { repo.portada(it, l, v.todo) }.orEmpty() }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(60_000), emptyList())
    /** Título que se está pidiendo por WhatsApp. */
    var pidiendo by mutableStateOf<String?>(null)
    val totales = d.totales().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val estados = mutableStateMapOf<Long, Estado?>()
    val conteos = lista { d.conteos(it.cuenta) }
    private val favs = listOf(Tipo.VIVO, Tipo.PELI, Tipo.SERIE).associateWith { t -> lista { d.favoritos(it.cuenta, t, it.todo) } }
    fun favoritos(tipo: String) = favs.getValue(tipo)
    private val cats = listOf(Tipo.VIVO, Tipo.PELI, Tipo.SERIE).associateWith { t -> lista { d.categorias(it.cuenta, t) } }
    fun categorias(tipo: String) = cats.getValue(tipo)

    val elegida = mutableMapOf<String, MutableStateFlow<String?>>()
    fun elegida(tipo: String) = elegida.getOrPut(tipo) { MutableStateFlow(null) }
    private val paginas = mutableMapOf<String, Flow<PagingData<Item>>>()
    fun items(tipo: String) = paginas.getOrPut(tipo) {
        combine(vista, elegida(tipo)) { v, c -> Filtro(v, tipo, c) }.distinctUntilChanged().flatMapLatest { f ->
            Pager(PagingConfig(60, enablePlaceholders = true, jumpThreshold = 300)) {
                if (f.cat == null || f.cat == TODAS) d.todos(f.vista.cuenta, tipo, f.vista.todo)
                else if (f.cat.startsWith(PAIS)) f.cat.removePrefix(PAIS).let { p -> d.dePais(f.vista.cuenta, p, categorias(Tipo.VIVO).value.filter { Paises.codigo(it.nombre) == p }.map { it.cat }.take(900), f.vista.todo) }
                else d.deCategoria(f.vista.cuenta, tipo, f.cat, f.vista.todo)
            }.flow
        }.cachedIn(viewModelScope)
    }

    /** Países que hay en el servidor: Puerto Rico primero y luego los que más canales tienen. */
    val paises: StateFlow<List<String>> = combine(lista { d.paises(it.cuenta, it.todo) }, categorias(Tipo.VIVO)) { l, c ->
        val n = HashMap<String, Int>()
        l.forEach { if (it.codigo in Paises.nombres) n.merge(it.codigo, it.total, Int::plus) }
        c.forEach { x -> Paises.codigo(x.nombre).takeIf { it.isNotEmpty() }?.let { n.merge(it, 30, Int::plus) } }
        n.entries.sortedWith(compareBy({ it.key != "PR" }, { -it.value })).map { it.key }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // ---- filas de películas y series ----
    private val vistos = mapOf(Tipo.PELI to Tipo.PELI, Tipo.SERIE to Tipo.EPISODIO).mapValues { (t, o) -> lista { d.vistos(it.cuenta, t, o, it.todo) } }
    fun vistos(tipo: String) = vistos.getValue(tipo)
    private val filas = HashMap<String, List<Item>>()
    private fun claveFila(c: Categoria) = "${c.cuenta}|${c.tipo}|${c.cat}|${vista.value}|${cuenta.value?.sincronizada}"
    fun filaLista(c: Categoria): List<Item>? = filas[claveFila(c)]
    suspend fun fila(c: Categoria): List<Item> = claveFila(c).let { k -> filas[k] ?: d.primeros(c.cuenta, c.tipo, c.cat, vista.value.todo).also { filas[k] = it } }
    private val dieces = HashMap<String, Pair<String, List<Item>>>()
    suspend fun diez(tipo: String, v: Vista): Pair<String, List<Item>> = "$tipo|$v|${cuenta.value?.sincronizada}|${repo.llaveTmdb.isNotEmpty()}".let { k ->
        dieces[k] ?: try { repo.diez(v.cuenta, tipo, v.todo).also { dieces[k] = it } } catch (e: CancellationException) { throw e } catch (e: Exception) { "" to emptyList() }
    }

    private val listasAddon = HashMap<String, List<Item>>()
    private fun claveLista(a: Addon, l: ListaAddon) = "${a.url}|${l.serie}|${l.id}|${vista.value}|${cuenta.value?.sincronizada}|${repo.llaveTmdb.isNotEmpty()}"
    fun listaLista(a: Addon, l: ListaAddon): List<Item>? = listasAddon[claveLista(a, l)]
    suspend fun listaAddon(a: Addon, l: ListaAddon): List<Item> = claveLista(a, l).let { k ->
        listasAddon[k] ?: try { cuenta.value?.let { c -> repo.listaAddon(c, a, l, vista.value.todo).also { listasAddon[k] = it } }.orEmpty() } catch (e: CancellationException) { throw e } catch (e: Exception) { android.util.Log.i("Boristream", "Addon ${a.nombre}: ${e.message}"); emptyList() }
    }

    // ---- vistas previas ----
    private val fichasListas = HashMap<Long, Ficha>()
    /** Primer capítulo de cada serie, para enseñar un pedazo en su póster. */
    private val capitulos = HashMap<Long, Episodio>()
    fun fichaLista(i: Item) = fichasListas[i.id]
    suspend fun fichaRapida(i: Item): Ficha? = fichasListas[i.id] ?: try {
        (if (i.tipo == Tipo.SERIE) repo.serie(i).let { (f, e) -> e.firstOrNull()?.let { capitulos[i.id] = it }; f } else repo.ficha(i)).also { if (fichasListas.size > 300) fichasListas.clear(); fichasListas[i.id] = it }
    } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
    private val guias = HashMap<Long, Pair<Long, List<Programa>>>()
    suspend fun guia(i: Item): List<Programa> {
        val ahora = System.currentTimeMillis()
        guias[i.id]?.let { (t, l) -> if (ahora - t < 600_000 && (l.isEmpty() || l[0].fin > ahora)) return l }
        return try { repo.guia(i).also { guias[i.id] = ahora to it } } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }
    }
    /** Fila de pósters que está abierta: al tocar en otra, la anterior se cierra. */
    var filaAbierta by mutableStateOf("")
    suspend fun estadoTmdb() = repo.estadoTmdb()
    val usaTmdb get() = repo.llaveTmdb.isNotEmpty()
    suspend fun sobraPantalla(cuenta: Long) = repo.sobraPantalla(cuenta)
    suspend fun enlacesPrevia(i: Item): List<String> = try {
        val f = app.formatoBueno[i.cuenta] ?: ajustes.formatoVivo.value
        if (i.tipo == Tipo.SERIE) capitulos[i.id]?.let { e -> listOf(repo.enlace(i.cuenta, Tipo.EPISODIO, e.ext, e.url, e.formato, f)) }.orEmpty()
        else listOf(f, if (f == "ts") "m3u8" else "ts").map { repo.enlace(i.cuenta, i.tipo, i.ext, i.url, i.formato, it) }.distinct()
    } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }

    // ---- guía completa ----
    var guiaAbierta by mutableStateOf(false)
    private val guiasLargas = HashMap<Long, Pair<Long, List<Programa>>>()
    private val turnosGuia = kotlinx.coroutines.sync.Semaphore(4)
    fun guiaLista(i: Item): List<Programa>? = guiasLargas[i.id]?.takeIf { System.currentTimeMillis() - it.first < 30 * 60_000 }?.second
    suspend fun guiaLarga(i: Item): List<Programa> = guiaLista(i) ?: try {
        turnosGuia.acquire()
        try { repo.guiaLarga(i) } finally { turnosGuia.release() }.also { if (guiasLargas.size > 1500) guiasLargas.clear(); guiasLargas[i.id] = System.currentTimeMillis() to it }
    } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }

    // ---- capítulos nuevos ----
    /** Series que sigue este perfil con un capítulo que no estaba: la serie y cuál es. */
    val nuevos = mutableStateListOf<Pair<Item, String>>()
    private val archivoCapitulos get() = java.io.File(app.filesDir, "capitulos.json")
    private fun leerCapitulos(): HashMap<String, String> = HashMap<String, String>().also { m -> runCatching { com.google.gson.JsonParser.parseString(archivoCapitulos.readText()).asJsonObject.entrySet().forEach { m[it.key] = it.value.asString } } }
    private fun guardarCapitulos(m: Map<String, String>) { runCatching { archivoCapitulos.writeText(com.google.gson.JsonObject().apply { m.forEach { (k, v) -> addProperty(k, v) } }.toString()) } }
    private fun claveSerie(i: Item, perfil: String) = "$perfil|${i.cuenta}|${i.ext}"
    private var buscaNuevos: Job? = null

    private var nuevosDe: String? = null
    /** Revisa las series favoritas y las que se están viendo, pocas veces al día y por perfil. */
    private fun verNuevos() {
        if (buscaNuevos?.isActive == true && nuevosDe == perfil.value.id) return
        buscaNuevos?.cancel(); nuevosDe = perfil.value.id
        buscaNuevos = viewModelScope.launch {
            val v = vista.first { it.cuenta != 0L }; val quien = perfil.value.id
            val series = (d.favoritos(v.cuenta, Tipo.SERIE, v.todo).first() + d.vistos(v.cuenta, Tipo.SERIE, Tipo.EPISODIO, v.todo).first()).distinctBy { it.id }.take(30)
            val m = withContext(Dispatchers.IO) { leerCapitulos() }
            val mostrar = { nuevos.clear(); nuevos += series.mapNotNull { s -> Novedades.aviso(m[claveSerie(s, quien)]).takeIf { it.isNotEmpty() }?.let { s to it } } }
            mostrar()
            if (System.currentTimeMillis() - ajustes.capitulos(quien) < 180 * BuildConfig.MINUTO) return@launch
            delay(3_000)
            for (s in series) { val k = claveSerie(s, quien); try { Novedades.revisar(m[k], repo.capitulos(s))?.let { m[k] = it } } catch (e: CancellationException) { throw e } catch (e: Exception) { /* otra vez será */ } }
            withContext(Dispatchers.IO) { guardarCapitulos(m) }; ajustes.ponerCapitulos(quien); mostrar()
        }
    }
    fun serieAbierta(i: Item) {
        if (nuevos.none { it.first.id == i.id }) return
        nuevos.removeAll { it.first.id == i.id }
        viewModelScope.launch(Dispatchers.IO) { val m = leerCapitulos(); val k = claveSerie(i, perfil.value.id); m[k]?.let { m[k] = Novedades.visto(it); guardarCapitulos(m) } }
    }

    // ---- deportes ----
    val deporte = MutableStateFlow("")
    val conteoDeportes = lista { d.conteoDeportes(it.cuenta, it.todo) }
    val primerosDeportes = lista { d.primerosDeportes(it.cuenta, it.todo) }
    val itemsDeportes: Flow<PagingData<Item>> = combine(vista, deporte) { v, c -> v to c }.distinctUntilChanged().flatMapLatest { (v, c) ->
        Pager(PagingConfig(60, enablePlaceholders = true, jumpThreshold = 300)) {
            if (c == REPETICIONES) d.deportes(v.cuenta, Tipo.PELI, "", v.todo) else d.deportes(v.cuenta, Tipo.VIVO, c, v.todo)
        }.flow
    }.cachedIn(viewModelScope)

    // ---- secciones propias ----
    val corte = MutableStateFlow(Corte("", Tipo.VIVO))
    val trozos: StateFlow<List<Trozo>> = combine(vista, corte.map { it.seccion }.distinctUntilChanged()) { v, s -> v to s }.flatMapLatest { (v, s) -> d.trozos(s, v.cuenta, v.todo) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val itemsPropios: Flow<PagingData<Item>> = combine(vista, corte) { v, c -> v to c }.distinctUntilChanged().flatMapLatest { (v, c) ->
        Pager(PagingConfig(60, enablePlaceholders = true, jumpThreshold = 300)) { d.deSeccion(c.seccion, c.tipo, c.cuenta, c.cat, v.cuenta, v.todo) }.flow
    }.cachedIn(viewModelScope)
    fun irA(p: Propia) { ultimoFoco = null; if (corte.value.seccion != p.id) corte.value = Corte(p.id, Tipo.VIVO); seccion = Seccion.PROPIA }

    // ---- colecciones ----
    private val sagas = MutableStateFlow<List<Saga>>(emptyList())
    var buscandoSagas by mutableStateOf(false)
    /** Colección abierta; nulo enseña todas. */
    var coleccion by mutableStateOf<String?>(null)
    var grupoColeccion by mutableStateOf(Colecciones.SAGA)
    @OptIn(ExperimentalCoroutinesApi::class)
    val colecciones: StateFlow<List<Coleccion>?> = combine(cuenta.map { (it?.id ?: 0L) to (it?.sincronizada ?: 0L) }.distinctUntilChanged(), sagas, d.cambiosPelis()) { c, s, _ -> c.first to s }
        .mapLatest { (c, s) -> repo.coleccionesDe(c, s) }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(60_000), null)

    /** Las sagas de TMDB quedan guardadas una semana; mientras llegan se enseñan las que salen del título. */
    fun cargarSagas() {
        if (buscandoSagas) return
        buscandoSagas = true
        viewModelScope.launch {
            try {
                val f = java.io.File(app.filesDir, "sagas.json")
                if (repo.llaveTmdb.isEmpty()) return@launch
                val (guardadas, vieja) = withContext(Dispatchers.IO) { (if (f.exists()) Colecciones.leer(f.readText()) else emptyList()) to (System.currentTimeMillis() - f.lastModified() > 7 * 86_400_000L) }
                if (guardadas.isNotEmpty() && sagas.value.isEmpty()) sagas.value = guardadas
                if (guardadas.isEmpty() || vieja) repo.bajarSagas().let { l -> if (l.isNotEmpty()) { withContext(Dispatchers.IO) { f.writeText(Colecciones.guardar(l)) }; sagas.value = l } }
            } catch (e: CancellationException) { throw e } catch (e: Exception) { /* quedan las del título */ } finally { buscandoSagas = false }
        }
    }
    suspend fun pelisDe(c: Coleccion): List<Item> { val l = c.pelis.map { it.id }.chunked(500).flatMap { d.porIds(it) }.associateBy { it.id }; return c.pelis.mapNotNull { l[it.id] } }
    fun abrirPeli(p: Peli) = viewModelScope.launch { d.porIds(listOf(p.id)).firstOrNull()?.let { abrir(it) } }
    fun favoritoPeli(p: Peli) = viewModelScope.launch { d.porIds(listOf(p.id)).firstOrNull()?.let { favorito(it) } }
    fun irAColecciones() { ultimoFoco = null; coleccion = null; seccion = Seccion.COLECCIONES }

    // ---- eventos ----
    var opciones by mutableStateOf<Pair<Evento, List<Pair<Cuenta, Item>>>?>(null)
    fun verEvento(e: Evento) = viewModelScope.launch {
        val l = repo.deEvento(e, vista.value.cuenta, vista.value.todo)
        when (l.size) {
            0 -> { aviso = "No encontré ese canal en tus servidores. Búscalo aquí."; texto.value = e.canales.firstOrNull().orEmpty(); seccion = Seccion.BUSCAR }
            1 -> abrir(l[0].second)
            else -> opciones = e to l
        }
    }

    val texto = MutableStateFlow("")
    /** Por tipo; dentro de cada uno, primero el servidor en uso y luego los demás. */
    val resultados: StateFlow<Map<String, List<Item>>> = combine(texto.debounce(350), vista) { t, v -> t.trim() to v }.mapLatest { (t, v) ->
        if (t.length < 2) emptyMap() else {
            val q = t.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
            listOf(Tipo.VIVO, Tipo.PELI, Tipo.SERIE).associateWith { t2 ->
                cuentas.value.orEmpty().sortedByDescending { it.id == v.cuenta }.flatMap { c -> d.buscar(c.id, t2, q, v.todo) }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

    init {
        viewModelScope.launch { vista.collect { app.todoVisible = it.todo } }
        viewModelScope.launch {
            // Al cambiar de cuenta se vuelve a "Todas".
            vista.map { it.cuenta }.distinctUntilChanged().drop(1).collect { elegida.values.forEach { it.value = null }; deporte.value = "" }
        }
        viewModelScope.launch {
            val l = cuentas.filterNotNull().first().sortedByDescending { it.id == ajustes.activa.value }
            if (l.none { it.id == ajustes.activa.value }) seccion = Seccion.SERVIDORES
            buscarIntegrados()
            mantener()
        }
        versionCallada()
    }

    // ---- cuentas ----
    private var tarea: Job? = null

    fun actualizarLista(id: Long, callado: Boolean = false) {
        if (sincronizando != null) return
        tarea = viewModelScope.launch {
            sincronizando = "Conectando…"
            try {
                repo.sincronizar(id) { sincronizando = it }
                if (!callado) aviso = "Lista actualizada."
            } catch (e: CancellationException) { throw e } catch (e: Exception) { aviso = Repositorio.mensaje(e) } finally { sincronizando = null }
        }
    }

    /** Servidor que se está poniendo al día en segundo plano. */
    var trabajando by mutableStateOf<Long?>(null); private set
    var buscando by mutableStateOf(false); private set

    private var ultimaBusqueda = Long.MAX_VALUE
    /** Al volver a la app se miran los cambios del panel, como mucho una vez por minuto. */
    fun alVolver() {
        ponerTema(ajustes.temaDeHoy()) // puede haber cambiado el día
        if (System.currentTimeMillis() - ultimaBusqueda > 60_000) viewModelScope.launch { buscarIntegrados(); mantener() }
    }

    private suspend fun buscarIntegrados() {
        buscando = true; ultimaBusqueda = System.currentTimeMillis()
        try { recibir(repo.integrar(ajustes.codigo)) }
        catch (e: CancellationException) { throw e } catch (e: Exception) { if (cuentas.value.isNullOrEmpty()) aviso = Repositorio.mensaje(e) } finally { buscando = false }
    }

    private fun recibir(r: Integrado) {
        r.aviso?.let { ajustes.ponerAviso(it) }
        if (r.paquete != null || r.aviso != null) ajustes.ponerExtras(r.paquete?.extras.orEmpty())
        if (seccion == Seccion.PROPIA && ajustes.extras.value.secciones.none { it.id == corte.value.seccion }) seccion = Seccion.INICIO
        r.paquete?.let {
            ajustes.ponerPersona(it.nombre, it.vence, it.tema); ajustes.ponerMinima(it.minima)
            if (repo.llaveTmdb != it.tmdb) { ajustes.tmdb = it.tmdb; repo.llaveTmdb = it.tmdb; fichasListas.clear(); dieces.clear() }
            if (it.minima > BuildConfig.VERSION_CODE && version == null) versionCallada()
        }
        ponerTema(ajustes.temaDeHoy())
    }

    private var ronda: Job? = null
    /** Actualiza una vez al día: todos los servidores, o solo el elegido si se apagó la sincronización automática. */
    private fun mantener() {
        if (ronda?.isActive == true) return
        ronda = viewModelScope.launch {
            val hechos = HashSet<Long>()
            while (true) {
                val act = cuenta.value?.id
                val c = d.cuentas().first().filter { it.id !in hechos && System.currentTimeMillis() - it.sincronizada > 24 * 3_600_000L && (ajustes.sincAuto.value || it.id == act) }
                    .sortedByDescending { it.id == act }.firstOrNull() ?: break
                hechos += c.id
                preparar(c.id)
            }
            verNuevos()
        }
    }

    private suspend fun preparar(id: Long) {
        trabajando = id
        try { repo.sincronizar(id) {} } catch (e: CancellationException) { throw e } catch (e: Exception) { estados[id] = Estado(false, Repositorio.mensaje(e)) } finally { trabajando = null }
    }

    fun ponerSincAuto(si: Boolean) { ajustes.ponerSincAuto(si); if (si) mantener() }

    fun usarCodigo(c: String, alFallar: (String) -> Unit, listo: () -> Unit) = viewModelScope.launch {
        try {
            repo.probarCodigo(c); ajustes.codigo = c
            recibir(repo.integrar(c)); mantener(); aviso = "Listo. Ya tienes tus servidores."; listo()
        } catch (e: CancellationException) { throw e } catch (e: Exception) { alFallar(Repositorio.mensaje(e)) }
    }

    /** Texto cifrado para importar en el panel y el código de un solo uso que lo abre. */
    fun compartir(listo: (String, String) -> Unit) = viewModelScope.launch {
        try {
            val c = com.boristream.app.datos.Grupo.codigo()
            listo(c, repo.exportar(c))
        } catch (e: CancellationException) { throw e } catch (e: Exception) { aviso = Repositorio.mensaje(e) }
    }

    fun revisar(todo: Boolean = false) = viewModelScope.launch {
        if (todo) { buscarIntegrados(); mantener() }
        cuentas.value.orEmpty().forEach { c -> launch { estados[c.id] = null; estados[c.id] = repo.estado(c) } }
    }

    /** Entra a un servidor: pasa a ser el activo y se abre su inicio. */
    fun entrar(c: Cuenta) {
        ajustes.activar(c.id); ultimoFoco = null; seccion = Seccion.INICIO
        if (c.sincronizada == 0L) viewModelScope.launch { if (trabajando != c.id) { sincronizando = "Preparando ${c.nombre}…"; try { preparar(c.id) } finally { sincronizando = null } } }
    }
    fun nombreDe(id: Long) = cuentas.value.orEmpty().let { l -> if (l.size > 1) l.firstOrNull { it.id == id }?.let { c -> c.nombre + if (c.region.isEmpty()) "" else " · ${c.region}" }.orEmpty() else "" }

    fun borrar(c: Cuenta) = viewModelScope.launch { d.borrarCuenta(c.id) }
    fun borrarHistorial() = viewModelScope.launch { d.borrarHistorial(vista.value.cuenta); aviso = "Historial borrado." }

    // ---- control parental ----
    /** Ejecuta [hacer] si no hay PIN o ya está desbloqueado; si no, lo pide. */
    fun conPin(motivo: String, siempre: Boolean = false, hacer: () -> Unit) {
        if (!ajustes.hayPin.value || (abierto.value && !siempre)) hacer() else { errorPin = null; pidiendoPin = motivo to hacer }
    }

    fun escribirPin(pin: String) {
        val (_, hacer) = pidiendoPin ?: return
        viewModelScope.launch {
            val ok = withContext(Dispatchers.Default) { ajustes.probar(pin) }
            if (ok) { pidiendoPin = null; abierto.value = true; hacer() }
            else errorPin = ajustes.espera().let { if (it > 0) "Demasiados intentos. Espera $it segundos." else "PIN incorrecto." }
        }
    }

    fun bloquear(c: Categoria, si: Boolean) = viewModelScope.launch { d.bloquear(Bloqueo(c.cuenta, c.tipo, c.cat, si)) }

    // ---- favoritos y reproducción ----
    fun esFavorito(i: Item) = d.esFavorito(i.cuenta, i.tipo, i.ext)
    fun favorito(i: Item) = viewModelScope.launch {
        if (d.hayFavorito(i.cuenta, i.tipo, i.ext)) { d.quitarFavorito(i.cuenta, i.tipo, i.ext); aviso = "Quitado de favoritos." }
        else { d.ponerFavorito(Favorito(i.cuenta, i.tipo, i.ext, System.currentTimeMillis())); aviso = "Añadido a favoritos." }
    }

    fun abrir(i: Item) {
        if (i.tipo != Tipo.VIVO) { fichas += i; return }
        viewModelScope.launch {
            val l = d.canales(i.cuenta, i.cat).ifEmpty { listOf(i) }
            ver(l.map(::pase), l.indexOfFirst { it.ext == i.ext })
        }
    }

    fun pase(i: Item) = Pase(i.cuenta, i.tipo, i.ext, i.nombre, i.logo, i.cat, i.url, i.formato)
    fun pase(e: Episodio, s: Item) = Pase(e.cuenta, Tipo.EPISODIO, e.ext, "T${e.temporada} E${e.numero} · ${e.nombre}", s.logo, s.cat, e.url, e.formato, s.ext, s.nombre, e.temporada, e.numero)
    fun ver(l: List<Pase>, n: Int) { app.primera?.let { PlayerActivity.abrir(it, l, n) } }

    fun continuar(p: Progreso) = viewModelScope.launch {
        try {
            if (p.tipo == Tipo.PELI) d.item(p.cuenta, p.tipo, p.ext)?.let { ver(listOf(pase(it)), 0) } ?: run { aviso = "Ya no está en tu lista." }
            else {
                val s = d.item(p.cuenta, Tipo.SERIE, p.serie) ?: run { aviso = "Ya no está en tu lista."; return@launch }
                val eps = repo.serie(s).second
                val n = eps.indexOfFirst { it.ext == p.ext }
                if (n >= 0) ver(eps.map { pase(it, s) }, n) else fichas += s
            }
        } catch (e: CancellationException) { throw e } catch (e: Exception) { aviso = Repositorio.mensaje(e) }
    }

    fun desdeCero(i: Item) = viewModelScope.launch { d.quitarProgreso(i.cuenta, i.tipo, i.ext); ver(listOf(pase(i)), 0) }
    fun olvidar(p: Progreso) = viewModelScope.launch { d.quitarProgreso(p.cuenta, p.tipo, p.ext); aviso = "Quitado de Seguir viendo." }
    suspend fun ficha(i: Item) = try { fichaLista(i) ?: repo.ficha(i) } catch (e: CancellationException) { throw e } catch (e: Exception) { Ficha(nota = i.nota) }
    suspend fun serie(i: Item) = repo.serie(i)
    suspend fun progreso(i: Item) = d.progreso(i.cuenta, i.tipo, i.ext)
    fun progresoSerie(i: Item) = d.progresoSerie(i.cuenta, i.ext)

    // ---- actualización ----
    private fun versionCallada() = viewModelScope.launch { try { version = app.actualizador.buscar() } catch (e: Exception) { if (e is CancellationException) throw e } }

    fun copiarCategorias(copiar: (String) -> Unit) = viewModelScope.launch {
        try { copiar(repo.exportarCategorias()); aviso = "Copiadas. Pégalas en el panel, en Categorías." }
        catch (e: CancellationException) { throw e } catch (e: Exception) { aviso = Repositorio.mensaje(e) }
    }

    fun buscarVersion() = viewModelScope.launch {
        try { version = app.actualizador.buscar(); if (version == null) aviso = "Ya tienes la versión más nueva." }
        catch (e: CancellationException) { throw e } catch (e: Exception) { aviso = Repositorio.mensaje(e) }
    }

    fun instalar(v: Version) {
        if (avance != null) return
        val a = app.actualizador
        if (!a.puedeInstalar()) { aviso = "Permite que Boristream instale apps y vuelve a tocar Actualizar."; a.pedirPermiso(); return }
        viewModelScope.launch {
            avance = 0f
            try { a.instalar(a.descargar(v) { avance = it }) }
            catch (e: CancellationException) { throw e } catch (e: Exception) { aviso = Repositorio.mensaje(e) } finally { avance = null }
        }
    }
}

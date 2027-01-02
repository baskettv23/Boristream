package com.boristream.app.datos

import com.boristream.app.BuildConfig
import com.boristream.app.datos.Xtream.obj
import com.boristream.app.datos.Xtream.txt
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.security.MessageDigest

/** [aviso] es null si no se pudo saber; [paquete], lo que abrió el código. */
data class Integrado(val aviso: String?, val paquete: Paquete?)
data class Estado(val bien: Boolean, val texto: String)
data class Servidor(val nombre: String, val tipo: String, val url: String, val region: String = "", val abierto: Boolean = false)
data class Ficha(val sinopsis: String = "", val genero: String = "", val anio: String = "", val nota: String = "", val reparto: String = "", val fondo: String = "",
    /** Id de YouTube. */ val trailer: String = "", /** Imagen con el título dibujado. */ val titulo: String = "", val duracion: Int = 0, val tmdb: String = "", val imdb: String = "",
    val donde: List<Donde> = emptyList(), val enlaceDonde: String = "")
/** Servicio donde también está la película o serie. */
data class Donde(val nombre: String, val logo: String)
/** Lo que dan en un canal; momentos en milisegundos. */
data class Programa(val titulo: String, val inicio: Long, val fin: Long)

class Repositorio(base: Base, private val http: OkHttpClient) {
    val datos = base.datos()
    private val turno = Mutex()
    /** Llave de TMDB que mandó el panel; vacía si no hay. */
    @Volatile var llaveTmdb = ""

    fun acceso(c: Cuenta): Acceso = try {
        JsonParser.parseString(Cifrado.abrir(c.secreto)).asJsonObject.let { Acceso(it.txt("url"), it.txt("usuario"), it.txt("clave")) }
    } catch (e: Exception) {
        throw ErrorLista("No se pudo abrir esta cuenta. Bórrala y vuelve a añadirla.")
    }

    private fun sellar(a: Acceso) = Cifrado.cifrar(JsonObject().apply {
        addProperty("url", a.url); addProperty("usuario", a.usuario); addProperty("clave", a.clave)
    }.toString())

    private fun pedir(url: String) = pedir(url.toHttpUrlOrNull() ?: throw ErrorLista("Esa dirección no es válida."))
    private fun pedir(url: HttpUrl, acepta: String? = null): Response {
        val r = http.newCall(Request.Builder().url(url).apply { acepta?.let { header("Accept", it) } }.build()).execute()
        if (!r.isSuccessful) {
            r.close()
            throw ErrorLista(when (r.code) {
                401, 403 -> "El servidor rechazó la cuenta (código ${r.code}). Revisa usuario y clave."
                404 -> "El servidor no encontró la lista (código 404). Revisa la dirección."
                else -> "El servidor respondió con el error ${r.code}."
            })
        }
        return r
    }

    private fun autorizar(a: Acceso): JsonObject {
        val r = pedir(Xtream.api(a)).use { Xtream.leer(it.body!!.charStream()) }
        val u = r?.get("user_info").obj() ?: throw ErrorLista("Ese servidor no responde como Xtream. Revisa la dirección.")
        if (u.txt("auth") == "0") throw ErrorLista("Usuario o clave incorrectos.")
        val estado = u.txt("status")
        if (estado.isNotEmpty() && !estado.equals("Active", true) && !estado.equals("Trial", true))
            throw ErrorLista(if (estado.equals("Expired", true)) "Esta cuenta está vencida." else "La cuenta no está activa ($estado).")
        return u
    }

    suspend fun sincronizar(id: Long, aviso: (String) -> Unit) = withContext(Dispatchers.IO) {
        turno.withLock {
            val c = datos.cuenta(id) ?: return@withLock
            val a = acceso(c)
            datos.vaciar(-id)
            try {
                val manual = datos.bloqueos(id).associate { (it.tipo to it.cat) to it.bloqueada }
                val vence = if (c.xtream) porXtream(id, a, manual, Arreglo(c.cats), aviso) else { porM3u(id, a, manual, Arreglo(c.cats), aviso); 0L }
                datos.marcar(id, System.currentTimeMillis(), vence)
            } finally {
                withContext(kotlinx.coroutines.NonCancellable) { datos.vaciar(-id) }
            }
        }
    }

    private suspend fun porXtream(id: Long, a: Acceso, manual: Map<Pair<String, String>, Boolean>, arreglo: Arreglo, aviso: (String) -> Unit): Long {
        aviso("Entrando a la cuenta…")
        val u = autorizar(a)
        var buenas = 0
        var fallo: Exception? = null
        for ((tipo, cats, lista, nombre) in listOf(
            Seccion(Tipo.VIVO, "get_live_categories", "get_live_streams", "canales"),
            Seccion(Tipo.PELI, "get_vod_categories", "get_vod_streams", "películas"),
            Seccion(Tipo.SERIE, "get_series_categories", "get_series", "series"),
        )) {
            kotlin.coroutines.coroutineContext.ensureActive()
            try {
                aviso("Buscando $nombre…")
                val cl = ArrayList<Categoria>()
                pedir(Xtream.api(a, cats)).use { r ->
                    Xtream.recorrer(r.body!!.charStream()) { m ->
                        val cat = m["category_id"] ?: return@recorrer
                        val n = m["category_name"].orEmpty().ifBlank { "Sin nombre" }
                        cl += arreglo.aplicar(Categoria(-id, tipo, cat, n, cl.size, manual[tipo to cat] ?: Adultos.es(n))).conMarca(manual)
                    }
                }
                datos.ponerCategorias(cl)
                val nombres = cl.associate { it.cat to it.nombre }
                val deportivas = if (tipo == Tipo.PELI) cl.associate { it.cat to Deportes.de(tipo, "", it.nombre, arreglo.destino(tipo, it.cat)) } else emptyMap()
                val lote = ArrayList<Item>(500)
                var n = 0
                pedir(Xtream.api(a, lista)).use { r ->
                    Xtream.recorrer(r.body!!.charStream()) { m ->
                        val ext = m["stream_id"] ?: m["series_id"] ?: return@recorrer
                        val cat = m["category_id"].orEmpty()
                        val deporte = when (tipo) { Tipo.VIVO -> Deportes.de(tipo, m["name"].orEmpty(), nombres[cat].orEmpty(), arreglo.destino(tipo, cat)); Tipo.PELI -> deportivas[cat].orEmpty(); else -> "" }
                        lote += Item(
                            cuenta = -id, tipo = tipo, ext = ext, nombre = m["name"].orEmpty().ifBlank { "Sin nombre" },
                            logo = m["stream_icon"] ?: m["cover"].orEmpty(), cat = cat, orden = n++,
                            formato = m["container_extension"].orEmpty(), nota = m["rating"].orEmpty(),
                            agregado = (m["added"] ?: m["last_modified"])?.toLongOrNull() ?: 0, deporte = deporte,
                        )
                        if (lote.size == 500) {
                            datos.ponerItems(lote); lote.clear(); aviso("%,d %s…".format(n, nombre))
                        }
                    }
                }
                datos.ponerItems(lote)
                if (n > 0) huerfanas(id, tipo, cl)
                datos.publicar(id, tipo)
                buenas++
            } catch (e: CancellationException) { throw e } catch (e: Exception) { fallo = e }
        }
        // Si solo falló una sección se conserva la versión anterior de esa sección.
        if (buenas == 0) throw fallo ?: ErrorLista("La cuenta no trajo contenido.")
        return u.txt("exp_date").toLongOrNull()?.times(1000) ?: 0
    }

    /** Lo que se marcó o desmarcó a mano para niños manda sobre lo que dice el nombre. */
    private fun Categoria.conMarca(manual: Map<Pair<String, String>, Boolean>) = manual[NINOS + tipo to cat]?.let { copy(nino = it) } ?: this

    private data class Seccion(val tipo: String, val cats: String, val lista: String, val nombre: String)

    private suspend fun huerfanas(id: Long, tipo: String, cl: List<Categoria>) {
        if (cl.isEmpty()) datos.ponerCategorias(listOf(Categoria(-id, tipo, "", "Sin categoría", 0, false)))
    }

    private suspend fun porM3u(id: Long, a: Acceso, manual: Map<Pair<String, String>, Boolean>, arreglo: Arreglo, aviso: (String) -> Unit) {
        aviso("Descargando la lista…")
        val url = a.url.trim().toHttpUrlOrNull() ?: throw ErrorLista("El enlace M3U no es válido.")
        val (u, p) = credenciales(url)
        val cats = LinkedHashMap<Pair<String, String>, Int>()
        val series = HashMap<String, String>()
        val vistos = HashMap<String, Int>()
        val lote = ArrayList<Item>(500)
        val caps = ArrayList<Episodio>(500)
        var n = 0
        val valida = pedir(url).use { r ->
            M3u.leer(r.body!!.charStream().buffered()) { e ->
                val tipo = M3u.tipo(e)
                val grupo = e.grupo.ifBlank { "Sin categoría" }
                if (cats[tipo to grupo] == null) {
                    cats[tipo to grupo] = cats.size
                    datos.ponerCategorias(listOf(arreglo.aplicar(Categoria(-id, tipo, grupo, grupo, cats.size, manual[tipo to grupo] ?: Adultos.es(grupo))).conMarca(manual)))
                }
                val guardada = ocultar(e.url, u, p)
                fun unico(clave: String): String {
                    val v = vistos.merge(clave, 1, Int::plus)!!
                    return huella(if (v == 1) clave else "$clave#$v")
                }
                if (tipo == Tipo.SERIE) {
                    val c = M3u.capitulo(e.nombre) ?: Capitulo(e.nombre, 1, 1)
                    val clave = "s|$grupo|${c.serie.lowercase()}"
                    val s = series.getOrPut(clave) {
                        huella(clave).also {
                            lote += Item(cuenta = -id, tipo = tipo, ext = it, nombre = c.serie, logo = e.logo, cat = grupo, orden = n)
                        }
                    }
                    caps += Episodio(
                        cuenta = -id, serie = s, ext = unico("e|$clave|${c.temporada}|${c.numero}"),
                        temporada = c.temporada, numero = c.numero, nombre = e.nombre, url = guardada, formato = M3u.formato(e.url),
                    )
                } else {
                    lote += Item(
                        cuenta = -id, tipo = tipo, ext = unico("$tipo|$grupo|${e.nombre}"), nombre = e.nombre,
                        logo = e.logo, cat = grupo, orden = n, url = guardada, formato = M3u.formato(e.url),
                        deporte = Deportes.de(tipo, e.nombre, grupo, arreglo.destino(tipo, grupo)),
                    )
                }
                n++
                if (lote.size >= 500) { datos.ponerItems(lote); lote.clear() }
                if (caps.size >= 500) { datos.ponerEpisodios(caps); caps.clear() }
                if (n % 1000 == 0) aviso("%,d elementos…".format(n))
            }
        }
        if (!valida || n == 0) throw ErrorLista("Ese enlace no devolvió una lista M3U.")
        datos.ponerItems(lote); datos.ponerEpisodios(caps)
        for (t in listOf(Tipo.VIVO, Tipo.PELI, Tipo.SERIE)) datos.publicar(id, t)
    }

    private fun credenciales(u: HttpUrl) = u.queryParameter("username").orEmpty() to u.queryParameter("password").orEmpty()

    /** Los enlaces M3U llevan usuario y clave: se guardan con marcas en su lugar. */
    private fun ocultar(url: String, u: String, p: String) =
        if (u.length < 3 || p.length < 3) url else url.replace("/$u/$p/", "/{u}/{p}/")

    private fun huella(s: String) =
        MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).take(10).joinToString("") { "%02x".format(it) }

    /** Enlace final para reproducir. */
    suspend fun enlace(cuenta: Long, tipo: String, ext: String, url: String, formato: String, vivo: String): String = withContext(Dispatchers.IO) {
        val c = datos.cuenta(cuenta) ?: throw ErrorLista("La cuenta ya no existe.")
        val a = acceso(c)
        if (!c.xtream) {
            val (u, p) = a.url.trim().toHttpUrlOrNull()?.let { credenciales(it) } ?: ("" to "")
            return@withContext url.replace("/{u}/{p}/", "/$u/$p/")
        }
        when (tipo) {
            Tipo.VIVO -> Xtream.video(a, "live", ext, vivo)
            Tipo.PELI -> Xtream.video(a, "movie", ext, formato.ifEmpty { "mp4" })
            else -> Xtream.video(a, "series", ext, formato.ifEmpty { "mp4" })
        }
    }

    suspend fun ficha(i: Item): Ficha = withContext(Dispatchers.IO) {
        val c = datos.cuenta(i.cuenta)
        if (c == null || !c.xtream) return@withContext completar(Ficha(nota = i.nota), i, null)
        val info = pedir(Xtream.api(acceso(c), "get_vod_info", "vod_id" to i.ext)).use { Xtream.leer(it.body!!.charStream()) }
        info?.get("info").obj().let { completar(aFicha(it, i), i, it) }
    }

    suspend fun serie(i: Item): Pair<Ficha, List<Episodio>> = withContext(Dispatchers.IO) {
        val c = datos.cuenta(i.cuenta) ?: return@withContext Ficha() to emptyList()
        if (!c.xtream) return@withContext completar(Ficha(), i, null) to datos.episodios(i.cuenta, i.ext)
        val r = pedir(Xtream.api(acceso(c), "get_series_info", "series_id" to i.ext)).use { Xtream.leer(it.body!!.charStream()) }
        r?.get("info").obj().let { completar(aFicha(it, i), i, it) } to Xtream.episodios(r, i.cuenta, i.ext)
    }

    private fun completar(f: Ficha, i: Item, info: JsonObject?): Ficha = if (llaveTmdb.isEmpty()) f else try {
        Tmdb(http, llaveTmdb).completar(f, i.nombre, i.tipo == Tipo.SERIE, info.txt("tmdb_id").ifEmpty { info.txt("tmdb") })
    } catch (e: Exception) { f }

    /** Si TMDB acepta la llave, en palabras para Ajustes. */
    suspend fun estadoTmdb(): String = withContext(Dispatchers.IO) {
        if (llaveTmdb.isEmpty()) "Sin llave. Se pone en el panel."
        else try { when (val c = Tmdb(http, llaveTmdb).probar()) { 200 -> "Conectado"; 401 -> "TMDB no acepta la llave. Revísala en el panel."; else -> "TMDB respondió con el error $c. Prueba más tarde." } }
        catch (e: CancellationException) { throw e } catch (e: Exception) { "No se pudo conectar con TMDB." }
    }

    /** Carpeta de la app, para guardar los títulos ya traducidos. */
    var carpeta: java.io.File? = null
    private val traducidos: java.util.concurrent.ConcurrentHashMap<String, Parte> by lazy {
        java.util.concurrent.ConcurrentHashMap<String, Parte>().also { m -> runCatching { carpeta?.let { java.io.File(it, "titulos.json") }?.takeIf { it.exists() }?.readText()?.let { t -> Colecciones.leer(t).forEach { s -> s.partes.firstOrNull()?.let { p -> m[s.nombre] = p } } } } }
    }
    private val indices = java.util.concurrent.ConcurrentHashMap<String, Addons.Indice>()
    private val turnosAddon = kotlinx.coroutines.sync.Semaphore(5)

    /** Lista de un addon con lo que de verdad hay en el servidor, y los pósters del addon. */
    suspend fun listaAddon(cuenta: Cuenta, a: Addon, l: ListaAddon, todo: Boolean): List<Item> = withContext(Dispatchers.IO) {
        val u = a.url.toHttpUrlOrNull()!!.newBuilder().addPathSegment("catalog").addPathSegment(if (l.serie) "series" else "movie").addPathSegment(l.id + ".json").build().toString()
        val metas = pedir(u).use { Addons.metas(Xtream.leer(it.body!!.charStream())) }.take(100)
        val tipo = if (l.serie) Tipo.SERIE else Tipo.PELI
        val indice = indice(cuenta, tipo, todo)
        val antes = traducidos.size
        val ids = kotlinx.coroutines.coroutineScope {
            metas.map { m -> async {
                val directo = Parte(listOf(Tmdb.simple(m.nombre)), m.anio)
                // Las listas suelen venir en inglés: TMDB dice cómo se llama en español.
                val p = if (!m.id.startsWith("tt") || llaveTmdb.isEmpty()) null else traducidos[m.id] ?: run {
                    turnosAddon.acquire()
                    try { Tmdb(http, llaveTmdb).porImdb(m.id)?.also { traducidos[m.id] = it } } catch (e: CancellationException) { throw e } catch (e: Exception) { null } finally { turnosAddon.release() }
                }
                (p?.let { indice.buscar(it) } ?: indice.buscar(directo))?.let { it to m.poster }
            } }.map { it.await() }.filterNotNull().distinctBy { it.first }
        }
        if (traducidos.size > antes) runCatching { carpeta?.let { java.io.File(it, "titulos.json") }?.writeText(Colecciones.guardar(traducidos.entries.take(5000).map { Saga(it.key, "", false, listOf(it.value)) })) }
        val items = datos.porIds(ids.map { it.first }).associateBy { it.id }
        ids.mapNotNull { (id, poster) -> items[id]?.let { if (poster.isEmpty()) it else it.copy(logo = poster) } }
    }

    private suspend fun indice(c: Cuenta, tipo: String, todo: Boolean): Addons.Indice {
        val k = "${c.id}|$tipo|$todo|${c.sincronizada}"
        return indices[k] ?: Addons.Indice(datos.titulos(c.id, tipo, todo)).also { indices.keys.removeAll { x -> x.startsWith("${c.id}|$tipo|") }; indices[k] = it }
    }

    /** Al cambiar de perfil cambia lo que se puede ver. */
    fun olvidarIndices() = indices.clear()

    /** Lo que el panel escogió para la portada, si este servidor lo tiene. */
    suspend fun portada(c: Cuenta, l: List<Elegida>, todo: Boolean): List<Item> = withContext(Dispatchers.IO) {
        val ids = l.mapNotNull { e -> indice(c, if (e.serie) Tipo.SERIE else Tipo.PELI, todo).buscar(e.parte)?.let { it to e.poster } }.distinctBy { it.first }
        val items = datos.porIds(ids.map { it.first }).associateBy { it.id }
        ids.mapNotNull { (id, u) -> items[id]?.let { if (u.isEmpty()) it else it.copy(logo = u) } }
    }

    /** Subtítulos de los addons para lo que se está viendo, primero en español. */
    suspend fun subtitulos(cuenta: Long, tipo: String, ext: String, temporada: Int, numero: Int, addons: List<Addon>): List<Sub> = withContext(Dispatchers.IO) {
        val i = datos.item(cuenta, tipo, ext) ?: return@withContext emptyList()
        val f = if (tipo == Tipo.SERIE) serie(i).first else ficha(i)
        if (f.imdb.isEmpty()) return@withContext emptyList()
        val ruta = if (tipo == Tipo.SERIE) "series/${f.imdb}:$temporada:$numero.json" else "movie/${f.imdb}.json"
        val l = addons.filter { it.subs }.flatMap { a -> try { pedir("${a.url}/subtitles/$ruta").use { Addons.subtitulos(Xtream.leer(it.body!!.charStream()), a.nombre) } } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() } }
        listOf(true to "Español", false to "Inglés").flatMap { (es, n) -> l.filter { it.first == es }.distinctBy { it.second.url }.take(if (es) 10 else 4).mapIndexed { k, (_, s) -> Sub("$n ${k + 1} · ${s.nombre}", s.url) } }
    }
    suspend fun lineas(s: Sub): List<Linea> = withContext(Dispatchers.IO) { pedir(s.url).use { r -> Addons.lineas(r.body!!.source().let { it.request(4_000_000); it.buffer.readByteArray() }) } }

    suspend fun coleccionesDe(cuenta: Long, sagas: List<Saga>): List<Coleccion> = withContext(Dispatchers.Default) { Colecciones.agrupar(datos.pelis(cuenta, false), sagas) }

    /** Baja las sagas conocidas. Son unas mil consultas pequeñas: se hace una vez por semana, de pocas en pocas. */
    suspend fun bajarSagas(): List<Saga> = withContext(Dispatchers.IO) {
        val t = Tmdb(http, llaveTmdb); val turnos = kotlinx.coroutines.sync.Semaphore(5); val fallas = java.util.concurrent.atomic.AtomicInteger()
        suspend fun una(f: () -> Saga?): Saga? { turnos.acquire(); return try { if (fallas.get() > 25) null else f() } catch (e: Exception) { fallas.incrementAndGet(); null } finally { turnos.release() } }
        val l = kotlinx.coroutines.coroutineScope {
            (Colecciones.conocidas.map { n -> async { una { t.saga(n) } } } + Colecciones.estudios.map { (id, s, n) -> async { una { t.estudio(id, s, n) } } }).map { it.await() }
        }.filterNotNull()
        if (fallas.get() > 25) throw ErrorLista("TMDB no contestó bien.")
        l
    }

    /** Los diez de moda que haya en el servidor o, sin TMDB, los mejor valorados. El título dice cuál de los dos es. */
    suspend fun diez(cuenta: Long, tipo: String, todo: Boolean): Pair<String, List<Item>> = withContext(Dispatchers.IO) {
        if (llaveTmdb.isNotEmpty()) try {
            val l = Tmdb(http, llaveTmdb).deModa(tipo == Tipo.SERIE).mapNotNull { t ->
                val q = t.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
                datos.buscar(cuenta, tipo, q, todo).firstOrNull { Tmdb.simple(Tmdb.titulo(it.nombre).first) == Tmdb.simple(t) }
            }.distinctBy { it.ext }.take(10)
            if (l.size >= 5) return@withContext "De moda esta semana" to l
        } catch (e: CancellationException) { throw e } catch (e: Exception) { /* sin internet o sin permiso */ }
        "Mejor valoradas" to datos.valoradas(cuenta, tipo, todo)
    }

    /** Lo que dan ahora y después. Solo en cuentas Xtream que tengan guía. */
    /** Lo que dan en las próximas horas, para la guía completa. */
    suspend fun guiaLarga(i: Item): List<Programa> = withContext(Dispatchers.IO) {
        val c = datos.cuenta(i.cuenta)
        if (c == null || !c.xtream) return@withContext emptyList()
        val a = acceso(c); val ahora = System.currentTimeMillis()
        val l = pedir(Xtream.api(a, "get_short_epg", "stream_id" to i.ext, "limit" to "24")).use { Xtream.guia(Xtream.leer(it.body!!.charStream()), ahora, 40) }
        // Hay servidores que no hacen caso del límite: la tabla del canal trae el día entero.
        if (l.size in 1..4) try { pedir(Xtream.api(a, "get_simple_data_table", "stream_id" to i.ext)).use { Xtream.guia(Xtream.leer(it.body!!.charStream()), ahora, 40) }.takeIf { it.size > l.size } ?: l } catch (e: CancellationException) { throw e } catch (e: Exception) { l } else l
    }

    /** Solo los capítulos, sin buscar datos en TMDB. */
    suspend fun capitulos(i: Item): List<Episodio> = withContext(Dispatchers.IO) {
        val c = datos.cuenta(i.cuenta) ?: return@withContext emptyList()
        if (!c.xtream) datos.episodios(i.cuenta, i.ext)
        else Xtream.episodios(pedir(Xtream.api(acceso(c), "get_series_info", "series_id" to i.ext)).use { Xtream.leer(it.body!!.charStream()) }, i.cuenta, i.ext)
    }

    suspend fun guia(i: Item): List<Programa> = withContext(Dispatchers.IO) {
        val c = datos.cuenta(i.cuenta)
        if (c == null || !c.xtream) return@withContext emptyList()
        val r = pedir(Xtream.api(acceso(c), "get_short_epg", "stream_id" to i.ext, "limit" to "4")).use { Xtream.leer(it.body!!.charStream()) }
        Xtream.guia(r, System.currentTimeMillis())
    }

    private val libres = HashMap<Long, Pair<Long, Boolean>>()
    /** Una vista previa ocupa una pantalla de la cuenta: solo se abre si sobra alguna. */
    suspend fun sobraPantalla(cuenta: Long): Boolean = withContext(Dispatchers.IO) {
        val c = datos.cuenta(cuenta) ?: return@withContext false
        if (!c.xtream) return@withContext true
        val ahora = System.currentTimeMillis()
        // Mientras se pasa de un canal a otro, la pantalla que cuenta el servidor es la nuestra.
        libres[cuenta]?.let { (t, si) -> if (ahora - t < 45_000) { if (si) libres[cuenta] = ahora to true; return@withContext si } }
        val si = try { val (usa, hay) = pantallas(autorizar(acceso(c))); hay == 0 || usa < hay } catch (e: CancellationException) { throw e } catch (e: Exception) { false }
        libres[cuenta] = ahora to si
        si
    }

    private fun aFicha(o: JsonObject?, i: Item): Ficha {
        val fondo = o?.get("backdrop_path")?.let { b ->
            if (b.isJsonArray && b.asJsonArray.size() > 0 && b.asJsonArray[0].isJsonPrimitive) b.asJsonArray[0].asString
            else if (b.isJsonPrimitive) b.asString else null
        }.orEmpty()
        return Ficha(
            sinopsis = o.txt("plot").ifEmpty { o.txt("description") }, genero = o.txt("genre"),
            anio = (o.txt("releasedate") + o.txt("releaseDate") + o.txt("release_date")).take(4),
            nota = o.txt("rating").ifEmpty { i.nota }, reparto = o.txt("cast").ifEmpty { o.txt("actors") }, fondo = fondo,
            trailer = Tmdb.video(o.txt("youtube_trailer").ifEmpty { o.txt("trailer") }), duracion = (o.txt("duration_secs").toIntOrNull() ?: 0) / 60,
            imdb = o.txt("imdb_id").takeIf { it.startsWith("tt") }.orEmpty(),
        )
    }

    /** Comprueba si el servidor contesta ahora mismo. */
    suspend fun estado(c: Cuenta): Estado = withContext(Dispatchers.IO) {
        try {
            val a = acceso(c)
            if (c.xtream) {
                val (usa, hay) = pantallas(autorizar(a))
                Estado(true, if (hay > 0) "Activo · $usa de $hay ${if (hay == 1) "pantalla" else "pantallas"} en uso" else "Activo")
            } else { pedir(a.url.trim().toHttpUrlOrNull()!!).close(); Estado(true, "Activo") }
        } catch (e: CancellationException) { throw e } catch (e: ErrorLista) { Estado(false, e.message!!) }
        catch (e: Exception) { Estado(false, "No responde") }
    }

    private fun pantallas(u: JsonObject) = (u.txt("active_cons").toIntOrNull() ?: 0) to (u.txt("max_connections").toIntOrNull() ?: 0)

    /** Por qué no abrió, en palabras que sirvan para hacer algo. Nunca incluye la dirección ni la cuenta. */
    suspend fun diagnostico(cuenta: Long, vivo: Boolean, codigo: Int?): String = withContext(Dispatchers.IO) {
        val c = datos.cuenta(cuenta) ?: return@withContext "Este servidor ya no está en tu lista."
        val que = if (vivo) "canal" else "video"
        if (c.xtream) try {
            val (usa, hay) = pantallas(autorizar(acceso(c)))
            if (hay in 1..usa) return@withContext "Esta cuenta permite $hay ${if (hay == 1) "pantalla" else "pantallas"} a la vez y el servidor marca $usa en uso. Cierra la app en otro equipo, espera un minuto y reintenta."
        } catch (e: CancellationException) { throw e } catch (e: ErrorLista) { return@withContext e.message!! }
        catch (e: Exception) { return@withContext "El servidor no responde. Puede estar caído." }
        when (codigo) {
            null -> "El servidor funciona, pero este $que no está dando señal. Prueba otro."
            401, 403 -> "El servidor no deja abrir este $que (código $codigo). Puede que tu cuenta no lo incluya."
            404 -> "Este $que ya no está en el servidor (código 404)."
            in 500..599 -> "El servidor falló al abrir este $que (código $codigo). Prueba más tarde."
            else -> "El servidor no quiso abrir este $que (código $codigo)."
        }
    }

    /** El mismo canal en los otros servidores de la persona. */
    suspend fun enOtros(cuenta: Long, nombre: String, todo: Boolean): List<Pair<Cuenta, Item>> = parecidos(cuenta, nombre, todo) { a, b -> a == b }

    /** Canales de un evento en todos los servidores: el mismo nombre o, si no hay, los que lo contienen. */
    suspend fun deEvento(e: Evento, activa: Long, todo: Boolean): List<Pair<Cuenta, Item>> = e.canales.flatMap { n ->
        parecidos(0, n, todo) { a, b -> a == b }.ifEmpty { parecidos(0, n, todo) { a, b -> b in a } }
    }.distinctBy { it.second.id }.sortedByDescending { it.first.id == activa }

    private suspend fun parecidos(cuenta: Long, nombre: String, todo: Boolean, vale: (String, String) -> Boolean): List<Pair<Cuenta, Item>> = withContext(Dispatchers.IO) {
        val clave = M3u.canal(nombre)
        val palabras = nombre.split(Regex("[^\\p{L}\\p{N}]+")).filter { M3u.canal(it).isNotEmpty() && M3u.canal(it) in clave }.sortedByDescending { it.length }
        if (clave.length < 2 || palabras.isEmpty()) return@withContext emptyList()
        // La más larga y la más corta (suele ser el número) reducen mucho la búsqueda en listas enormes.
        datos.canalesParecidos(cuenta, palabras.first(), palabras.last(), todo).filter { vale(M3u.canal(it.nombre), clave) }
            .groupBy { it.cuenta }.mapNotNull { (id, l) -> datos.cuenta(id)?.let { it to l.minBy { i -> i.nombre.length } } }
    }

    /** La API de GitHub da el archivo al momento; la copia "raw" puede tardar 5 minutos y queda de respaldo. */
    private fun grupoAlDia(): String {
        if ("githubusercontent" in BuildConfig.REPO) try {
            val u = "https://api.github.com/repos/baskettv23/Boristream/contents/grupo.txt?ref=main".toHttpUrlOrNull()!!
            return pedir(u, "application/vnd.github.raw+json").use { it.body!!.string() }
        } catch (e: Exception) { /* límite de consultas o corte: se usa la copia */ }
        return archivo("grupo.txt")
    }

    private fun archivo(n: String): String = pedir((BuildConfig.REPO + n).toHttpUrlOrNull()!!).use { it.body!!.string() }

    /**
     * Pone al día los servidores integrados: los abiertos de servidores.json y, con el código, los privados de grupo.txt.
     */
    suspend fun integrar(codigo: String): Integrado = withContext(Dispatchers.IO) {
        val l = Xtream.leer(archivo("servidores.json").reader())?.getAsJsonArray("servidores")?.mapNotNull { it.obj() }?.map { s ->
            Servidor(s.txt("nombre"), s.txt("tipo").ifEmpty { "xtream" }, s.txt("url"), s.txt("region"), s.txt("abierto") == "true")
        }?.filter { it.url.isNotEmpty() } ?: throw ErrorLista("No se pudo leer la lista de servidores.")
        poner("abierto", 1000, l.filter { it.abierto }.map { Privado(it.nombre, it.region, false, Acceso(it.url)) })
        if (codigo.isEmpty()) { poner("grupo", 100, emptyList()); return@withContext Integrado("", null) }
        when (val r = Grupo.leer(grupoAlDia(), codigo)) {
            is Lectura.Bien -> { poner("grupo", 100, r.paquete.servidores); Integrado(Grupo.mensajes(r.paquete), r.paquete) }
            Lectura.Ilegible -> Integrado(null, null)
            else -> { poner("grupo", 100, emptyList()); Integrado("Tu código ya no funciona. Pide uno nuevo y escríbelo en Servidores.", null) }
        }
    }

    private suspend fun poner(tipo: String, desde: Int, l: List<Privado>) {
        val hay = datos.integradas(tipo).associateBy { it.origen }.toMutableMap()
        l.forEachIndexed { n, p ->
            val o = "$tipo:" + p.id.ifEmpty { huella("${p.xtream}|${p.acceso.url}|${p.acceso.usuario}|${p.acceso.clave}") }
            val c = hay.remove(o)
            if (c == null) datos.guardar(Cuenta(nombre = p.nombre, xtream = p.xtream, secreto = sellar(p.acceso), region = p.region, origen = o, orden = desde + n, cats = p.cats))
            else if (c.nombre != p.nombre || c.region != p.region || c.orden != desde + n) datos.retocar(c.id, p.nombre, p.region, desde + n)
            // Misma tarjeta con otra clave o dirección: se conservan favoritos e historial.
            if (c != null && (c.xtream != p.xtream || runCatching { acceso(c) }.getOrNull() != p.acceso)) datos.cambiarAcceso(c.id, sellar(p.acceso), p.xtream)
            if (c != null && c.cats != p.cats) {
                datos.ponerCats(c.id, p.cats)
                // Bajo el mismo turno que la sincronización, para que ninguna pise a la otra.
                val arreglo = Arreglo(p.cats)
                val antes = Arreglo(c.cats)
                turno.withLock {
                    val l2 = datos.todasLasCategorias(c.id)
                    val manual = datos.bloqueos(c.id).associate { (it.tipo to it.cat) to it.bloqueada }
                    datos.cambiarCategorias(l2.map { arreglo.aplicar(it).conMarca(manual) })
                    val forzado = setOf(Deportes.SI, Deportes.NO)
                    for (k in l2) {
                        val d = arreglo.destino(k.tipo, k.cat); val d0 = antes.destino(k.tipo, k.cat)
                        if (d != d0 && (d in forzado || d0 in forzado))
                            datos.itemsDe(c.id, k.tipo, k.cat).chunked(500).forEach { t -> datos.cambiarItems(t.map { it.copy(deporte = Deportes.de(it.tipo, it.nombre, k.nombre, d)) }) }
                    }
                }
            }
        }
        hay.values.forEach { datos.borrarCuenta(it.id) }
    }

    /** Comprueba el código contra el archivo publicado. */
    suspend fun probarCodigo(codigo: String) = withContext(Dispatchers.IO) {
        val t = grupoAlDia()
        when (Grupo.leer(t, codigo)) {
            is Lectura.Bien -> {}
            Lectura.CodigoDelPanel -> throw ErrorLista("Ese código es el del panel. Aquí va el código de una persona.")
            Lectura.CodigoMalo -> throw ErrorLista("Ese código no es correcto.")
            Lectura.Ilegible -> throw ErrorLista(if (t.isBlank()) "Todavía no se han publicado servidores del grupo." else "No se pudo leer. Actualiza Boristream y prueba otra vez.")
        }
        Unit
    }

    /** Categorías de los servidores del panel, para arreglarlas allí. */
    suspend fun exportarCategorias(): String = withContext(Dispatchers.IO) {
        val l = datos.integradas("grupo").sortedBy { it.orden }.map { it to datos.todasLasCategorias(it.id) }.filter { it.second.isNotEmpty() }
        if (l.isEmpty()) throw ErrorLista("Todavía no hay categorías. Entra primero a tus servidores para que carguen.")
        Arreglo.exportar(l)
    }

    /** Texto cifrado con los servidores que añadió la persona, listo para importar en el panel. */
    suspend fun exportar(codigo: String): String = withContext(Dispatchers.Default) {
        val l = datos.cuentas().first().filter { it.origen.isEmpty() }
        if (l.isEmpty()) throw ErrorLista("Primero añade aquí los servidores que quieres compartir.")
        Grupo.cerrar(l.map { Privado(it.nombre, it.region, it.xtream, acceso(it)) }, codigo)
    }

    companion object {
        fun mensaje(e: Throwable): String = when (e) {
            is ErrorLista -> e.message!!
            is java.net.UnknownHostException -> "No se encontró ese servidor. Revisa la dirección y tu internet."
            is java.net.SocketTimeoutException -> "El servidor tardó demasiado en responder."
            is javax.net.ssl.SSLException -> "Falló la conexión segura con el servidor."
            is IOException -> "No se pudo conectar con el servidor."
            else -> "Algo falló (${e.javaClass.simpleName})."
        }
    }
}

object Adultos {
    private val r = Regex("""(?i)(\bxxx\b|\badult(s|os?|as?)?\b|\+\s?18\b|\b18\s?\+|\bporn|\bfor adults\b|\berotic)""")
    fun es(nombre: String) = r.containsMatchIn(nombre)
}

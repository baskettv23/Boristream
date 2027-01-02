package com.boristream.app.datos

import com.boristream.app.BuildConfig
import com.boristream.app.datos.Xtream.obj
import com.boristream.app.datos.Xtream.txt
import com.google.gson.JsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/** Datos y tráilers de themoviedb.org. Solo se usa si el panel mandó una llave. */
class Tmdb(private val http: OkHttpClient, private val llave: String) {
    private fun pedir(ruta: String, vararg q: Pair<String, String>): JsonObject? {
        val u = (BuildConfig.TMDB + ruta).toHttpUrl().newBuilder()
        if (q.none { it.first == "language" }) u.addQueryParameter("language", "es-MX")
        q.forEach { u.addQueryParameter(it.first, it.second) }
        val larga = llave.startsWith("eyJ")
        if (!larga) u.addQueryParameter("api_key", llave)
        val r = Request.Builder().url(u.build()).apply { if (larga) header("Authorization", "Bearer $llave") }.build()
        return http.newCall(r).execute().use { if (it.isSuccessful) Xtream.leer(it.body!!.charStream()) else null }
    }

    private fun JsonObject?.lista(k: String) = this?.get(k)?.takeIf { it.isJsonArray }?.asJsonArray?.mapNotNull { it.obj() }.orEmpty()

    /** Completa lo que el servidor no trajo. [id]: el de TMDB, si el servidor lo dio. */
    fun completar(f: Ficha, nombre: String, serie: Boolean, id: String): Ficha {
        val tipo = if (serie) "tv" else "movie"
        val n = id.takeIf { (it.toLongOrNull() ?: 0L) > 0L } ?: buscar(nombre, tipo) ?: return f
        val o = pedir("$tipo/$n", "append_to_response" to "videos,images,translations,external_ids,watch/providers", "include_video_language" to "es,en", "include_image_language" to "es,en,null") ?: return f
        val video = o.get("videos").obj().lista("results").filter { it.txt("site") == "YouTube" && it.txt("type") in listOf("Trailer", "Teaser") }
            .sortedWith(compareBy({ it.txt("type") != "Trailer" }, { it.txt("iso_639_1") != "es" })).firstOrNull()?.txt("key").orEmpty()
        val logo = o.get("images").obj().lista("logos").filter { it.txt("file_path").endsWith(".png") }.sortedBy { it.txt("iso_639_1") != "es" }.firstOrNull()?.txt("file_path").orEmpty()
        // Muchas no tienen sinopsis de México pero sí de España.
        val sinopsis = o.txt("overview").ifEmpty { o.get("translations").obj().lista("translations").filter { it.txt("iso_639_1") == "es" }.map { it.get("data").obj().txt("overview") }.firstOrNull { it.isNotEmpty() }.orEmpty() }
        // Donde no haya datos del país del equipo (pasa con Puerto Rico) valen los de Estados Unidos.
        val sitios = o.get("watch/providers").obj()?.get("results").obj().let { r -> listOf(java.util.Locale.getDefault().country, "US").firstNotNullOfOrNull { r?.get(it).obj() } }
        val donde = listOf("flatrate", "free", "ads").flatMap { sitios.lista(it) }.map { Donde(it.txt("provider_name"), it.txt("logo_path").let { l -> if (l.isEmpty()) "" else IMAGEN + "w92" + l }) }
            .filter { it.nombre.isNotEmpty() && "Channel" !in it.nombre }.distinctBy { simple(it.nombre).removeSuffix("withads").removeSuffix("standard").take(7) }.take(6)
        val nota = o.txt("vote_average").toFloatOrNull() ?: 0f
        return f.copy(
            sinopsis = sinopsis.ifEmpty { f.sinopsis }, genero = o.lista("genres").take(2).joinToString(", ") { it.txt("name") }.ifEmpty { f.genero },
            anio = (o.txt("release_date") + o.txt("first_air_date")).take(4).ifEmpty { f.anio },
            fondo = o.txt("backdrop_path").let { if (it.isEmpty()) f.fondo else IMAGEN + "w1280" + it }, titulo = if (logo.isEmpty()) "" else IMAGEN + "w500" + logo,
            trailer = video.ifEmpty { f.trailer }, duracion = o.txt("runtime").toIntOrNull()?.takeIf { it > 0 } ?: f.duracion,
            imdb = o.get("external_ids").obj().txt("imdb_id").ifEmpty { o.txt("imdb_id") }.ifEmpty { f.imdb },
            donde = donde, enlaceDonde = sitios.txt("link").takeIf { it.startsWith("https://") }.orEmpty(),
            tmdb = if (nota > 0) "%.1f".format(java.util.Locale.US, nota) else "",
        )
    }

    /** Las formas en que se llama un título de IMDb ("tt0111161"), para encontrarlo en el servidor. */
    fun porImdb(tt: String): Parte? {
        val l = listOf("es-MX", "es-ES").map { i -> pedir("find/$tt", "external_source" to "imdb_id", "language" to i).let { it.lista("movie_results") + it.lista("tv_results") } }
        return partes(l).firstOrNull()
    }

    fun poster(nombre: String, serie: Boolean): String = encontrar(nombre, if (serie) "tv" else "movie")?.txt("poster_path").orEmpty().let { if (it.isEmpty()) "" else IMAGEN + "w342" + it }

    private fun buscar(nombre: String, tipo: String): String? = encontrar(nombre, tipo)?.txt("id")

    private fun encontrar(nombre: String, tipo: String): JsonObject? {
        val (t, anio) = titulo(nombre)
        if (t.length < 2) return null
        val clave = simple(t)
        val l = pedir("search/$tipo", "query" to t, (if (tipo == "tv") "first_air_date_year" to anio else "year" to anio)).lista("results")
        // Mejor sin datos que con los de otra película.
        return l.firstOrNull { o -> listOf("title", "name", "original_title", "original_name").any { simple(o.txt(it)) == clave } }
    }

    private fun partes(l: List<List<JsonObject>>): List<Parte> = l.flatten().groupBy { it.txt("id") }.values.map { v ->
        Parte(v.flatMap { listOf(it.txt("title"), it.txt("original_title"), it.txt("name"), it.txt("original_name")) }.map(::simple).filter { it.isNotEmpty() }.distinct(), v.firstNotNullOfOrNull { it.txt("release_date").ifEmpty { it.txt("first_air_date") }.take(4).toIntOrNull() } ?: 0)
    }.filter { it.claves.isNotEmpty() }

    /** Una saga por su nombre en inglés, con los títulos de Latinoamérica, de España y el original. */
    fun saga(nombre: String): Saga? {
        val clave = simple(nombre).removePrefix("the")
        val id = pedir("search/collection", "query" to nombre, "language" to "en-US").lista("results").firstOrNull { simple(it.txt("name")).removePrefix("the").removeSuffix("collection") == clave }?.txt("id") ?: return null
        val o = pedir("collection/$id") ?: return null
        val es = pedir("collection/$id", "language" to "es-ES")
        val fondo = o.txt("backdrop_path").ifEmpty { o.txt("poster_path") }
        return Saga(Colecciones.limpio(o.txt("name")).ifEmpty { nombre }, if (fondo.isEmpty()) "" else IMAGEN + "w780" + fondo, false, partes(listOf(o.lista("parts"), es.lista("parts"))))
    }

    /** Las películas más vistas de un estudio. */
    fun estudio(id: Int, seña: String, nombre: String): Saga? {
        if (seña !in pedir("company/$id").txt("name").lowercase()) return null
        val paginas = (1..8).map { n -> pedir("discover/movie", "with_companies" to "$id", "sort_by" to "popularity.desc", "page" to "$n").lista("results") }
        val fondo = paginas.flatten().firstNotNullOfOrNull { it.txt("backdrop_path").ifEmpty { null } }
        return Saga(nombre, fondo?.let { IMAGEN + "w780" + it }.orEmpty(), true, partes(paginas))
    }

    /** Código que contesta TMDB: 200 si acepta la llave, 401 si no. */
    fun probar(): Int {
        val larga = llave.startsWith("eyJ")
        val r = Request.Builder().url((BuildConfig.TMDB + "configuration").toHttpUrl().newBuilder().apply { if (!larga) addQueryParameter("api_key", llave) }.build()).apply { if (larga) header("Authorization", "Bearer $llave") }.build()
        return http.newCall(r).execute().use { it.code }
    }

    /** Títulos de moda esta semana. */
    fun deModa(serie: Boolean): List<String> = pedir("trending/${if (serie) "tv" else "movie"}/week").lista("results").map { it.txt("title").ifEmpty { it.txt("name") } }.filter { it.isNotEmpty() }

    companion object {
        private val IMAGEN = if ("themoviedb" in BuildConfig.TMDB) "https://image.tmdb.org/t/p/" else BuildConfig.TMDB + "img/"
        private val basura = Regex("""(?i)\b(4k|uhd|fhd|hd|sd|1080p|720p|2160p|latino|castellano|dual|sub(titulad[ao])?|vose?|cam|web-?dl|hdr|multi)\b""")
        private val idioma = Regex("""(?:\s+[-|]?\s*(?:LAT|CAST|ESP|SPA|ENG|ING|DUAL|SUB))+\s*$""")
        /** "ES - Mi Peli (2018) 4K" → "Mi Peli" y "2018". */
        fun titulo(n: String): Pair<String, String> {
            val anio = Regex("""[(\[ ]((?:19|20)\d\d)[)\] ]*$|[(\[]((?:19|20)\d\d)[)\]]""").find(n)?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }.orEmpty()
            // Lo que va después del año entre paréntesis es idioma o calidad: "Título (2021) LAT".
            val corte = Regex("""^(.*\p{L}.*?)[(\[](?:19|20)\d\d[)\]].*$""").find(n)?.groupValues?.get(1) ?: n
            val t = corte.replace(Regex("""^\s*[A-Z]{2,4}\s*[|:\-]\s*"""), "").replace(Regex("""[\[(].*?[\])]"""), " ").replace(basura, " ").replace(idioma, "")
                .let { if (anio.isEmpty()) it else it.replace(Regex("""\s+$anio\s*$"""), "") }
            return t.replace(Regex("""\s+"""), " ").trim(' ', '-', '|', ':') to anio
        }
        fun simple(t: String) = java.text.Normalizer.normalize(t, java.text.Normalizer.Form.NFD).lowercase().filter { it.isLetterOrDigit() }

        /** Los servidores mandan el id suelto o un enlace de YouTube. */
        fun video(t: String): String = Regex("""(?:v=|youtu\.be/|embed/|shorts/)([\w-]{11})""").find(t)?.groupValues?.get(1) ?: t.trim().takeIf { it.matches(Regex("""[\w-]{11}""")) }.orEmpty()
    }
}

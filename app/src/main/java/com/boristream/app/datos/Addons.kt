package com.boristream.app.datos

import com.boristream.app.datos.Xtream.obj
import com.boristream.app.datos.Xtream.txt
import com.google.gson.JsonObject
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import kotlin.math.abs

/** Addon (los del tipo de Stremio) puesto en el panel. Solo se usan sus listas y sus subtítulos; el video sale de los servidores. */
data class Addon(val id: String, val nombre: String, val url: String, val subs: Boolean, val listas: List<ListaAddon>)
data class ListaAddon(val serie: Boolean, val id: String, val nombre: String)
data class Meta(val id: String, val nombre: String, val anio: Int, val poster: String)
data class Sub(val nombre: String, val url: String)
data class Linea(val desde: Long, val hasta: Long, val texto: String)

object Addons {
    fun metas(o: JsonObject?): List<Meta> = o?.get("metas")?.takeIf { it.isJsonArray }?.asJsonArray?.mapNotNull { it.obj() }?.map { m ->
        Meta(m.txt("id"), m.txt("name"), Regex("""(?:19|20)\d\d""").find(m.txt("releaseInfo").ifEmpty { m.txt("year") }.ifEmpty { m.txt("released") })?.value?.toInt() ?: 0, m.txt("poster").takeIf { it.startsWith("http") }.orEmpty())
    }?.filter { it.nombre.isNotEmpty() }?.distinctBy { it.id }.orEmpty()

    /** Películas o series del servidor por su título, para saber cuáles de una lista se pueden ver. */
    class Indice(l: List<Peli>) {
        private class D(val id: Long, val anio: Int)
        private val m = HashMap<String, ArrayList<D>>()
        init { for (p in l) { val (t, a) = Tmdb.titulo(p.nombre); m.getOrPut(Tmdb.simple(t)) { ArrayList(1) }.add(D(p.id, a.toIntOrNull() ?: 0)) } }
        fun buscar(p: Parte): Long? = p.claves.firstNotNullOfOrNull { k ->
            // Títulos muy cortos solo valen si el año coincide.
            m[k]?.filter { if (it.anio == 0 || p.anio == 0) k.length >= 4 else abs(it.anio - p.anio) <= 1 }?.maxByOrNull { if (it.anio == p.anio) 1 else 0 }?.id
        }
    }

    private val conocidos = mapOf("popular" to "Populares", "top" to "Populares", "new" to "Nuevas", "featured" to "Destacadas", "trending" to "De moda", "latest movies" to "Últimas películas", "latest series" to "Últimas series", "latest shows" to "Últimas series",
        "top 25 movies" to "Top 25 de películas", "top 25 series" to "Top 25 de series", "top 25 anime" to "Top 25 de anime", "coming soon movies" to "Próximas películas", "coming soon series" to "Próximas series", "coming soon anime" to "Próximo anime",
        "trending movies" to "Películas de moda", "trending series" to "Series de moda", "popular movies" to "Películas populares", "popular series" to "Series populares", "top rated" to "Mejor valoradas")
    fun titulo(l: ListaAddon, a: Addon) = "${conocidos[l.nombre.lowercase()] ?: l.nombre} · ${a.nombre}"

    private val espanol = setOf("spa", "es", "esp", "spl", "spn", "es-mx", "es-la", "es-419", "es-es", "lat", "spanish", "español")
    fun subtitulos(o: JsonObject?, addon: String): List<Pair<Boolean, Sub>> = o?.get("subtitles")?.takeIf { it.isJsonArray }?.asJsonArray?.mapNotNull { it.obj() }?.mapNotNull { s ->
        val l = s.txt("lang").lowercase(); val u = s.txt("url")
        val es = l in espanol || l.startsWith("es-") || "español" in l || "spanish" in l
        if (!u.startsWith("http") || !(es || l == "eng" || l == "en" || l == "english")) null else es to Sub(addon, u)
    }.orEmpty()

    /** SRT o VTT, venga en la codificación que venga. */
    fun lineas(b: ByteArray): List<Linea> {
        val t = try { Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(b)).toString() } catch (e: java.nio.charset.CharacterCodingException) { String(b, charset("windows-1252")) }
        val r = ArrayList<Linea>()
        for (bloque in t.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n').split(Regex("""\n[ \t]*\n"""))) {
            val l = bloque.lines(); val n = l.indexOfFirst { "-->" in it }
            if (n < 0) continue
            val (a, z) = tiempo.findAll(l[n]).map { ms(it) }.toList().takeIf { it.size >= 2 } ?: continue
            val x = l.drop(n + 1).joinToString("\n").replace(Regex("""<[^>]*>|\{\\[^}]*\}"""), "").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("\\N", "\n").trim()
            if (z > a && x.isNotEmpty()) r += Linea(a, z, x)
        }
        return r.sortedBy { it.desde }
    }
    private val tiempo = Regex("""(?:(\d+):)?(\d{1,2}):(\d{2})[.,](\d{1,3})""")
    private fun ms(m: MatchResult) = m.groupValues.let { g -> ((g[1].toLongOrNull() ?: 0) * 3600 + g[2].toLong() * 60 + g[3].toLong()) * 1000 + g[4].padEnd(3, '0').toLong() }

    fun en(l: List<Linea>, t: Long): String {
        var a = 0; var z = l.size - 1; var n = -1
        while (a <= z) { val c = (a + z) / 2; if (l[c].desde <= t) { n = c; a = c + 1 } else z = c - 1 }
        // Puede haber dos a la vez.
        return (maxOf(0, n - 2)..n).mapNotNull { k -> l.getOrNull(k)?.takeIf { t < it.hasta }?.texto }.joinToString("\n")
    }
}

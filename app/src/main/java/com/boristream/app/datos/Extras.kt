package com.boristream.app.datos

import com.boristream.app.datos.Xtream.obj
import com.boristream.app.datos.Xtream.txt
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Título que el panel quiere en la portada. */
data class Elegida(val serie: Boolean, val parte: Parte, val poster: String)
/** Colores que se ponen solos entre dos fechas ("12-01"). */
data class Fiesta(val nombre: String, val desde: String, val hasta: String, val tema: List<String>, val saludo: String)

/** Cartel con cuenta regresiva. Los momentos son milisegundos, así cada quien ve su propia hora. */
data class Evento(val id: String, val titulo: String, val detalle: String, val inicio: Long, val fin: Long, val canales: List<String>)
/** Sección del menú creada en el panel; sus categorías llevan este id en [Categoria.seccion]. */
data class Propia(val id: String, val nombre: String, val icono: String)

/** Eventos y secciones que mandó el panel. */
data class Extras(val eventos: List<Evento> = emptyList(), val secciones: List<Propia> = emptyList(),
    val addons: List<Addon> = emptyList(),
    /** Cuándo se usan los pósters de TMDB: "falta", "siempre" o "nunca". */
    val poster: String = "falta",
    /** Pósters corregidos a mano en el panel, por título. */
    val arreglos: Map<String, String> = emptyMap(),
    val portada: List<Elegida> = emptyList(),
    val fiestas: List<Fiesta> = emptyList(),
    /** WhatsApp de quien administra, para pedirle títulos; vacío si no quiere pedidos. */
    val pedidos: String = "") {
    /** La fiesta de ese día ("12-24"); puede empezar en diciembre y acabar en enero. */
    fun fiesta(dia: String): Fiesta? = fiestas.firstOrNull { if (it.desde <= it.hasta) dia in it.desde..it.hasta else dia >= it.desde || dia <= it.hasta }

    fun arreglo(nombre: String): String? = if (arreglos.isEmpty()) null else arreglos[clave(nombre)]

    companion object {
        fun leer(json: String): Extras = try {
            if (json.isEmpty()) Extras() else JsonParser.parseString(json).asJsonObject.let { o ->
                Extras(
                    lista(o, "eventos").mapNotNull { e ->
                        val inicio = e.txt("inicio").toLongOrNull() ?: return@mapNotNull null
                        val fin = e.txt("fin").toLongOrNull() ?: return@mapNotNull null
                        Evento(e.txt("id"), e.txt("titulo").take(60), e.txt("detalle").take(80), inicio, fin, e.txt("canal").split(",").map { it.trim() }.filter { it.isNotEmpty() })
                    }.filter { it.titulo.isNotEmpty() && it.fin > it.inicio }.sortedBy { it.inicio },
                    lista(o, "secciones").map { Propia(it.txt("id"), it.txt("nombre").take(24), it.txt("icono")) }.filter { it.id.isNotEmpty() && it.nombre.isNotEmpty() }.distinctBy { it.id },
                    lista(o, "addons").map { a -> Addon(a.txt("id"), a.txt("nombre").take(40), a.txt("url").trimEnd('/'), a.txt("subs") == "true", lista(a, "cats").map { c -> ListaAddon(c.txt("t") == "series", c.txt("i"), c.txt("n").take(60)) }.filter { it.id.isNotEmpty() }) }
                        .filter { it.url.startsWith("http") && it.nombre.isNotEmpty() }.distinctBy { it.id },
                    o.txt("poster").takeIf { it in listOf("siempre", "nunca") } ?: "falta",
                    lista(o, "arreglos").filter { it.txt("u").startsWith("http") && it.txt("n").isNotEmpty() }.associate { clave(it.txt("n")) to it.txt("u") },
                    lista(o, "portada").map { x -> Elegida(x.txt("t") == "serie", Parte(listOf(x.txt("n"), x.txt("o")).map { Tmdb.simple(Tmdb.titulo(it).first) }.filter { it.isNotEmpty() }.distinct(), x.txt("a").toIntOrNull() ?: 0), x.txt("u")) }.filter { it.parte.claves.isNotEmpty() },
                    lista(o, "fiestas").map { f -> Fiesta(f.txt("n"), f.txt("d"), f.txt("h"), f.get("t")?.takeIf { it.isJsonArray }?.asJsonArray?.mapNotNull { if (it.isJsonPrimitive) it.asString else null }.orEmpty(), f.txt("s")) }
                        .filter { f -> f.desde.length == 5 && f.hasta.length == 5 && f.tema.size == 5 && f.tema.all { it.matches(Regex("#[0-9A-Fa-f]{6}")) } },
                    o.txt("pedidos").filter { it.isDigit() },
                )
            }
        } catch (e: Exception) { Extras() }

        private fun clave(n: String) = Tmdb.titulo(n).let { (t, a) -> Tmdb.simple(t) + a }
        private fun lista(o: JsonObject, k: String) = o.get(k)?.takeIf { it.isJsonArray }?.asJsonArray?.mapNotNull { it.obj() }.orEmpty()

        /** Lo que falta en trozos: días y horas, horas y minutos, o minutos y segundos en la última hora. */
        fun falta(ms: Long): List<Pair<Long, String>> {
            val s = (ms + 999) / 1000
            val d = s / 86_400; val h = s % 86_400 / 3600; val m = s % 3600 / 60
            return when {
                d > 0 -> listOf(d to if (d == 1L) "día" else "días", h to "h")
                h > 0 -> listOf(h to "h", m to "min")
                else -> listOf(m to "min", s % 60 to "s")
            }
        }

        fun dia(cuando: Long, ahora: Long): String {
            val c = Calendar.getInstance().apply { timeInMillis = cuando }
            fun es(mas: Int) = Calendar.getInstance().apply { timeInMillis = ahora; add(Calendar.DAY_OF_YEAR, mas) }.let { it.get(Calendar.YEAR) == c.get(Calendar.YEAR) && it.get(Calendar.DAY_OF_YEAR) == c.get(Calendar.DAY_OF_YEAR) }
            return if (es(0)) "Hoy" else if (es(1)) "Mañana" else SimpleDateFormat("EEEE d 'de' MMMM", Locale("es")).format(Date(cuando)).replaceFirstChar { it.uppercase() }
        }
    }
}

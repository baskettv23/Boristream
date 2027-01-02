package com.boristream.app.datos

import com.boristream.app.datos.Xtream.obj
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser

/**
 * Categorías arregladas en el panel. Por tipo ("vivo", "peli", "serie"):
 * a = las que van arriba, en orden; x = las escondidas; n = nombres nuevos por id;
 * s = a dónde se mueven: "d" a Deportes, "n" nunca a Deportes, o el id de una sección propia.
 */
class Arreglo(json: String) {
    private class Tipo(val arriba: Map<String, Int>, val fuera: Set<String>, val nombres: Map<String, String>, val destinos: Map<String, String>)

    private val tipos: Map<String, Tipo> = try {
        if (json.isEmpty()) emptyMap() else JsonParser.parseString(json).asJsonObject.entrySet().associate { (t, v) ->
            fun lista(k: String) = v.obj()?.get(k)?.takeIf { it.isJsonArray }?.asJsonArray?.mapNotNull { if (it.isJsonPrimitive) it.asString else null }.orEmpty()
            t to Tipo(
                lista("a").withIndex().associate { it.value to it.index }, lista("x").toSet(),
                textos(v.obj(), "n"), textos(v.obj(), "s"),
            )
        }
    } catch (e: Exception) { emptyMap() }

    fun destino(tipo: String, cat: String): String = tipos[tipo]?.destinos?.get(cat).orEmpty()

    fun aplicar(c: Categoria): Categoria = tipos[c.tipo].let { t ->
        c.copy(oculta = t != null && c.cat in t.fuera, alias = t?.nombres?.get(c.cat).orEmpty(), lugar = t?.arriba?.get(c.cat) ?: 1_000_000,
            deporte = Deportes.categoria(c.tipo, c.nombre, destino(c.tipo, c.cat)), seccion = destino(c.tipo, c.cat).takeIf { it != Deportes.SI && it != Deportes.NO }.orEmpty(),
            nino = Ninos.es(c.nombre) || Ninos.es(t?.nombres?.get(c.cat).orEmpty()))
    }

    companion object {
        private fun textos(o: JsonObject?, k: String) = o?.get(k).obj()?.entrySet()?.mapNotNull { (c, x) -> if (x.isJsonPrimitive) c to x.asString.trim().take(60) else null }?.toMap().orEmpty()

        /** Texto que se pega en el panel: solo ids y nombres de categorías, nada de direcciones ni cuentas. */
        fun exportar(l: List<Pair<Cuenta, List<Categoria>>>): String = JsonObject().apply {
            addProperty("boristream", "categorias")
            add("servidores", JsonArray().also { s ->
                l.forEach { (c, cats) ->
                    s.add(JsonObject().apply {
                        addProperty("id", c.origen.substringAfter(':')); addProperty("nombre", c.nombre)
                        cats.groupBy { it.tipo }.forEach { (t, g) -> add(t, JsonArray().also { a -> g.sortedBy { it.orden }.forEach { x -> a.add(JsonArray().apply { add(x.cat); add(x.nombre) }) } }) }
                    })
                }
            })
        }.toString()
    }
}

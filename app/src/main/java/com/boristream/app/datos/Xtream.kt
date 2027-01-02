package com.boristream.app.datos

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okio.ByteString.Companion.decodeBase64
import java.io.Reader

class ErrorLista(mensaje: String) : Exception(mensaje)

/** Dirección y credenciales de una cuenta, ya descifradas. */
data class Acceso(val url: String, val usuario: String = "", val clave: String = "")

object Xtream {
    /** Acepta "servidor.com:8080", "http://servidor.com/" o un enlace completo de player_api/get.php. */
    fun base(texto: String): HttpUrl? {
        val t = texto.trim()
        if (t.isEmpty()) return null
        val u = (if ("://" in t) t else "http://$t").toHttpUrlOrNull() ?: return null
        val b = u.newBuilder().query(null).fragment(null)
        if (u.pathSegments.last().endsWith(".php")) b.removePathSegment(u.pathSize - 1)
        return b.build()
    }

    private fun raiz(a: Acceso) = (base(a.url) ?: throw ErrorLista("La dirección del servidor no es válida."))
        .newBuilder().also { b -> if (b.build().pathSegments.last().isEmpty()) b.removePathSegment(b.build().pathSize - 1) }

    fun api(a: Acceso, accion: String? = null, vararg extra: Pair<String, String>): HttpUrl =
        raiz(a).addPathSegment("player_api.php")
            .addQueryParameter("username", a.usuario).addQueryParameter("password", a.clave)
            .apply { accion?.let { addQueryParameter("action", it) }; extra.forEach { addQueryParameter(it.first, it.second) } }
            .build()

    fun video(a: Acceso, carpeta: String, id: String, formato: String): String =
        raiz(a).addPathSegment(carpeta).addPathSegment(a.usuario).addPathSegment(a.clave)
            .addPathSegment("$id.$formato").build().toString()

    /** Recorre un arreglo JSON sin cargarlo completo en memoria. */
    inline fun recorrer(r: Reader, cada: (Map<String, String>) -> Unit) {
        val j = JsonReader(r).apply { isLenient = true }
        when (j.peek()) {
            JsonToken.BEGIN_ARRAY -> {
                j.beginArray()
                while (j.hasNext()) if (j.peek() == JsonToken.BEGIN_OBJECT) cada(objeto(j)) else j.skipValue()
            }
            JsonToken.BEGIN_OBJECT -> {
                // Algunos paneles mandan {"1":{...},"2":{...}} o {} cuando no hay nada.
                j.beginObject()
                while (j.hasNext()) { j.nextName(); if (j.peek() == JsonToken.BEGIN_OBJECT) cada(objeto(j)) else j.skipValue() }
            }
            else -> throw ErrorLista("El servidor respondió algo que no es una lista.")
        }
    }

    fun objeto(j: JsonReader): Map<String, String> {
        val m = HashMap<String, String>()
        j.beginObject()
        while (j.hasNext()) {
            val n = j.nextName()
            when (j.peek()) {
                JsonToken.STRING, JsonToken.NUMBER -> m[n] = j.nextString()
                JsonToken.BOOLEAN -> m[n] = j.nextBoolean().toString()
                else -> j.skipValue()
            }
        }
        j.endObject()
        return m
    }

    fun JsonElement?.obj(): JsonObject? = if (this != null && isJsonObject) asJsonObject else null
    fun JsonObject?.txt(k: String): String =
        this?.get(k)?.let { if (it.isJsonPrimitive) it.asString else null }.orEmpty()

    fun leer(r: Reader): JsonObject? = try { JsonParser.parseReader(r).obj() } catch (e: Exception) { null }

    /** Guía corta: los títulos vienen en base64. Solo lo de ahora y lo que sigue. */
    fun guia(o: JsonObject?, ahora: Long, cuantos: Int = 2): List<Programa> = o?.get("epg_listings")?.takeIf { it.isJsonArray }?.asJsonArray?.mapNotNull { e ->
        val p = e.obj()
        val inicio = p.txt("start_timestamp").toLongOrNull()?.times(1000); val fin = p.txt("stop_timestamp").ifEmpty { p.txt("end_timestamp") }.toLongOrNull()?.times(1000)
        val t = p.txt("title").let { x -> x.decodeBase64()?.utf8()?.takeIf { '\uFFFD' !in it } ?: x }.trim()
        if (inicio == null || fin == null || fin <= ahora || fin <= inicio || t.isEmpty()) null else Programa(t, inicio, fin)
    }?.distinctBy { it.inicio }?.sortedBy { it.inicio }?.take(cuantos).orEmpty()

    /** "episodes" puede venir como objeto por temporada o como arreglo de arreglos. */
    fun episodios(info: JsonObject?, cuenta: Long, serie: String): List<Episodio> {
        val e = info?.get("episodes") ?: return emptyList()
        val grupos: List<Pair<Int?, JsonElement>> = when {
            e.isJsonObject -> e.asJsonObject.entrySet().map { it.key.toIntOrNull() to it.value }
            e.isJsonArray -> e.asJsonArray.map { null to it }
            else -> emptyList()
        }
        return grupos.flatMap { (t, g) ->
            val lista = if (g.isJsonArray) g.asJsonArray.toList() else listOf(g)
            lista.mapIndexedNotNull { i, x ->
                val o = x.obj() ?: return@mapIndexedNotNull null
                val id = o.txt("id").ifEmpty { return@mapIndexedNotNull null }
                val n = o.txt("episode_num").toIntOrNull() ?: (i + 1)
                Episodio(
                    cuenta = cuenta, serie = serie, ext = id,
                    temporada = t ?: o.txt("season").toIntOrNull() ?: 1, numero = n,
                    nombre = o.txt("title").ifEmpty { "Episodio $n" },
                    formato = o.txt("container_extension").ifEmpty { "mp4" },
                )
            }
        }.sortedWith(compareBy({ it.temporada }, { it.numero }))
    }
}

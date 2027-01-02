package com.boristream.app.datos

import com.boristream.app.datos.Xtream.obj
import com.boristream.app.datos.Xtream.txt
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser

/** Quien ve la app en este equipo. El principal tiene el id vacío y no se puede borrar. */
data class Perfil(val id: String, val nombre: String, val color: Int = 0, val icono: Int = 0, val ninos: Boolean = false)

object Perfiles {
    fun leer(t: String): List<Perfil> = try {
        JsonParser.parseString(t).asJsonArray.mapNotNull { it.obj() }.map { Perfil(it.txt("id"), it.txt("nombre").take(20), it.txt("color").toIntOrNull() ?: 0, it.txt("icono").toIntOrNull() ?: 0, it.txt("ninos") == "true") }.distinctBy { it.id }
    } catch (e: Exception) { emptyList() }.let { l -> if (l.none { it.id.isEmpty() }) listOf(Perfil("", "")) + l else l }

    fun guardar(l: List<Perfil>) = JsonArray().also { a -> l.forEach { p -> a.add(JsonObject().apply { addProperty("id", p.id); addProperty("nombre", p.nombre); addProperty("color", p.color); addProperty("icono", p.icono); addProperty("ninos", p.ninos) }) } }.toString()
}

object Ninos {
    private val r = Regex("""(?i)(?<!\p{L})(kids?|niñ[oa]s?|ninos|infantil(es)?|children|cartoons?|caricaturas?|dibujos|animad[oa]s?|animaci[oó]n|animation|disney|nick(elodeon)?|junior|jr|family|familia(r|res)?|preescolar|toons?|baby|beb[eé]s?)(?!\p{L})""", RegexOption.IGNORE_CASE)
    fun es(nombre: String) = r.containsMatchIn(nombre) && !Adultos.es(nombre)
}

/** Recuerda hasta qué capítulo llegaba cada serie, para avisar cuando sale otro. */
object Novedades {
    /** [antes] y lo devuelto: "temporada.número|aviso". El aviso, como "T2 E5", dura hasta que se abre la serie. */
    fun revisar(antes: String?, eps: List<Episodio>): String? {
        val u = eps.maxWithOrNull(compareBy({ it.temporada }, { it.numero })) ?: return antes
        val ahora = "${u.temporada}.${u.numero}"
        if (antes == null) return "$ahora|"
        val (t, n) = antes.substringBefore('|').split('.').map { it.toIntOrNull() ?: 0 }.let { it[0] to (it.getOrNull(1) ?: 0) }
        return if (u.temporada > t || (u.temporada == t && u.numero > n)) "$ahora|T${u.temporada} E${u.numero}" else antes
    }
    fun aviso(s: String?) = s?.substringAfter('|', "").orEmpty()
    fun visto(s: String) = s.substringBefore('|') + "|"
}

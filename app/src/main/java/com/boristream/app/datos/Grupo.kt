package com.boristream.app.datos

import com.boristream.app.datos.Xtream.obj
import com.boristream.app.datos.Xtream.txt
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.toByteString
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class Privado(val nombre: String, val region: String, val xtream: Boolean, val acceso: Acceso, val id: String = "", val cats: String = "")
/** Lo que recibe una persona con su código. Las fechas son "2027-01-31" y ese día todavía cuenta. */
data class Paquete(
    val servidores: List<Privado>, val aviso: String = "", val nombre: String = "", val vence: String = "",
    val pausa: Boolean = false, val tema: List<String> = emptyList(), val minima: Int = 0,
    /** Eventos y secciones propias, en JSON: ver [Extras]. */
    val extras: String = "",
    val tmdb: String = "",
)

sealed interface Lectura {
    data class Bien(val paquete: Paquete) : Lectura
    /** El archivo está bien, pero ese código no abre nada. */
    data object CodigoMalo : Lectura
    data object CodigoDelPanel : Lectura
    /** Archivo vacío, a medias o de una versión más nueva: no se toca nada. */
    data object Ilegible : Lectura
}

/**
 * Servidores privados del grupo. Se publican cifrados en grupo.txt: el repo es público,
 * pero sin un código (60 bits al azar) el archivo no se puede leer.
 *
 * Formato 3: {"v":3,"sal":…,"admin":{"id":…,"d":…},"personas":{id: d}}. De cada código sale una llave
 * (PBKDF2); el id es una huella de esa llave y d = iv + AES-GCM. Cada persona solo puede abrir lo suyo.
 */
object Grupo {
    private const val LETRAS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private const val VUELTAS = 100_000

    fun codigo(): String = SecureRandom().let { r -> (1..12).map { LETRAS[r.nextInt(LETRAS.length)] } }.chunked(4).joinToString("-") { it.joinToString("") }
    fun limpio(c: String) = c.uppercase().filter { it in LETRAS }

    private fun llave(codigo: String, sal: ByteArray): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(PBEKeySpec(limpio(codigo).toCharArray(), sal, VUELTAS, 256)).encoded

    private fun cifra(modo: Int, llave: ByteArray, iv: ByteArray): Cipher =
        Cipher.getInstance("AES/GCM/NoPadding").apply { init(modo, SecretKeySpec(llave, "AES"), GCMParameterSpec(128, iv)) }

    fun cerrar(l: List<Privado>, codigo: String): String {
        val j = JsonArray()
        l.forEach { p -> j.add(JsonObject().apply {
            addProperty("nombre", p.nombre); addProperty("region", p.region); addProperty("xtream", p.xtream)
            addProperty("url", p.acceso.url); addProperty("usuario", p.acceso.usuario); addProperty("clave", p.acceso.clave)
        }) }
        val sal = ByteArray(16); val iv = ByteArray(12)
        SecureRandom().apply { nextBytes(sal); nextBytes(iv) }
        return (sal + iv + cifra(Cipher.ENCRYPT_MODE, llave(codigo, sal), iv).doFinal(j.toString().toByteArray())).toByteString().base64()
    }

    fun leer(texto: String, codigo: String): Lectura {
        val t = texto.trim()
        return if (t.startsWith("{")) porPersona(t, codigo) else simple(t, codigo)
    }

    private fun porPersona(t: String, codigo: String): Lectura = try {
        val o = JsonParser.parseString(t).asJsonObject
        if (o.txt("v") != "3") Lectura.Ilegible else {
            val k = llave(codigo, o.txt("sal").decodeBase64()!!.toByteArray())
            val id = (k + "id".toByteArray()).toByteString().sha256().hex().take(16)
            val d = o.getAsJsonObject("personas").txt(id)
            when {
                d.isNotEmpty() -> d.decodeBase64()!!.toByteArray().let { b -> Lectura.Bien(paquete(cifra(Cipher.DECRYPT_MODE, k, b.copyOf(12)).doFinal(b, 12, b.size - 12))) }
                o.get("admin").obj().txt("id") == id -> Lectura.CodigoDelPanel
                else -> Lectura.CodigoMalo
            }
        }
    } catch (e: Exception) { Lectura.Ilegible }

    /** Formato anterior: un solo bloque con sal + iv + datos. */
    private fun simple(t: String, codigo: String): Lectura {
        val b = t.decodeBase64()?.toByteArray()?.takeIf { it.size > 44 } ?: return Lectura.Ilegible
        val claro = try { cifra(Cipher.DECRYPT_MODE, llave(codigo, b.copyOf(16)), b.copyOfRange(16, 28)).doFinal(b, 28, b.size - 28) }
        catch (e: Exception) { return Lectura.CodigoMalo }
        return try { Lectura.Bien(paquete(claro)) } catch (e: Exception) { Lectura.Ilegible }
    }

    private fun paquete(claro: ByteArray): Paquete {
        val j = JsonParser.parseString(String(claro))
        val o = j.obj()
        val l = if (j.isJsonArray) j.asJsonArray else o!!.getAsJsonArray("servidores")
        val hoy = hoy()
        val vence = o.txt("vence")
        val pausa = o.txt("pausa") == "true"
        val cerrado = pausa || vencio(vence, hoy)
        return Paquete(
            if (cerrado) emptyList() else l.mapNotNull { it.obj() }.filter { it.txt("activo") != "false" && it.txt("url").isNotEmpty() && !vencio(it.txt("vence"), hoy) }.map {
                Privado(it.txt("nombre"), it.txt("region"), it.txt("xtream") == "true", Acceso(it.txt("url"), it.txt("usuario"), it.txt("clave")), it.txt("id"), it.get("cats").obj()?.toString().orEmpty())
            },
            o.txt("aviso").take(420), o.txt("nombre").take(40), vence, pausa,
            o?.get("tema")?.takeIf { it.isJsonArray }?.asJsonArray?.mapNotNull { if (it.isJsonPrimitive) it.asString else null }
                ?.takeIf { l2 -> l2.size == 5 && l2.all { it.matches(Regex("#[0-9A-Fa-f]{6}")) } }.orEmpty(),
            o.txt("minima").toIntOrNull() ?: 0,
            if (cerrado || o == null) "" else JsonObject().apply { for (k in listOf("eventos", "secciones", "addons", "poster", "arreglos", "portada", "fiestas", "pedidos")) o.get(k)?.let { add(k, it) } }.toString(),
            if (cerrado) "" else o.txt("tmdb"),
        )
    }

    fun hoy(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    fun vencio(fecha: String, hoy: String = hoy()) = fecha.isNotEmpty() && fecha < hoy

    /** Días que faltan; null si no hay fecha o no se entiende. */
    fun faltan(fecha: String, hoy: String = hoy()): Int? = try {
        val f = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        if (fecha.isEmpty()) null else ((f.parse(fecha)!!.time - f.parse(hoy)!!.time) / 86_400_000).toInt()
    } catch (e: Exception) { null }

    /** Lo que se le dice a la persona arriba en la app. */
    fun mensajes(p: Paquete, hoy: String = hoy()): String = listOfNotNull(
        when {
            p.pausa -> "Tu acceso está en pausa. Habla con quien te dio el código."
            vencio(p.vence, hoy) -> "Tu acceso venció. Habla con quien te dio el código."
            else -> when (val d = faltan(p.vence, hoy)) { 0 -> "Tu acceso vence hoy."; 1 -> "Tu acceso vence mañana."; in 2..5 -> "Tu acceso vence en $d días."; else -> null }
        },
        p.aviso.ifEmpty { null },
    ).joinToString("\n")
}

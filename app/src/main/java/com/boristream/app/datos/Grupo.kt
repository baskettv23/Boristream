package com.boristream.app.datos

import com.boristream.app.datos.Xtream.obj
import com.boristream.app.datos.Xtream.txt
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.toByteString
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class Privado(val nombre: String, val region: String, val xtream: Boolean, val acceso: Acceso, val id: String = "")
data class Paquete(val servidores: List<Privado>, val aviso: String = "")

/**
 * Servidores privados del grupo. Se publican cifrados en grupo.txt: el repo es público,
 * pero sin el código (60 bits al azar) el archivo no se puede leer.
 */
object Grupo {
    private const val LETRAS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private const val VUELTAS = 100_000

    fun codigo(): String = SecureRandom().let { r -> (1..12).map { LETRAS[r.nextInt(LETRAS.length)] } }.chunked(4).joinToString("-") { it.joinToString("") }
    fun limpio(c: String) = c.uppercase().filter { it in LETRAS }

    private fun cifra(modo: Int, codigo: String, sal: ByteArray, iv: ByteArray): Cipher {
        val k = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(PBEKeySpec(limpio(codigo).toCharArray(), sal, VUELTAS, 256)).encoded
        return Cipher.getInstance("AES/GCM/NoPadding").apply { init(modo, SecretKeySpec(k, "AES"), GCMParameterSpec(128, iv)) }
    }

    fun cerrar(l: List<Privado>, codigo: String): String {
        val j = JsonArray()
        l.forEach { p -> j.add(JsonObject().apply {
            addProperty("nombre", p.nombre); addProperty("region", p.region); addProperty("xtream", p.xtream)
            addProperty("url", p.acceso.url); addProperty("usuario", p.acceso.usuario); addProperty("clave", p.acceso.clave)
        }) }
        val sal = ByteArray(16); val iv = ByteArray(12)
        SecureRandom().apply { nextBytes(sal); nextBytes(iv) }
        return (sal + iv + cifra(Cipher.ENCRYPT_MODE, codigo, sal, iv).doFinal(j.toString().toByteArray())).toByteString().base64()
    }

    /** Devuelve null si el código no abre el archivo. */
    fun abrir(texto: String, codigo: String): Paquete? = try {
        val b = texto.trim().decodeBase64()!!.toByteArray()
        val claro = cifra(Cipher.DECRYPT_MODE, codigo, b.copyOf(16), b.copyOfRange(16, 28)).doFinal(b, 28, b.size - 28)
        // Lista simple (exportada por la app) u objeto con aviso y servidores apagados (panel web).
        val j = JsonParser.parseString(String(claro))
        val l = if (j.isJsonArray) j.asJsonArray else j.asJsonObject.getAsJsonArray("servidores")
        Paquete(l.mapNotNull { it.obj() }.filter { it.txt("activo") != "false" && it.txt("url").isNotEmpty() }.map {
            Privado(it.txt("nombre"), it.txt("region"), it.txt("xtream") == "true", Acceso(it.txt("url"), it.txt("usuario"), it.txt("clave")), it.txt("id"))
        }, j.obj().txt("aviso").take(200))
    } catch (e: Exception) { null }
}

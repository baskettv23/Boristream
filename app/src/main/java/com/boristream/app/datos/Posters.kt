package com.boristream.app.datos

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** Pósters de TMDB para lo que el servidor trae sin imagen. Lo encontrado se guarda; lo que no aparece se vuelve a buscar otro día. */
class Posters(private val http: OkHttpClient, private val archivo: File, private val llave: () -> String) {
    private val turnos = Semaphore(4)
    private val nada = ConcurrentHashMap.newKeySet<String>()
    private val hechos: ConcurrentHashMap<String, String> by lazy {
        ConcurrentHashMap<String, String>().also { m -> runCatching { if (archivo.exists()) JsonParser.parseString(archivo.readText()).asJsonObject.entrySet().forEach { (k, v) -> m[k] = v.asString } } }
    }
    @Volatile private var sinGuardar = 0

    private fun clave(nombre: String, serie: Boolean) = Tmdb.titulo(nombre).let { (t, a) -> "${if (serie) "s" else "p"}|${Tmdb.simple(t)}|$a" }

    suspend fun de(nombre: String, serie: Boolean): String = withContext(Dispatchers.IO) {
        val k = clave(nombre, serie)
        hechos[k]?.let { return@withContext it }
        val ll = llave()
        if (ll.isEmpty() || k in nada) return@withContext ""
        turnos.acquire()
        try {
            val u = Tmdb(http, ll).poster(nombre, serie)
            if (u.isEmpty()) nada += k else { hechos[k] = u; if (++sinGuardar >= 10) guardar() }
            u
        } catch (e: CancellationException) { throw e } catch (e: Exception) { "" } finally { turnos.release() }
    }

    @Synchronized fun guardar() {
        if (sinGuardar == 0) return
        sinGuardar = 0
        runCatching { archivo.writeText(JsonObject().apply { hechos.entries.take(20_000).forEach { addProperty(it.key, it.value) } }.toString()) }
    }
}

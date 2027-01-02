package com.boristream.app.sistema

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.flow.MutableStateFlow
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

class Ajustes(c: Context) {
    private val p = c.getSharedPreferences("ajustes", Context.MODE_PRIVATE)

    val activa = MutableStateFlow(p.getLong("activa", 0))
    val hayPin = MutableStateFlow(p.contains("pin"))
    val formatoVivo = MutableStateFlow(p.getString("vivo", "ts")!!)
    val primeroVlc = MutableStateFlow(p.getBoolean("vlc", false))

    val perfiles = MutableStateFlow(com.boristream.app.datos.Perfiles.leer(p.getString("perfiles", "")!!))
    fun ponerPerfiles(l: List<com.boristream.app.datos.Perfil>) { perfiles.value = l; p.edit().putString("perfiles", com.boristream.app.datos.Perfiles.guardar(l)).apply() }

    /** Cuándo se buscaron capítulos nuevos por última vez. */
    fun capitulos(perfil: String) = p.getLong("capitulos$perfil", 0)
    fun ponerCapitulos(perfil: String) = p.edit().putLong("capitulos$perfil", System.currentTimeMillis()).apply()

    val sincAuto = MutableStateFlow(p.getBoolean("sincauto", true))
    fun ponerSincAuto(si: Boolean) { sincAuto.value = si; p.edit().putBoolean("sincauto", si).apply() }

    /** Si un canal no abre, se busca el mismo en otro servidor sin preguntar. */
    val relevo = MutableStateFlow(p.getBoolean("relevo", true))
    fun ponerRelevo(si: Boolean) { relevo.value = si; p.edit().putBoolean("relevo", si).apply() }

    val aviso = MutableStateFlow(p.getString("aviso", "")!!)
    fun ponerAviso(t: String) { aviso.value = t; p.edit().putString("aviso", t).apply() }

    /** Nombre y vencimiento que puso el panel para este código. */
    val persona = MutableStateFlow(p.getString("persona", "")!!)
    val vence = MutableStateFlow(p.getString("vence", "")!!)
    val tema = MutableStateFlow(p.getString("tema", "")!!.split(",").filter { it.isNotEmpty() })
    /** Versión mínima que pide el panel; 0 si no pide ninguna. */
    val minima = MutableStateFlow(p.getInt("minima", 0))
    fun ponerMinima(n: Int) { minima.value = n; p.edit().putInt("minima", n).apply() }

    /** Eventos y secciones propias del panel. */
    val extras = MutableStateFlow(com.boristream.app.datos.Extras.leer(p.getString("extras", "")!!.let { t -> if (t.isEmpty() || t.startsWith("{")) t else try { com.boristream.app.datos.Cifrado.abrir(t).orEmpty() } catch (e: Exception) { "" } }))
    fun ponerExtras(t: String) { extras.value = com.boristream.app.datos.Extras.leer(t); p.edit().putString("extras", if (t.isEmpty()) "" else com.boristream.app.datos.Cifrado.cifrar(t)).apply() } // el enlace de un addon puede llevar una clave

    fun ponerPersona(nombre: String, fecha: String, colores: List<String>) {
        persona.value = nombre; vence.value = fecha; tema.value = colores
        p.edit().putString("persona", nombre).putString("vence", fecha).putString("tema", colores.joinToString(",")).apply()
    }

    fun fiestaDeHoy() = extras.value.fiesta(java.text.SimpleDateFormat("MM-dd", java.util.Locale.US).format(java.util.Date()))
    fun temaDeHoy(): List<String> = fiestaDeHoy()?.tema ?: tema.value

    /** Código de la persona, cifrado. */
    var codigo: String
        get() = try { p.getString("codigo", null)?.let { com.boristream.app.datos.Cifrado.abrir(it) }.orEmpty() } catch (e: Exception) { "" }
        set(v) { p.edit().apply { if (v.isEmpty()) remove("codigo") else putString("codigo", com.boristream.app.datos.Cifrado.cifrar(v)) }.apply() }

    /** Llave de TMDB del panel, cifrada. */
    var tmdb: String
        get() = try { p.getString("tmdb", null)?.let { com.boristream.app.datos.Cifrado.abrir(it) }.orEmpty() } catch (e: Exception) { "" }
        set(v) { p.edit().apply { if (v.isEmpty()) remove("tmdb") else putString("tmdb", com.boristream.app.datos.Cifrado.cifrar(v)) }.apply() }

    /** Vistas previas de canales y tráilers: 0 apagadas, 1 sin sonido, 2 con sonido. */
    val previas = MutableStateFlow(p.getInt("previas", 1))
    fun ponerPrevias(n: Int) { previas.value = n; p.edit().putInt("previas", n).apply() }

    /** Qué se mueve en los pósters: 0 un pedazo de la película con el reproductor de la app, 1 el tráiler de YouTube. */
    val posters = MutableStateFlow(p.getInt("posters", 0))
    fun ponerPosters(n: Int) { posters.value = n; p.edit().putInt("posters", n).apply() }

    fun activar(id: Long) { activa.value = id; p.edit().putLong("activa", id).apply() }
    fun ponerFormato(f: String) { formatoVivo.value = f; p.edit().putString("vivo", f).apply() }
    fun ponerVlc(si: Boolean) { primeroVlc.value = si; p.edit().putBoolean("vlc", si).apply() }

    fun crearPin(pin: String) {
        val sal = ByteArray(16).also { SecureRandom().nextBytes(it) }
        p.edit().putString("pin", b64(sal) + ":" + b64(resumen(pin, sal))).putInt("fallos", 0).apply()
        hayPin.value = true
    }

    fun quitarPin() { p.edit().remove("pin").apply(); hayPin.value = false }

    /** Segundos de espera tras muchos intentos fallidos; 0 si se puede intentar. */
    fun espera(): Long = ((p.getLong("espera", 0) - System.currentTimeMillis()) / 1000).coerceIn(0, 60)

    fun probar(pin: String): Boolean {
        if (espera() > 0) return false
        val (s, h) = (p.getString("pin", null) ?: return true).split(":").map { Base64.decode(it, Base64.NO_WRAP) }
        val ok = MessageDigest.isEqual(h, resumen(pin, s))
        val fallos = if (ok) 0 else p.getInt("fallos", 0) + 1
        p.edit().putInt("fallos", if (fallos >= 5) 0 else fallos)
            .putLong("espera", if (fallos >= 5) System.currentTimeMillis() + 60_000 else 0).apply()
        return ok
    }

    private fun resumen(pin: String, sal: ByteArray) = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1")
        .generateSecret(PBEKeySpec(pin.toCharArray(), sal, 20_000, 256)).encoded

    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
}

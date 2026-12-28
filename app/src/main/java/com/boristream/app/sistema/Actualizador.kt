package com.boristream.app.sistema

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.boristream.app.BuildConfig
import com.boristream.app.datos.ErrorLista
import com.boristream.app.datos.Xtream
import com.boristream.app.datos.Xtream.obj
import com.boristream.app.datos.Xtream.txt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.MessageDigest

data class Version(val numero: Int, val nombre: String, val notas: String, val url: String, val bytes: Long, val sha256: String)

/** Busca, descarga y comprueba la APK publicada en GitHub Releases. La instalación siempre la confirma Android. */
class Actualizador(private val c: Context, private val http: OkHttpClient) {

    /** Devuelve la versión nueva, o null si ya está al día. */
    suspend fun buscar(): Version? = withContext(Dispatchers.IO) {
        val r = Request.Builder().url("https://api.github.com/repos/baskettv23/Boristream/releases/latest")
            .header("Accept", "application/vnd.github+json").build()
        http.newCall(r).execute().use { resp ->
            if (resp.code == 404) return@withContext null
            if (!resp.isSuccessful) throw ErrorLista("GitHub respondió con el error ${resp.code}. Prueba más tarde.")
            val o = Xtream.leer(resp.body!!.charStream()) ?: throw ErrorLista("No se pudo leer la respuesta de GitHub.")
            val n = numero(o.txt("tag_name"))
            if (n <= BuildConfig.VERSION_CODE) return@withContext null
            val apk = o.getAsJsonArray("assets")?.mapNotNull { it.obj() }?.firstOrNull { it.txt("name").endsWith(".apk") }
                ?: throw ErrorLista("La versión nueva todavía no tiene la APK lista.")
            Version(n, o.txt("tag_name").removePrefix("v"), o.txt("body"), apk.txt("browser_download_url"),
                apk.txt("size").toLongOrNull() ?: 0, apk.txt("digest").removePrefix("sha256:"))
        }
    }

    suspend fun descargar(v: Version, avance: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        if (v.sha256.length != 64) throw ErrorLista("GitHub no dio la huella de la APK; no se puede comprobar.")
        val dir = File(c.cacheDir, "actualizacion").apply { deleteRecursively(); mkdirs() }
        val f = File(dir, "Boristream.apk")
        val h = MessageDigest.getInstance("SHA-256")
        http.newCall(Request.Builder().url(v.url).build()).execute().use { r ->
            if (!r.isSuccessful) throw ErrorLista("No se pudo descargar (error ${r.code}).")
            r.body!!.byteStream().use { e ->
                f.outputStream().use { s ->
                    val b = ByteArray(64 * 1024); var t = 0L
                    while (true) {
                        ensureActive()
                        val n = e.read(b); if (n < 0) break
                        s.write(b, 0, n); h.update(b, 0, n); t += n
                        if (v.bytes > 0) avance((t.toFloat() / v.bytes).coerceAtMost(1f))
                    }
                }
            }
        }
        if (h.digest().joinToString("") { "%02x".format(it) } != v.sha256.lowercase()) {
            f.delete(); throw ErrorLista("La descarga llegó dañada. Inténtalo otra vez.")
        }
        f
    }

    fun puedeInstalar() = Build.VERSION.SDK_INT < 26 || c.packageManager.canRequestPackageInstalls()

    fun pedirPermiso() {
        if (Build.VERSION.SDK_INT < 26) return
        val i = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${c.packageName}"))
        try { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) {
            c.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun instalar(f: File) {
        val u = FileProvider.getUriForFile(c, "${c.packageName}.archivos", f)
        c.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(u, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION))
    }

    companion object {
        fun numero(etiqueta: String) = etiqueta.substringAfterLast('.').toIntOrNull() ?: 0
    }
}

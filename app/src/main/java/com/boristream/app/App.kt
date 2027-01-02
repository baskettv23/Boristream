package com.boristream.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.boristream.app.datos.Base
import com.boristream.app.datos.Repositorio
import com.boristream.app.sistema.Actualizador
import com.boristream.app.sistema.Ajustes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class App : Application(), ImageLoaderFactory {
    /** Si se puede enseñar lo bloqueado (no hay PIN o ya se escribió). */
    @Volatile var todoVisible = false

    /** Pantalla principal abierta; desde ella se lanza el reproductor. */
    var primera: android.app.Activity? = null

    val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .addInterceptor { c ->
                c.proceed(c.request().newBuilder().header("User-Agent", AGENTE).build())
            }
            .build()
    }
    /** Para guardar el progreso aunque se cierre la pantalla. */
    val alcance = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val ajustes by lazy { Ajustes(this) }
    val repo by lazy { Repositorio(Base.crear(this), http).also { it.llaveTmdb = ajustes.tmdb; it.carpeta = filesDir } }
    val posters by lazy { com.boristream.app.datos.Posters(http, java.io.File(filesDir, "posters.json")) { repo.llaveTmdb } }
    /** Formato que ya funcionó con cada servidor. */
    val formatoBueno = java.util.concurrent.ConcurrentHashMap<Long, String>()
    val actualizador by lazy { Actualizador(this, http) }

    override fun onCreate() {
        super.onCreate()
        com.boristream.app.ui.ponerTema(ajustes.temaDeHoy())
    }

    override fun newImageLoader() = ImageLoader.Builder(this)
        .okHttpClient { http }
        .crossfade(true)
        .respectCacheHeaders(false)
        .build()

    companion object {
        val AGENTE = "Boristream/${BuildConfig.VERSION_NAME} (Android)"
    }
}

package com.boristream.app.player

import android.content.Context
import android.net.Uri
import android.view.View
import androidx.annotation.OptIn
import androidx.media3.common.*
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.boristream.app.App
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout

data class Pista(val id: String, val nombre: String, val activa: Boolean)

/** Lo que la pantalla necesita de un reproductor, sea ExoPlayer o VLC. */
interface Motor {
    val nombre: String
    val vista: View
    val sonando: Boolean
    val posicion: Long
    val duracion: Long
    fun abrir(url: String, desde: Long)
    fun pausar()
    fun seguir()
    fun irA(ms: Long)
    fun velocidad(v: Float)
    fun aspecto(modo: Int)
    fun audios(): List<Pista>
    fun subtitulos(): List<Pista>
    fun ponerAudio(id: String)
    fun ponerSubtitulo(id: String?)
    fun soltar()

    interface Oyente {
        fun alEstado(cargando: Boolean, sonando: Boolean)
        fun alTerminar()
        /** [codigo]: respuesta http del servidor, si se supo. */
        fun alFallar(codigo: Int?)
    }
}

@OptIn(UnstableApi::class)
class MotorExo(c: Context, private val o: Motor.Oyente) : Motor, Player.Listener {
    private val fabrica = DefaultHttpDataSource.Factory().setUserAgent(App.AGENTE)
        .setAllowCrossProtocolRedirects(true).setConnectTimeoutMs(15_000).setReadTimeoutMs(20_000)
    private val exo = ExoPlayer.Builder(c, DefaultRenderersFactory(c).setEnableDecoderFallback(true))
        .setMediaSourceFactory(DefaultMediaSourceFactory(DefaultDataSource.Factory(c, fabrica)))
        .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(20_000, 50_000, 1_500, 3_000).build())
        .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
        .setHandleAudioBecomingNoisy(true)
        .build()
    private val pv = PlayerView(c).apply { useController = false; isFocusable = false; player = exo }
    private var caido = false

    init { exo.addListener(this) }

    override val nombre = "ExoPlayer"
    override val vista: View get() = pv
    override val sonando get() = exo.playWhenReady
    override val posicion get() = exo.currentPosition
    override val duracion get() = exo.duration.takeIf { it != C.TIME_UNSET } ?: 0
    override fun abrir(url: String, desde: Long) {
        caido = false
        exo.setMediaItem(MediaItem.fromUri(url), if (desde > 0) desde else C.TIME_UNSET)
        exo.prepare(); exo.play()
    }
    override fun pausar() = exo.pause()
    override fun seguir() = exo.play()
    override fun irA(ms: Long) = exo.seekTo(ms)
    override fun velocidad(v: Float) = exo.setPlaybackSpeed(v)
    override fun aspecto(modo: Int) {
        pv.resizeMode = when (modo) {
            1 -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            2 -> AspectRatioFrameLayout.RESIZE_MODE_FILL
            else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
        }
    }

    private fun pistas(tipo: Int): List<Pista> = exo.currentTracks.groups.flatMapIndexed { g, gr ->
        if (gr.type != tipo) emptyList() else (0 until gr.length).filter { gr.isTrackSupported(it) }.map { i ->
            val f = gr.getTrackFormat(i)
            val idioma = f.language?.takeIf { it != "und" }?.let { java.util.Locale(it).getDisplayLanguage(java.util.Locale("es")) }
            Pista("$g:$i", listOfNotNull(f.label, idioma?.replaceFirstChar { it.uppercase() }).distinct().joinToString(" · ").ifEmpty { "Pista ${i + 1 + g}" }, gr.isTrackSelected(i))
        }
    }
    override fun audios() = pistas(C.TRACK_TYPE_AUDIO)
    override fun subtitulos() = pistas(C.TRACK_TYPE_TEXT)
    private fun elegir(tipo: Int, id: String?) {
        val b = exo.trackSelectionParameters.buildUpon().clearOverridesOfType(tipo).setTrackTypeDisabled(tipo, id == null)
        if (id != null) {
            val (g, i) = id.split(":").map { it.toInt() }
            exo.currentTracks.groups.getOrNull(g)?.let { b.setOverrideForType(TrackSelectionOverride(it.mediaTrackGroup, i)) }
        }
        exo.trackSelectionParameters = b.build()
    }
    override fun ponerAudio(id: String) = elegir(C.TRACK_TYPE_AUDIO, id)
    override fun ponerSubtitulo(id: String?) = elegir(C.TRACK_TYPE_TEXT, id)
    override fun soltar() { exo.removeListener(this); pv.player = null; exo.release() }

    override fun onEvents(player: Player, events: Player.Events) {
        if (events.containsAny(Player.EVENT_PLAYBACK_STATE_CHANGED, Player.EVENT_PLAY_WHEN_READY_CHANGED, Player.EVENT_IS_PLAYING_CHANGED))
            o.alEstado(exo.playbackState == Player.STATE_BUFFERING, exo.playWhenReady)
    }
    override fun onPlaybackStateChanged(s: Int) { if (s == Player.STATE_ENDED) o.alTerminar() }
    override fun onPlayerError(e: PlaybackException) =
        fallar(generateSequence(e.cause) { it.cause }.take(8).filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()?.responseCode)

    /** Hay canales con audio o video que el equipo no decodifica: Exo seguiría mudo o en negro, así que pasa a VLC. */
    override fun onTracksChanged(t: Tracks) {
        for (tipo in listOf(C.TRACK_TYPE_AUDIO, C.TRACK_TYPE_VIDEO))
            if (t.containsType(tipo) && !t.isTypeSupported(tipo, true)) return fallar()
    }
    private fun fallar(codigo: Int? = null) { if (!caido) { caido = true; exo.stop(); o.alFallar(codigo) } }
}

class MotorVlc(c: Context, private val o: Motor.Oyente) : Motor {
    private val lib = LibVLC(c, arrayListOf("--network-caching=2000", "--no-stats")).apply { setUserAgent("Boristream", App.AGENTE) }
    private val mp = MediaPlayer(lib)
    private val capa = VLCVideoLayout(c).apply { isFocusable = false }
    private var suelto = false

    init {
        mp.attachViews(capa, null, true, false)
        mp.setEventListener { e ->
            if (!suelto) when (e.type) {
                MediaPlayer.Event.Opening -> o.alEstado(true, true)
                MediaPlayer.Event.Buffering -> o.alEstado(e.buffering < 100f, true)
                MediaPlayer.Event.Playing -> o.alEstado(false, true)
                MediaPlayer.Event.Paused -> o.alEstado(false, false)
                MediaPlayer.Event.EndReached -> o.alTerminar()
                MediaPlayer.Event.EncounteredError -> o.alFallar(null)
            }
        }
    }

    override val nombre = "VLC"
    override val vista: View get() = capa
    override val sonando get() = mp.isPlaying
    override val posicion get() = mp.time.coerceAtLeast(0)
    override val duracion get() = mp.length.coerceAtLeast(0)
    override fun abrir(url: String, desde: Long) {
        val m = Media(lib, Uri.parse(url))
        m.setHWDecoderEnabled(true, false)
        if (desde > 0) m.addOption(":start-time=${desde / 1000}")
        mp.media = m
        m.release()
        mp.play()
    }
    override fun pausar() { mp.pause() }
    override fun seguir() { mp.play() }
    override fun irA(ms: Long) { mp.setTime(ms) }
    override fun velocidad(v: Float) { mp.rate = v }
    override fun aspecto(modo: Int) {
        mp.videoScale = when (modo) {
            1 -> MediaPlayer.ScaleType.SURFACE_FIT_SCREEN
            2 -> MediaPlayer.ScaleType.SURFACE_FILL
            else -> MediaPlayer.ScaleType.SURFACE_BEST_FIT
        }
    }
    override fun audios() = mp.audioTracks.orEmpty().filter { it.id >= 0 }.map { Pista("${it.id}", it.name, it.id == mp.audioTrack) }
    override fun subtitulos() = mp.spuTracks.orEmpty().filter { it.id >= 0 }.map { Pista("${it.id}", it.name, it.id == mp.spuTrack) }
    override fun ponerAudio(id: String) { mp.setAudioTrack(id.toInt()) }
    override fun ponerSubtitulo(id: String?) { mp.setSpuTrack(id?.toInt() ?: -1) }
    override fun soltar() {
        suelto = true
        mp.setEventListener(null); mp.detachViews()
        // Parar puede tardar varios segundos si la red no contesta: fuera del hilo de la pantalla, para no congelarla.
        kotlin.concurrent.thread(name = "vlc-fin") { runCatching { mp.stop(); mp.release(); lib.release() } }
    }
}

package com.boristream.app.player

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.boristream.app.BuildConfig
import com.boristream.app.ui.EstadoTrailer

/**
 * El tráiler en su propia pantalla. El WebView va solo, sin capas, recortes ni transparencias encima:
 * es la forma en la que más equipos dibujan bien el video de una página.
 */
class TrailerActivity : Activity() {
    private var web: WebView? = null
    private lateinit var marco: FrameLayout
    private lateinit var espera: ProgressBar
    private lateinit var mensaje: TextView
    private lateinit var barra: LinearLayout
    private var completa: View? = null
    private var alSalir: WebChromeClient.CustomViewCallback? = null
    private var corre = false
    private val mano = Handler(Looper.getMainLooper())
    private val tarda = Runnable { if (!corre) fallo("no arrancó en 15 s") }

    private inner class Puente { @JavascriptInterface fun di(t: String) { mano.post { if (!isDestroyed) llega(t) } } }

    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        val id = intent.getStringExtra("id").orEmpty()
        if (!id.matches(Regex("[\\w-]{11}"))) return finish()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        marco = FrameLayout(this)
        espera = ProgressBar(this)
        mensaje = TextView(this).apply { setTextColor(Color.WHITE); textSize = 17f; gravity = Gravity.CENTER; visibility = View.GONE; setPadding(dp(24), 0, dp(24), 0) }
        barra = LinearLayout(this).apply {
            gravity = Gravity.CENTER; setPadding(dp(12), dp(8), dp(12), dp(8))
            addView(boton("Cerrar") { finish() })
            addView(boton("Abrir en YouTube") { abrir(id) }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = dp(12) })
        }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.BLACK); fitsSystemWindows = true
            addView(marco, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f)); addView(barra, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        })
        try { web = crearWeb(id).also { marco.addView(it, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)) } }
        catch (e: Exception) { fallo("este equipo no tiene WebView") } // hay TVs que no lo traen
        marco.addView(espera, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.CENTER)); marco.addView(mensaje, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.CENTER))
        barra.getChildAt(0).requestFocus()
        mano.postDelayed(tarda, 15_000)
    }

    private fun boton(t: String, alPulsar: () -> Unit) = TextView(this).apply {
        text = t; setTextColor(Color.WHITE); textSize = 15f; gravity = Gravity.CENTER; setPadding(dp(22), dp(12), dp(22), dp(12)); isFocusable = true; isClickable = true
        fun fondo(f: Boolean) = GradientDrawable().apply { cornerRadius = dp(30).toFloat(); setColor(if (f) 0xFFD81E34.toInt() else 0xFF1A2450.toInt()) }
        background = fondo(false); setOnFocusChangeListener { _, f -> background = fondo(f) }; setOnClickListener { alPulsar() }
    }

    private fun abrir(id: String) { try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=$id"))); finish() } catch (e: Exception) { fallo("no hay con qué abrir YouTube") } }

    private fun anota(t: String) { EstadoTrailer.texto = "$t · WebView ${EstadoTrailer.version()}"; Log.i("Boristream", "Tráiler: $t") }

    private fun fallo(t: String) {
        anota(t); mano.removeCallbacks(tarda); espera.visibility = View.GONE
        web?.let { marco.removeView(it); it.destroy() }; web = null
        mensaje.text = "No se pudo ver el tráiler aquí ($t)."; mensaje.visibility = View.VISIBLE
        barra.getChildAt(1).requestFocus()
    }

    private fun llega(t: String) {
        when {
            t == "suena" -> { corre = true; mano.removeCallbacks(tarda); espera.visibility = View.GONE; anota("en su pantalla, corre") }
            t == "fin" -> finish()
            t.startsWith("error") -> fallo("YouTube dio el $t")
            else -> anota(t)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun crearWeb(id: String) = WebView(this).apply {
        setBackgroundColor(Color.BLACK); isFocusable = false
        settings.javaScriptEnabled = true; settings.domStorageEnabled = true; settings.mediaPlaybackRequiresUserGesture = false
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
        webChromeClient = object : WebChromeClient() {
            override fun onShowCustomView(v: View, c: CustomViewCallback) { completa = v; alSalir = c; marco.addView(v, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)); barra.visibility = View.GONE }
            override fun onHideCustomView() { completa?.let { marco.removeView(it) }; completa = null; alSalir = null; barra.visibility = View.VISIBLE }
        }
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest) = r.isForMainFrame
            override fun onRenderProcessGone(v: WebView, d: RenderProcessGoneDetail): Boolean { fallo("se cayó el WebView"); return true }
        }
        addJavascriptInterface(Puente(), "App")
        val origen = BuildConfig.YOUTUBE.substringBefore("//") + "//" + BuildConfig.APPLICATION_ID
        loadDataWithBaseURL(origen, """<!DOCTYPE html><html><head><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="referrer" content="strict-origin-when-cross-origin">
<style>html,body,#p{margin:0;width:100%;height:100%;background:#000;overflow:hidden;border:0}</style></head><body><div id="p"></div><script>
var p,ya=0,n=0;
function ver(){n++;var s=p.getPlayerState(),t=p.getCurrentTime()||0;if(!ya&&s==1&&t>0.3){ya=1;App.di('suena')}
if(!ya&&n==8){p.mute();p.playVideo()}if(!ya&&n%4==0)App.di('estado '+s+' en '+t.toFixed(1)+' s')}
function pausa(){p.getPlayerState()==1?p.pauseVideo():p.playVideo()}
function onYouTubeIframeAPIReady(){p=new YT.Player('p',{width:'100%',height:'100%',videoId:'$id',playerVars:{autoplay:1,controls:1,playsinline:1,rel:0,fs:1,iv_load_policy:3,hl:'es',origin:'$origen',widget_referrer:'$origen'},events:{
onReady:function(e){e.target.playVideo();setInterval(ver,500)},onStateChange:function(e){if(e.data==0)App.di('fin')},onError:function(e){App.di('error '+e.data)}}})}
</script><script src="${BuildConfig.YOUTUBE}/iframe_api"></script></body></html>""", "text/html", "utf-8", null)
    }

    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        if (e.keyCode == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE || e.keyCode == KeyEvent.KEYCODE_MEDIA_PLAY || e.keyCode == KeyEvent.KEYCODE_MEDIA_PAUSE) {
            if (e.action == KeyEvent.ACTION_DOWN && corre) web?.evaluateJavascript("pausa()", null)
            return true
        }
        return super.dispatchKeyEvent(e)
    }

    @Deprecated("Basta para una pantalla suelta")
    override fun onBackPressed() { if (completa != null) alSalir?.onCustomViewHidden() else finish() }

    override fun onPause() { super.onPause(); web?.onPause() }
    override fun onResume() { super.onResume(); web?.onResume() }
    override fun onDestroy() { mano.removeCallbacksAndMessages(null); web?.let { (it.parent as? FrameLayout)?.removeView(it); it.destroy() }; web = null; super.onDestroy() }

    companion object { fun abrir(c: Context, id: String) = c.startActivity(Intent(c, TrailerActivity::class.java).putExtra("id", id)) }
}

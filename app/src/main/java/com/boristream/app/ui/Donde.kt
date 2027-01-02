package com.boristream.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.boristream.app.datos.Donde
import com.boristream.app.datos.Ficha

// Paquetes de cada servicio, en celular y en TV. Deben estar también en <queries> del manifiesto.
private val apps = listOf(
    "netflix" to listOf("com.netflix.mediaclient", "com.netflix.ninja"), "disney" to listOf("com.disney.disneyplus"), "max" to listOf("com.wbd.stream"),
    "prime" to listOf("com.amazon.avod.thirdpartyclient", "com.amazon.amazonvideo.livingroom"), "hulu" to listOf("com.hulu.plus", "com.hulu.livingroomplus"),
    "paramount" to listOf("com.cbs.app", "com.cbs.ott"), "peacock" to listOf("com.peacocktv.peacockandroid"), "apple tv" to listOf("com.apple.atve.androidtv.appletv"),
    "tubi" to listOf("com.tubitv"), "pluto" to listOf("tv.pluto.android"), "vix" to listOf("com.univision.prendetv"), "crunchyroll" to listOf("com.crunchyroll.crunchyroid"),
)
fun paquetes(servicio: String): List<String> = servicio.lowercase().let { s -> apps.firstOrNull { (k, _) -> Regex("\\b$k\\b").containsMatchIn(s) }?.second.orEmpty() }

private fun abrirServicio(c: Context, d: Donde, enlace: String, m: Modelo) {
    val p = paquetes(d.nombre).firstNotNullOfOrNull { c.packageManager.getLeanbackLaunchIntentForPackage(it) ?: c.packageManager.getLaunchIntentForPackage(it) }
    try {
        // Sin la app instalada, la página dice dónde está y cómo entrar.
        if (p != null) c.startActivity(p.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) else if (enlace.isNotEmpty()) c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(enlace))) else m.aviso = "${d.nombre} no está instalada en este equipo."
    } catch (e: android.content.ActivityNotFoundException) { m.aviso = "${d.nombre} no está instalada en este equipo." }
}

/** Otros servicios donde está, según TMDB. */
@Composable
fun Tambien(m: Modelo, f: Ficha) {
    val c = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("También está en", fontWeight = FontWeight.SemiBold)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(4.dp)) {
            items(f.donde, { it.nombre }) { d ->
                Row(Modifier.heightIn(min = 48.dp).pulsable(RoundedCornerShape(14.dp), 1.04f) { abrirServicio(c, d, f.enlaceDonde, m) }.background(Alta).padding(8.dp, 6.dp, 14.dp, 6.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    if (d.logo.isNotEmpty()) AsyncImage(d.logo, null, Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)))
                    Text(d.nombre, maxLines = 1)
                }
            }
        }
        Text("Datos de JustWatch", color = Suave, style = MaterialTheme.typography.bodySmall)
    }
}

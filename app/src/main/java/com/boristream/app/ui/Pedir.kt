package com.boristream.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

/** Pide un título por WhatsApp: en el celular abre el chat y en la TV enseña un QR para escanearlo. */
@Composable
fun Pedir(m: Modelo, nombre: String, cerrar: () -> Unit) {
    val c = LocalContext.current
    val foco = remember { FocusRequester() }
    val tv = esTv()
    // En una tableta puede que WhatsApp esté en el celular: salen las dos cosas.
    val qr = tv || androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 700
    val enlace = remember(nombre) {
        val quien = m.ajustes.persona.value
        "https://wa.me/${m.ajustes.extras.value.pedidos}?text=" + Uri.encode((if (quien.isEmpty()) "Hola. " else "Hola, soy $quien. ") + "¿Puedes poner «$nombre» en Boristream?")
    }
    LaunchedEffect(Unit) { withFrameNanos { }; runCatching { foco.requestFocus() } }
    Ventana(cerrar) {
        Text("Pedir «$nombre»", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(if (qr) "Escanéalo con la cámara del celular para enviarlo por WhatsApp." else "Se abre WhatsApp con el mensaje escrito. Solo tienes que enviarlo.", color = Suave, textAlign = TextAlign.Center)
        if (qr) Qr(enlace, Modifier.size(176.dp))
        // Con el QR no cabe un botón debajo de otro en una pantalla acostada.
        val botones: @Composable (Modifier) -> Unit = { mod ->
        if (!tv) Boton(if (qr) "WhatsApp" else "Abrir WhatsApp", mod.focusRequester(foco), Icons.Default.Send) {
            try { c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(enlace))) } catch (e: android.content.ActivityNotFoundException) { m.aviso = "Este equipo no puede abrir WhatsApp." }
            cerrar()
        }
        Boton("Cerrar", mod.then(if (tv) Modifier.focusRequester(foco) else Modifier), principal = false) { cerrar() }
        }
        if (qr) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { botones(Modifier) } else botones(Modifier.fillMaxWidth())
    }
}

@Composable
private fun Qr(t: String, m: Modifier) {
    val q = remember(t) { QRCodeWriter().encode(t, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 0, EncodeHintType.CHARACTER_SET to "UTF-8")) }
    Canvas(m.clip(RoundedCornerShape(14.dp)).background(Color.White).padding(14.dp).semantics { contentDescription = "Código QR para WhatsApp" }) {
        val l = size.width / q.width
        for (y in 0 until q.height) for (x in 0 until q.width) if (q.get(x, y)) drawRect(Color.Black, Offset(x * l, y * l), Size(l + 0.6f, l + 0.6f))
    }
}

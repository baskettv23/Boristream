package com.boristream.app.ui

import android.content.pm.PackageManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.boristream.app.R
import coil.compose.AsyncImage

/** Fondo, superficie, superficie alta, principal y acento. El panel puede cambiarlos sin otra APK. */
private val original = listOf(Color(0xFF050B1E), Color(0xFF0E1A3F), Color(0xFF1D3479), Color(0xFFFFFFFF), Color(0xFFFF4D5E))
/** Los colores de fábrica de antes: quien nunca los cambió pasa a los nuevos. */
private val anteriores = listOf("#0B1026", "#151C3D", "#222B57", "#1FD8C5", "#FF6F61")
private var tema by mutableStateOf(original)
fun ponerTema(colores: List<String>) {
    tema = if (colores.size == 5 && colores.map { it.uppercase() } != anteriores) colores.map { Color(android.graphics.Color.parseColor(it)) } else original
}

// El menú lleva siempre los colores de la bandera de Puerto Rico.
val BanderaAzul = Color(0xFF0B3D91)
val BanderaAzulHondo = Color(0xFF072A66)
val BanderaRojo = Color(0xFFD81E34)

private val Outfit = FontFamily(Font(R.font.outfit_400), Font(R.font.outfit_500, FontWeight.Medium), Font(R.font.outfit_600, FontWeight.SemiBold), Font(R.font.outfit_700, FontWeight.Bold))
private val letras = Typography().run {
    fun TextStyle.o() = copy(fontFamily = Outfit)
    Typography(displayLarge.o(), displayMedium.o(), displaySmall.o(), headlineLarge.o(), headlineMedium.o(), headlineSmall.o(), titleLarge.o(), titleMedium.o(), titleSmall.o(),
        bodyLarge.o().copy(letterSpacing = 0.1.sp), bodyMedium.o().copy(letterSpacing = 0.1.sp), bodySmall.o().copy(letterSpacing = 0.1.sp), labelLarge.o(), labelMedium.o(), labelSmall.o())
}

val Noche: Color get() = tema[0]
val Superficie: Color get() = tema[1]
val Alta: Color get() = tema[2]
val Turquesa: Color get() = tema[3]
val Coral: Color get() = tema[4]
val Claro = Color(0xFFEEF2FF)
val Suave = Color(0xFFA9B3D6)

@Composable
fun Tema(contenido: @Composable () -> Unit) = MaterialTheme(
    typography = letras,
    colorScheme = darkColorScheme(
        primary = Turquesa, onPrimary = Noche, secondary = Coral, onSecondary = Noche,
        background = Noche, onBackground = Claro, surface = Noche, onSurface = Claro,
        surfaceVariant = Superficie, onSurfaceVariant = Suave, outline = Color(0xFF4A568A),
        surfaceContainerHigh = Superficie, error = Coral,
    ),
) { CompositionLocalProvider(LocalContentColor provides Claro, content = contenido) }

@Composable
fun esTv(): Boolean {
    val c = LocalContext.current
    return remember { c.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) }
}

/** Pulsable con dedo o control remoto; el foco se marca con borde y tamaño. */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.pulsable(forma: Shape, escala: Float = 1.05f, largo: (() -> Unit)? = null, alPulsar: () -> Unit): Modifier = composed {
    val i = remember { MutableInteractionSource() }
    val f by i.collectIsFocusedAsState()
    val e by animateFloatAsState(if (f) escala else 1f, label = "foco")
    scale(e).clip(forma)
        .then(if (f) Modifier.border(3.dp, Turquesa, forma) else Modifier)
        .combinedClickable(i, LocalIndication.current, onLongClick = largo, onClick = alPulsar)
}

/** Con izquierda y derecha no se sale de la fila; para eso están arriba y abajo. */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
fun Modifier.sinSalir(): Modifier = focusProperties { exit = { if (it == FocusDirection.Left || it == FocusDirection.Right) FocusRequester.Cancel else FocusRequester.Default } }.focusGroup()

/** En TV la barra de tiempo no recibe foco: se usa izquierda/derecha. */
fun Modifier.sinFocoTv(): Modifier = composed { if (esTv()) focusProperties { canFocus = false } else this }

@Composable
fun Boton(texto: String, m: Modifier = Modifier, icono: ImageVector? = null, principal: Boolean = true, activo: Boolean = true, alPulsar: () -> Unit) {
    val forma = CircleShape
    val tinta = if (!activo) Suave else if (principal) Noche else Claro
    Row(
        m.heightIn(min = 48.dp).pulsable(forma) { if (activo) alPulsar() }
            .background(if (!activo) Superficie else if (principal) Turquesa else Alta).padding(horizontal = 20.dp, vertical = 12.dp),
        Arrangement.Center, Alignment.CenterVertically,
    ) {
        icono?.let { Icon(it, null, tint = tinta, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)) }
        Text(texto, color = tinta, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun BotonIcono(icono: ImageVector, nombre: String, m: Modifier = Modifier, grande: Boolean = false, tinta: Color = Claro, alPulsar: () -> Unit) {
    Box(m.size(if (grande) 60.dp else 48.dp).pulsable(CircleShape, 1.1f) { alPulsar() }.background(Alta.copy(alpha = 0.65f)), Alignment.Center) {
        Icon(icono, nombre, tint = tinta, modifier = Modifier.size(if (grande) 34.dp else 26.dp))
    }
}

@Composable
fun Titulo(t: String, m: Modifier = Modifier) = Row(m.padding(top = 14.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(4.dp, 20.dp).background(Coral, CircleShape)); Spacer(Modifier.width(10.dp))
    Text(t, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
fun Opcion(texto: String, activa: Boolean, m: Modifier = Modifier, icono: ImageVector? = null, detalle: String = "", alPulsar: () -> Unit) {
    Row(
        m.fillMaxWidth().heightIn(min = 48.dp).pulsable(RoundedCornerShape(16.dp), 1.02f) { alPulsar() }
            .background(if (activa) Alta else Color.Transparent).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icono?.let { Icon(it, null, tint = if (activa) Turquesa else Suave, modifier = Modifier.size(22.dp)); Spacer(Modifier.width(12.dp)) }
        Column(Modifier.weight(1f)) {
            Text(texto, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (detalle.isNotEmpty()) Text(detalle, style = MaterialTheme.typography.bodySmall, color = Suave)
        }
        if (activa) Icon(Icons.Default.Check, "Elegido", tint = Turquesa, modifier = Modifier.size(20.dp))
    }
}

/** Póster (películas, series) o tarjeta de canal. */
/**
 * Imagen que le toca a una película o serie: la corregida en el panel, la del servidor o la de TMDB.
 * Lo segundo se llama cuando la imagen no abre, para buscar otra.
 */
@Composable
fun cartel(nombre: String, logo: String, tipo: String): Pair<String, () -> Unit> {
    if (tipo != com.boristream.app.datos.Tipo.PELI && tipo != com.boristream.app.datos.Tipo.SERIE) return logo to {}
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as com.boristream.app.App
    val extras by app.ajustes.extras.collectAsState()
    remember(nombre, extras.arreglos) { extras.arreglo(nombre) }?.let { return it to {} }
    var rota by remember(logo) { mutableStateOf(false) }
    var otra by remember(nombre, logo) { mutableStateOf("") }
    val hace = extras.poster != "nunca" && (extras.poster == "siempre" || rota || logo.isBlank())
    LaunchedEffect(nombre, logo, hace) { if (hace && otra.isEmpty()) { kotlinx.coroutines.delay(200); otra = app.posters.de(nombre, tipo == com.boristream.app.datos.Tipo.SERIE) } }
    return (if (hace && otra.isNotEmpty()) otra else if (rota) "" else logo) to { rota = true }
}

@Composable
fun Tarjeta(
    nombre: String, logo: String, canal: Boolean, m: Modifier = Modifier, avance: Float = 0f, nota: String = "", largo: (() -> Unit)? = null, tipo: String = "", alPulsar: () -> Unit,
) {
    val (imagen, rota) = cartel(nombre, logo, tipo)
    val forma = RoundedCornerShape(16.dp)
    Column(m.pulsable(RoundedCornerShape(18.dp), largo = largo, alPulsar = alPulsar)) {
        Box(Modifier.fillMaxWidth().aspectRatio(if (canal) 16f / 9 else 2f / 3).clip(forma).background(Brush.linearGradient(listOf(Alta, Superficie))), Alignment.Center) {
            var hay by remember(imagen) { mutableStateOf(false) }
            if (!hay) Icon(if (canal) Icons.Default.LiveTv else Icons.Default.Movie, null, tint = Color(0x55FFFFFF), modifier = Modifier.size(36.dp))
            if (imagen.isNotBlank()) AsyncImage(
                imagen, null, Modifier.fillMaxSize().padding(if (canal) 14.dp else 0.dp), onSuccess = { hay = true }, onError = { rota() },
                contentScale = if (canal) ContentScale.Fit else ContentScale.Crop,
            )
            val n = nota.toFloatOrNull() ?: 0f
            if (!canal && n > 0) Text("★ %.1f".format(java.util.Locale.US, n), Modifier.align(Alignment.TopStart).padding(8.dp).background(Color(0xB3000000), CircleShape).padding(8.dp, 3.dp),
                color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
            if (avance > 0) LinearProgressIndicator({ avance }, Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(5.dp), Coral, Color(0x88000000), gapSize = 0.dp, drawStopIndicator = {})
        }
        Text(nombre, Modifier.padding(6.dp, 8.dp), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 2, minLines = if (canal) 1 else 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun Vacio(icono: ImageVector, texto: String, m: Modifier = Modifier) {
    Column(m.fillMaxSize().padding(32.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Icon(icono, null, tint = Suave, modifier = Modifier.size(52.dp)); Spacer(Modifier.height(12.dp))
        Text(texto, color = Suave, textAlign = TextAlign.Center)
    }
}

/** Campo de texto del que se puede salir con las flechas del control. */
@Composable
fun Campo(valor: String, etiqueta: String, m: Modifier = Modifier, clave: Boolean = false, enlace: Boolean = false, fin: (() -> Unit)? = null, alCambiar: (String) -> Unit) {
    val foco = LocalFocusManager.current
    var ver by remember { mutableStateOf(false) }
    OutlinedTextField(
        valor, alCambiar, singleLine = true, label = { Text(etiqueta) }, shape = RoundedCornerShape(12.dp),
        visualTransformation = if (clave && !ver) PasswordVisualTransformation() else VisualTransformation.None,
        trailingIcon = if (clave) ({ IconButton({ ver = !ver }) { Icon(if (ver) Icons.Default.VisibilityOff else Icons.Default.Visibility, if (ver) "Ocultar clave" else "Ver clave") } }) else null,
        keyboardOptions = KeyboardOptions(
            KeyboardCapitalization.None, false,
            if (clave) KeyboardType.Password else if (enlace) KeyboardType.Uri else KeyboardType.Text,
            if (fin != null) ImeAction.Done else ImeAction.Next,
        ),
        keyboardActions = KeyboardActions(onNext = { foco.moveFocus(FocusDirection.Down) }, onDone = { foco.clearFocus(); fin?.invoke() }),
        modifier = m.fillMaxWidth().onPreviewKeyEvent {
            val d = when (it.key) { Key.DirectionDown -> FocusDirection.Down; Key.DirectionUp -> FocusDirection.Up; else -> null }
            if (d != null) { if (it.type == KeyEventType.KeyDown) foco.moveFocus(d); true } else false
        },
    )
}

/** Teclado de PIN que se maneja igual con el dedo o con el control. */
@Composable
fun TecladoPin(titulo: String, error: String?, cerrar: () -> Unit, alCompletar: (String) -> Unit) {
    var pin by remember(titulo) { mutableStateOf("") }
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { withFrameNanos { }; runCatching { foco.requestFocus() } }
    Ventana(cerrar) {
        Text(titulo, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text("● ".repeat(pin.length) + "○ ".repeat(4 - pin.length), color = Turquesa, style = MaterialTheme.typography.headlineMedium)
        Text(error ?: " ", color = Coral, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        for (fila in listOf("123", "456", "789", "x0<")) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (t in fila) Box(
                (if (t == '1') Modifier.focusRequester(foco) else Modifier).size(72.dp, 50.dp).pulsable(RoundedCornerShape(10.dp)) {
                    when (t) {
                        'x' -> cerrar()
                        '<' -> pin = pin.dropLast(1)
                        else -> if (pin.length < 4) { pin += t; if (pin.length == 4) { alCompletar(pin); pin = "" } }
                    }
                }.background(Alta), Alignment.Center,
            ) {
                when (t) {
                    'x' -> Icon(Icons.Default.Close, "Cancelar")
                    '<' -> Icon(Icons.AutoMirrored.Filled.Backspace, "Borrar")
                    else -> Text("$t", style = MaterialTheme.typography.titleLarge)
                }
            }
        }
    }
}

@Composable
fun Ventana(cerrar: () -> Unit, ancho: Dp = 340.dp, contenido: @Composable ColumnScope.() -> Unit) =
    androidx.compose.ui.window.Dialog(cerrar) {
        Column(
            Modifier.widthIn(max = ancho).clip(RoundedCornerShape(28.dp)).background(Superficie).padding(20.dp),
            Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally,
        ) { CompositionLocalProvider(LocalContentColor provides Claro) { contenido() } }
    }

@Composable
fun Confirmar(titulo: String, texto: String, si: String, cerrar: () -> Unit, hacer: () -> Unit) {
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { withFrameNanos { }; runCatching { foco.requestFocus() } }
    Ventana(cerrar) {
        Text(titulo, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text(texto, color = Suave, textAlign = TextAlign.Center)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Boton("Cancelar", Modifier.focusRequester(foco), principal = false) { cerrar() }
            Boton(si) { cerrar(); hacer() }
        }
    }
}

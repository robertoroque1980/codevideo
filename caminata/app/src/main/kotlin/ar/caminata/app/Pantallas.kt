package ar.caminata.app

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import ar.caminata.nucleo.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.util.Locale

private fun Int.lindo() = String.format(Locale("es", "AR"), "%,d", this)

enum class Solapa(val titulo: String, val signo: String) { HOY("Hoy", "hoy"), MAPA("Mapa", "mapa"), ALBUM("Álbum", "album"), PASOS("Pasos", "pasos") }
@Composable fun rememberSaveableSolapa() = rememberSaveable { mutableStateOf(Solapa.HOY) }

sealed interface EstadoClima {
    data object Cargando : EstadoClima
    data object SinDatos : EstadoClima
    data class Listo(
        val consejo: Consejo, val actual: HoraClima, val lluvia: Int, val hora: Int,
        /** Porcentaje de cielo cubierto, y cuándo llegó el pronóstico. */
        val nubes: Int? = null, val tomado: Long = 0, val viejo: Boolean = false,
    ) : EstadoClima
}

@Composable
fun Tema(luz: Luz = Luz.dia, contenido: @Composable () -> Unit) {
    val base = if (luz.noche) darkColorScheme() else lightColorScheme()
    MaterialTheme(base.copy(primary = luz.acento, background = luz.campo, surface = luz.campo, onSurface = luz.tinta, outline = luz.suave)) {
        CompositionLocalProvider(LocalLuz provides luz, LocalTextStyle provides Letra.cuerpo.copy(color = luz.tinta), content = contenido)
    }
}

@Composable
private fun T(texto: String, estilo: TextStyle = Letra.cuerpo, fuerte: Boolean = false, color: Color = LocalLuz.current.tinta, modifier: Modifier = Modifier) =
    Text(texto, modifier, color = color, style = estilo, fontWeight = if (fuerte) FontWeight.Bold else estilo.fontWeight)

/** Lo secundario: más chico y más suave. */
@Composable
private fun Nota(texto: String, modifier: Modifier = Modifier) = T(texto, Letra.nota, color = LocalLuz.current.suave, modifier = modifier)

/** La acción principal. Es lo único macizo de cada pantalla. */
@Composable
private fun BotonGrande(texto: String, activo: Boolean = true, alTocar: () -> Unit) {
    val luz = LocalLuz.current
    Button(
        alTocar, Modifier.fillMaxWidth().heightIn(min = Esp.boton), enabled = activo, shape = FormaCapa, contentPadding = PaddingValues(Esp.uno),
        elevation = ButtonDefaults.buttonElevation(8.dp, 0.dp), colors = ButtonDefaults.buttonColors(luz.boton, luz.botonTinta, luz.campo, luz.suave),
    ) { T(texto, fuerte = true, color = if (activo) luz.botonTinta else luz.suave) }
}

@Composable
private fun BotonSuave(texto: String, color: Color = LocalLuz.current.acento, alTocar: () -> Unit) =
    TextButton(alTocar, Modifier.fillMaxWidth().heightIn(min = Esp.toque), shape = FormaCapa) { T(texto, fuerte = true, color = color) }

@Composable
private fun Fuente(texto: String, alTocar: () -> Unit) =
    T("Fuente: $texto", Letra.nota, color = LocalLuz.current.acento, modifier = Modifier.clickable(role = Role.Button, onClick = alTocar).padding(vertical = Esp.uno))

/** Las cuatro solapas. La barra de vidrio flota sobre la imagen; el contenido recibe cuánto ocupa. */
@Composable
fun Marco(actual: Solapa, alCambiar: (Solapa) -> Unit, contenido: @Composable (Dp) -> Unit) {
    val densidad = LocalDensity.current
    var barra by remember { mutableStateOf(112.dp) }
    val todo = @Composable {
        Box(Modifier.fillMaxSize()) {
            // El mapa sigue por debajo de la barra; las demás terminan antes.
            Box(Modifier.fillMaxSize().padding(bottom = if (actual == Solapa.MAPA) 0.dp else barra)) { contenido(barra) }
            Box(Modifier.align(Alignment.BottomCenter).onSizeChanged { barra = with(densidad) { it.height.toDp() } }.navigationBarsPadding().padding(Esp.uno, Esp.medio, Esp.uno, Esp.uno)) {
                Vidrio(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(Esp.medio)) {
                        Solapa.entries.forEach { s ->
                            val elegida = s == actual
                            Column(
                                Modifier.weight(1f).then(if (elegida) Modifier.capa() else Modifier.clip(FormaCapa))
                                    .clickable(role = Role.Tab) { alCambiar(s) }.semantics { selected = elegida }.padding(vertical = Esp.medio),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) { Signo(s.signo, Modifier.size(Esp.tres)); T(s.titulo, Letra.nota, elegida, if (elegida) LocalLuz.current.tinta else LocalLuz.current.suave) }
                        }
                    }
                }
            }
        }
    }
    if (actual == Solapa.MAPA) FondoMapa(todo) else Fondo(nitido = actual == Solapa.HOY) { todo() }
}

@Composable
fun PantallaHoy(
    clima: EstadoClima, porDia: Map<LocalDate, Int>, hoy: LocalDate, descubiertas: Int,
    avisoPasos: String?, enCurso: Boolean, alSalir: () -> Unit,
) = Column(Modifier.fillMaxSize().statusBarsPadding()) {
    // El botón queda siempre a la vista, aunque la letra del teléfono sea gigante.
    BoxWithConstraints(Modifier.weight(1f).desvanece()) {
        val cielo = maxHeight * .32f
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = Esp.uno)) {
            Spacer(Modifier.height(cielo))
            Vidrio(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(Esp.dos), verticalArrangement = Arrangement.spacedBy(Esp.uno)) {
                    when (clima) {
                        EstadoClima.Cargando -> T("Mirando el cielo…", Letra.titulo)
                        EstadoClima.SinDatos -> { T("Sin datos del clima", Letra.titulo); T("Mire por la ventana antes de salir.") }
                        is EstadoClima.Listo -> {
                            Column {
                                T(clima.consejo.titulo, Letra.titulo)
                                T(clima.consejo.detalle + (clima.consejo.mejorHora?.let { " Mejor a las $it." } ?: clima.consejo.mejorManana?.let { " Mañana, mejor a las $it." } ?: ""), color = LocalLuz.current.suave)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(Esp.medio)) {
                                Dato("${Math.round(clima.actual.temperatura)}°", clima.actual.sensacion.let { s -> if (Math.abs(s - clima.actual.temperatura) >= 2) "se sienten ${Math.round(s)}°" else "afuera" }, Modifier.weight(1f))
                                Dato("${clima.lluvia}%", "de lluvia", Modifier.weight(1f))
                            }
                        }
                    }
                    val pasos = porDia[hoy] ?: 0
                    val meta = Pasos.meta((1L..7L).mapNotNull { porDia[hoy.minusDays(it)] })
                    val pct = Pasos.porcentaje(pasos, meta)
                    Row(Modifier.fillMaxWidth().capa().padding(Esp.uno), verticalAlignment = Alignment.CenterVertically) {
                        val surco = LocalLuz.current.surco
                        Box(Modifier.size(96.dp).semantics { contentDescription = "$pct por ciento de la meta de hoy" }, contentAlignment = Alignment.Center) {
                            Canvas(Modifier.fillMaxSize().padding(Esp.medio)) {
                                val s = Stroke(Esp.medio.toPx() * 1.5f, cap = StrokeCap.Round)
                                drawArc(surco, 0f, 360f, false, style = s); if (pct > 0) drawArc(Pal.sol, -90f, pct * 3.6f, false, style = s)
                            }
                            T("$pct%", Letra.nota, true)
                        }
                        Spacer(Modifier.width(Esp.uno))
                        if (pasos > 0 || avisoPasos == null) Column { T(pasos.lindo(), Letra.titular); Nota("pasos hoy. Su meta: ${meta.lindo()}") }
                        else Nota(avisoPasos)
                    }
                    Nota((if (descubiertas > 0) (if (descubiertas == 1) "Ya descubrió 1 historia. " else "Ya descubrió $descubiertas historias. ") else "") + avisoClima(clima))
                }
            }
            Spacer(Modifier.height(Esp.dos))
        }
    }
    Box(Modifier.padding(horizontal = Esp.uno, vertical = Esp.medio)) { BotonGrande(if (enCurso) "Seguir el paseo" else "Salir a caminar", alTocar = alSalir) }
}

/** De dónde sale el clima y de cuándo es. Si quedó viejo, se dice. */
private fun avisoClima(c: EstadoClima): String {
    if (c !is EstadoClima.Listo || c.tomado == 0L) return "Clima: Open-Meteo.com"
    val h = java.time.Instant.ofEpochMilli(c.tomado).atZone(java.time.ZoneId.systemDefault()).toLocalTime()
    val hora = String.format(Locale.US, "%d:%02d", h.hour, h.minute)
    return if (c.viejo) "Sin conexión: este pronóstico es de las $hora. Open-Meteo.com" else "Clima de las $hora. Open-Meteo.com"
}

/** Un número grande con su nombre abajo. */
@Composable
private fun Dato(numero: String, nombre: String, modifier: Modifier) =
    Column(modifier.capa().padding(Esp.uno, Esp.medio)) { T(numero, Letra.titulo); Nota(nombre) }

@Composable
private fun recordarFoto(h: Hallazgo): ImageBitmap? {
    val contexto = LocalContext.current
    var foto by remember(h.foto) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(h.foto) { foto = h.foto?.let { u -> withContext(Dispatchers.IO) { Fotos.traer(contexto, u)?.asImageBitmap() } } }
    return foto
}

/** Foto libre si la hay; mientras carga, o si no hay, la ilustración. */
@Composable
private fun Imagen(h: Hallazgo, modifier: Modifier, foto: ImageBitmap? = recordarFoto(h)) =
    foto?.let { Image(it, null, modifier, contentScale = ContentScale.Crop) } ?: Lamina(h.dibujo, modifier)

/** Mapa a pantalla completa con una hoja de vidrio encima. La persona queda centrada en la parte libre. */
@Composable
private fun MapaConHoja(aca: Punto?, paseo: Recorrido, hallazgos: List<Hallazgo>, alMapa: () -> Unit, hoja: @Composable ColumnScope.() -> Unit) = FondoMapa { Box(Modifier.fillMaxSize()) {
    MapaPropio(aca, emptyList(), paseo.puntos, hallazgos, false, Modifier.fillMaxSize(), alTocar = alMapa, foco = .20f)
    Vidrio(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(.66f).navigationBarsPadding().padding(Esp.medio), contenido = hoja)
} }

/** Caminata libre: la calle en la que está, y un solo botón para preguntar qué hay. */
@Composable
fun PantallaCamino(
    estado: Busqueda, lugar: Lugar?, paseo: Recorrido, aca: Punto?, invitacion: Hallazgo?, hallazgos: List<Hallazgo>,
    alPreguntar: () -> Unit, alUbicacion: () -> Unit, alMapa: () -> Unit, alAbrir: (Hallazgo) -> Unit, alTerminar: () -> Unit,
    breve: Hallazgo? = null, alFuente: (String) -> Unit = {}, sonido: Sonido = Sonido.NADA, alSonido: (Sonido) -> Unit = {},
    medida: Medida = Medida.COMPLETO, alMedida: (Medida) -> Unit = {},
) = MapaConHoja(aca, paseo, hallazgos, alMapa) {
    Column(Modifier.weight(1f).desvanece().verticalScroll(rememberScrollState()).padding(Esp.dos, Esp.uno, Esp.dos, Esp.dos), verticalArrangement = Arrangement.spacedBy(Esp.uno)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            T(paseo.pasos.lindo(), Letra.cifra, modifier = Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) { T("pasos", fuerte = true); Nota("${paseo.minutos} min · ${distancia(paseo.metros)}") }
        }
        if (lugar?.calle != null) Column {
            Nota("Va por")
            T(Guia.nombrar(lugar.calle!!).substringAfter(' ').removePrefix("calle ").replaceFirstChar(Char::uppercase), Letra.titulo)
            listOfNotNull(lugar.numero?.takeIf { it >= 100 }?.let { "A la altura del ${it / 100 * 100}" }, lugar.zonas.firstOrNull()).takeIf { it.isNotEmpty() }?.let { Nota(it.joinToString(" · ")) }
        }
        // Cada toque pasa a la opción siguiente.
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Esp.medio)) {
            Opcion("Le cuento", medida.nombre, Modifier.weight(1f).fillMaxHeight()) { alMedida(Medida.entries[(medida.ordinal + 1) % Medida.entries.size]) }
            Opcion("De fondo", sonido.nombre, Modifier.weight(1f).fillMaxHeight()) { alSonido(Sonido.entries[(sonido.ordinal + 1) % Sonido.entries.size]) }
        }
        invitacion?.let { h ->
            Column(Modifier.fillMaxWidth().capa().padding(Esp.uno)) { Nota("Si quiere desviarse"); T(h.titulo, fuerte = true); h.donde?.let { T(it) } }
        }
        breve?.let { h ->
            Column(Modifier.fillMaxWidth().capa().padding(Esp.uno)) {
                Nota(h.donde ?: if (h.id.startsWith("dia:")) "Un día como hoy" else "Mientras camina")
                T(h.titulo.substringBefore(" ("), fuerte = true); T(h.texto); Fuente(h.fuente) { alFuente(h.enlace) }
            }
        }
        if (invitacion == null && breve == null) T(
            when (estado) {
                Busqueda.SIN_UBICACION -> "Encienda la ubicación para que le cuente su barrio."
                Busqueda.ESPERANDO_GPS -> "Buscando dónde está. Al aire libre es más rápido."
                Busqueda.BUSCANDO -> "Mirando qué hay cerca…"
                Busqueda.LISTO -> "Hay algo para contarle justo acá."
                Busqueda.NADA -> "Guarde el teléfono y camine. Cuando pase por algo, le cuento."
                Busqueda.SIN_RED -> "No hay conexión a internet."
            },
        )
        hallazgos.forEach { h ->
            Row(Modifier.fillMaxWidth().capa().clickable { alAbrir(h) }.padding(Esp.medio), verticalAlignment = Alignment.CenterVertically) {
                Imagen(h, Modifier.width(96.dp).height(72.dp).clip(FormaChica))
                Spacer(Modifier.width(Esp.uno)); T(h.titulo, fuerte = true)
            }
        }
    }
    Column(Modifier.padding(Esp.uno, 0.dp, Esp.uno, Esp.medio)) {
        if (estado == Busqueda.SIN_UBICACION) BotonGrande("Encender ubicación", alTocar = alUbicacion)
        else BotonGrande("¿Qué hay por acá?", activo = estado != Busqueda.BUSCANDO && estado != Busqueda.ESPERANDO_GPS, alTocar = alPreguntar)
        BotonSuave("Terminar por hoy", alTocar = alTerminar)
    }
}

@Composable
private fun Opcion(que: String, valor: String, modifier: Modifier, alTocar: () -> Unit) = Column(
    modifier.heightIn(min = Esp.toque).capa().clickable(role = Role.Button, onClickLabel = "Cambiar", onClick = alTocar).padding(Esp.uno, Esp.medio), verticalArrangement = Arrangement.Center,
) { Nota(que); T(valor, fuerte = true); T("Cambiar", Letra.nota, true, LocalLuz.current.acento) }

private fun distancia(metros: Int) = if (metros < 1000) "${metros / 10 * 10} metros" else String.format(Locale("es", "AR"), "%.1f km", metros / 1000.0)

@Composable
fun PantallaMapa(aca: Punto?, recorridos: List<Recorrido>, actual: List<Punto>, album: List<Hallazgo>, abajo: Dp = 0.dp, alAbrir: (Hallazgo) -> Unit) =
    Box(Modifier.fillMaxSize()) {
        MapaPropio(aca, recorridos.map { it.puntos }, actual, album, true, Modifier.fillMaxSize(), alAbrir, abajo = abajo)
        Vidrio(Modifier.statusBarsPadding().padding(Esp.uno, Esp.medio).fillMaxWidth()) {
            Column(Modifier.padding(Esp.dos, Esp.uno)) {
                T("Mi mapa", Letra.titulo)
                Nota(if (album.any { it.punto != null }) "Toque un punto amarillo para abrir su historia." else "Acá van a quedar sus caminatas.")
            }
        }
    }

/** Cierre del paseo: lo logrado, y todas las historias para escuchar sentado. */
@Composable
fun PantallaResumen(paseo: Recorrido, hallazgos: List<Hallazgo>, hablando: Boolean, hayVoz: Boolean, alEscuchar: () -> Unit, alCerrar: () -> Unit) =
    MapaConHoja(paseo.puntos.lastOrNull(), paseo, hallazgos, {}) {
        Column(Modifier.weight(1f).desvanece().verticalScroll(rememberScrollState()).padding(Esp.dos), verticalArrangement = Arrangement.spacedBy(Esp.uno)) {
            T(if (paseo.pasos > 0) "¡Muy bien!" else "Paseo terminado", Letra.titulo)
            Row(verticalAlignment = Alignment.Bottom) { T(paseo.pasos.lindo(), Letra.cifra); Spacer(Modifier.width(Esp.medio)); T("pasos", modifier = Modifier.padding(bottom = Esp.medio)) }
            Column {
                T("${paseo.minutos} minutos · ${distancia(paseo.metros)}")
                if (hallazgos.isNotEmpty()) T(if (hallazgos.size == 1) "Descubrió 1 historia." else "Descubrió ${hallazgos.size} historias.")
            }
        }
        Column(Modifier.padding(Esp.uno, 0.dp, Esp.uno, Esp.medio)) {
            if (hayVoz && hallazgos.isNotEmpty()) BotonGrande(if (hablando) "Parar la voz" else "Escuchar todo", alTocar = alEscuchar)
            BotonSuave("Listo", alTocar = alCerrar)
        }
    }

/** La foto llena la pantalla: nítida arriba, y su propia luz detrás del texto. */
@Composable
fun PantallaHistoria(h: Hallazgo, hablando: Boolean, hayVoz: Boolean, alEscuchar: () -> Unit, alVerFuente: () -> Unit, alCerrar: () -> Unit) {
    val foto = recordarFoto(h)
    Fondo(nitido = false, foto = foto) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val alto = maxHeight * .44f
            Imagen(h, Modifier.fillMaxWidth().height(alto).desvanece(alto / 3), foto)
            Column(Modifier.fillMaxSize().navigationBarsPadding()) {
                Column(Modifier.weight(1f).desvanece().verticalScroll(rememberScrollState()).padding(horizontal = Esp.uno)) {
                    Spacer(Modifier.height(alto - 64.dp))
                    Vidrio(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(Esp.dos), verticalArrangement = Arrangement.spacedBy(Esp.uno)) {
                            Column {
                                T(h.titulo, Letra.titulo)
                                h.donde?.let { T(it, fuerte = true, color = LocalLuz.current.acento) }
                            }
                            T(h.texto)
                            h.aviso?.let { Nota(it) }
                            Fuente(h.fuente, alVerFuente)
                        }
                    }
                    Spacer(Modifier.height(Esp.dos))
                }
                Vidrio(Modifier.fillMaxWidth().padding(Esp.uno, 0.dp, Esp.uno, Esp.uno)) {
                    Column(Modifier.padding(Esp.medio)) {
                        if (hayVoz) BotonGrande(if (hablando) "Parar la voz" else "Escuchar", alTocar = alEscuchar)
                        BotonSuave("Seguir", alTocar = alCerrar)
                    }
                }
            }
        }
    }
}

@Composable
fun PantallaAlbum(album: List<Hallazgo>, hablando: Boolean, hayVoz: Boolean, alEscuchar: () -> Unit, alOtraVoz: () -> Unit, alAbrir: (Hallazgo) -> Unit) =
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding().desvanece(), contentPadding = PaddingValues(Esp.uno, Esp.medio, Esp.uno, Esp.dos), verticalArrangement = Arrangement.spacedBy(Esp.uno)) {
        item {
            Vidrio(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(Esp.uno)) {
                    T("Mi álbum", Letra.titulo, modifier = Modifier.padding(horizontal = Esp.medio))
                    if (album.isEmpty()) T("Salga a caminar. Lo que descubra queda guardado acá.", modifier = Modifier.padding(Esp.medio))
                    else if (hayVoz) { Spacer(Modifier.height(Esp.uno)); BotonGrande(if (hablando) "Parar la voz" else "Escuchar todo", alTocar = alEscuchar) }
                    if (hayVoz) BotonSuave("Probar otra voz", alTocar = alOtraVoz)
                }
            }
        }
        items(album, key = { it.id }) { h ->
            Vidrio(Modifier.fillMaxWidth().clickable { alAbrir(h) }) {
                Imagen(h, Modifier.fillMaxWidth().padding(Esp.medio).aspectRatio(2f).clip(FormaCapa))
                T(h.titulo, fuerte = true, modifier = Modifier.padding(Esp.dos, Esp.medio, Esp.dos, Esp.dos))
            }
        }
    }

@Composable
fun PantallaPasos(porDia: Map<LocalDate, Int>, hoy: LocalDate, alMisDatos: (() -> Unit)? = null, alPrivacidad: () -> Unit = {}, avisoPasos: String? = null, alPermiso: (() -> Unit)? = null, alVerFuente: (String) -> Unit) =
    Column(Modifier.fillMaxSize().statusBarsPadding().desvanece().verticalScroll(rememberScrollState()).padding(Esp.uno, Esp.medio, Esp.uno, Esp.dos), verticalArrangement = Arrangement.spacedBy(Esp.uno)) {
        val luz = LocalLuz.current
        Vidrio(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(Esp.dos), verticalArrangement = Arrangement.spacedBy(Esp.uno)) {
                Column {
                    T("Mis pasos", fuerte = true, color = luz.suave)
                    Row(verticalAlignment = Alignment.Bottom) { T((porDia[hoy] ?: 0).lindo(), Letra.cifra); Spacer(Modifier.width(Esp.medio)); T("hoy", modifier = Modifier.padding(bottom = Esp.medio)) }
                    avisoPasos?.let { T(it) }
                }
                alPermiso?.let { BotonGrande("Dar el permiso", alTocar = it) }
                val dias = (6L downTo 0L).map { hoy.minusDays(it) }
                val tope = maxOf(dias.maxOf { porDia[it] ?: 0 }, 1)
                Row(Modifier.fillMaxWidth().capa().padding(Esp.medio, Esp.uno), verticalAlignment = Alignment.Bottom) {
                    dias.forEach { d ->
                        val n = porDia[d] ?: 0
                        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = "${n.lindo()} pasos" }, horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.width(Esp.dos).height((128f * n / tope).coerceAtLeast(8f).dp).clip(FormaChica).background(if (d == hoy) Pal.sol else Pal.hoja))
                            Spacer(Modifier.height(Esp.medio))
                            T(listOf("L", "M", "M", "J", "V", "S", "D")[d.dayOfWeek.value - 1], Letra.nota, d == hoy)
                        }
                    }
                }
                val lunes = hoy.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                Row(horizontalArrangement = Arrangement.spacedBy(Esp.medio)) {
                    Dato(Pasos.suma(porDia, lunes, hoy).lindo(), "esta semana", Modifier.weight(1f))
                    Dato(Pasos.suma(porDia, hoy.withDayOfMonth(1), hoy).lindo(), "este mes", Modifier.weight(1f))
                }
            }
        }
        Vidrio(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(Esp.uno), verticalArrangement = Arrangement.spacedBy(Esp.uno)) {
                T("Lo que gana caminando", Letra.titulo, modifier = Modifier.padding(Esp.medio, Esp.medio, Esp.medio, 0.dp))
                // Cambia solo cada día; el botón muestra los demás.
                val datos = Salud.para(Pasos.promedioSemanal(porDia, hoy))
                var otro by rememberSaveable(hoy.toEpochDay()) { mutableIntStateOf(0) }
                val b = Salud.elDe(hoy.toEpochDay(), otro, datos)
                Column(Modifier.fillMaxWidth().capa().padding(Esp.uno, Esp.uno, Esp.uno, 0.dp)) {
                    T(b.titulo, fuerte = true); Spacer(Modifier.height(Esp.medio)); T(b.texto)
                    Spacer(Modifier.height(Esp.uno)); T("Para probar", Letra.nota, true, luz.acento); T(b.idea)
                    Fuente(b.fuente) { alVerFuente(b.enlace) }
                }
                BotonSuave("Ver otro dato") { otro++ }
                Nota("Son resultados de grupos estudiados, no una promesa para cada persona. No reemplazan a su médico ni a sus remedios.", Modifier.padding(horizontal = Esp.medio))
                if (alMisDatos != null) BotonSuave("Mis datos", alTocar = alMisDatos)
                BotonSuave("Política de privacidad", alTocar = alPrivacidad)
                Firma()
            }
        }
    }

@Composable
private fun Firma() = Nota("Andares, creada por Roberto Roqué", Modifier.padding(horizontal = Esp.medio))

@Composable
fun PantallaBienvenida(alPrivacidad: () -> Unit = {}, alSeguir: () -> Unit) = Fondo {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        BoxWithConstraints(Modifier.weight(1f).desvanece()) {
            val cielo = maxHeight * .32f
            Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = Esp.uno)) {
                Spacer(Modifier.height(cielo))
                Vidrio(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(Esp.dos), verticalArrangement = Arrangement.spacedBy(Esp.uno)) {
                        Column { T("Andares", Letra.titular); T("Camine y descubra su barrio", color = LocalLuz.current.suave) }
                        Column(Modifier.fillMaxWidth().capa().padding(Esp.uno), verticalArrangement = Arrangement.spacedBy(Esp.uno)) {
                            listOf("zapatilla" to "Calzado cómodo", "agua" to "Lleve agua", "frenar" to "Si le duele el pecho, se marea o le falta el aire, pare y pida ayuda").forEach { (s, t) ->
                                Row(verticalAlignment = Alignment.CenterVertically) { Signo(s, Modifier.size(48.dp)); Spacer(Modifier.width(Esp.uno)); T(t) }
                            }
                        }
                        T("Si hace mucho que no camina, consulte antes a su médico.")
                        Nota("Para contarle su barrio, la app consulta a Google, Wikipedia y OpenStreetMap por el lugar donde está. La voz también puede venir de Google por internet. Usa su ubicación solo durante el paseo, aunque la pantalla esté apagada. Sus pasos y recorridos quedan solo en este teléfono.")
                        BotonSuave("Política de privacidad", alTocar = alPrivacidad)
                        Nota("Andares, creada por Roberto Roqué")
                    }
                }
                Spacer(Modifier.height(Esp.dos))
            }
        }
        Box(Modifier.padding(Esp.uno)) { BotonGrande("Empezar", alTocar = alSeguir) }
    }
}

@Composable
private fun Campo(titulo: String, valor: String, teclas: KeyboardOptions, alCambiar: (String) -> Unit) = Column {
    val luz = LocalLuz.current
    T(titulo, fuerte = true)
    OutlinedTextField(
        valor, alCambiar, Modifier.fillMaxWidth().semantics { contentDescription = titulo }, singleLine = true, keyboardOptions = teclas,
        textStyle = Letra.cuerpo.copy(color = luz.tinta), shape = FormaChica,
        colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = luz.campo, unfocusedContainerColor = luz.campo),
    )
}

@Composable
fun PantallaPrivacidad(texto: List<Pair<Boolean, String>>, alVolver: () -> Unit) = Fondo(nitido = false) {
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Column(Modifier.weight(1f).desvanece().verticalScroll(rememberScrollState()).padding(Esp.uno, Esp.medio, Esp.uno, Esp.dos)) {
            Vidrio(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(Esp.dos), verticalArrangement = Arrangement.spacedBy(Esp.uno)) {
                    texto.forEachIndexed { i, (titulo, t) -> T(t, if (i == 0) Letra.titulo else Letra.cuerpo, titulo) }
                }
            }
        }
        Box(Modifier.padding(Esp.uno)) { BotonGrande("Volver", alTocar = alVolver) }
    }
}

/** Registro mínimo y optativo. Con `alBorrar`, sirve para corregir o borrar lo ya registrado. */
@Composable
fun PantallaRegistro(persona: Persona?, alGuardar: (String, Int, String) -> Unit, alSeguir: () -> Unit, alBorrar: (() -> Unit)? = null, alPrivacidad: () -> Unit = {}) = Fondo(nitido = false) {
    var nombre by rememberSaveable { mutableStateOf(persona?.nombre ?: "") }
    var edad by rememberSaveable { mutableStateOf(persona?.edad?.toString() ?: "") }
    var zona by rememberSaveable { mutableStateOf(persona?.zona ?: "") }
    var falta by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        Column(Modifier.weight(1f).desvanece().verticalScroll(rememberScrollState()).padding(Esp.uno, Esp.medio, Esp.uno, Esp.dos)) {
            Vidrio(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(Esp.dos), verticalArrangement = Arrangement.spacedBy(Esp.uno)) {
                    T(if (alBorrar == null) "¿Quién sale a caminar?" else "Mis datos", Letra.titulo)
                    val palabras = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next)
                    Campo("Su nombre", nombre, palabras) { nombre = it.take(40) }
                    Campo("Su edad", edad, KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next)) { t -> edad = t.filter(Char::isDigit).take(3) }
                    Campo("Su barrio", zona, palabras.copy(imeAction = ImeAction.Done)) { zona = it.take(40) }
                    if (falta.isNotEmpty()) T(falta, fuerte = true, color = LocalLuz.current.alerta)
                    Nota(
                        "Si acepta, Roberto Roqué, creador de Andares, verá su nombre, edad, barrio, el día en que se registró, el último día que la usó y la versión. " +
                            "Es para saber cuántas personas la usan y mejorarla. No se envían sus pasos ni por dónde camina. Puede borrarlo cuando quiera en Pasos, Mis datos." + if (BuildConfig.CONTACTO.isEmpty()) "" else " Consultas: ${BuildConfig.CONTACTO}",
                    )
                    BotonSuave("Política de privacidad", alTocar = alPrivacidad)
                    if (alBorrar != null) BotonSuave("Borrar mis datos", LocalLuz.current.alerta, alBorrar)
                }
            }
        }
        Vidrio(Modifier.fillMaxWidth().padding(Esp.uno, 0.dp, Esp.uno, Esp.uno)) {
            Column(Modifier.padding(Esp.medio)) {
                BotonGrande(if (alBorrar == null) "Acepto y me registro" else "Guardar") {
                    val anios = edad.toIntOrNull() ?: 0
                    falta = when {
                        nombre.isBlank() -> "Falta su nombre."
                        anios !in 18..115 -> "Revise su edad."
                        zona.isBlank() -> "Falta su barrio."
                        else -> ""
                    }
                    if (falta.isEmpty()) alGuardar(nombre.trim(), anios, zona.trim())
                }
                BotonSuave(if (alBorrar == null) "Ahora no" else "Volver", alTocar = alSeguir)
            }
        }
    }
}

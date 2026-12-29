package ar.caminata.app

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ar.caminata.nucleo.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.util.Locale

private val letra = FontFamily(Font(R.font.atkinson_regular), Font(R.font.atkinson_bold, FontWeight.Bold))
private fun Int.lindo() = String.format(Locale("es", "AR"), "%,d", this)

enum class Solapa(val titulo: String, val signo: String) { HOY("Hoy", "hoy"), MAPA("Mapa", "mapa"), ALBUM("Álbum", "album"), PASOS("Pasos", "pasos") }
@Composable fun rememberSaveableSolapa() = rememberSaveable { mutableStateOf(Solapa.HOY) }

sealed interface EstadoClima {
    data object Cargando : EstadoClima
    data object SinDatos : EstadoClima
    data class Listo(val consejo: Consejo, val actual: HoraClima, val lluvia: Int, val hora: Int) : EstadoClima
}

@Composable
fun Tema(contenido: @Composable () -> Unit) = MaterialTheme(
    colorScheme = lightColorScheme(primary = Pal.oliva, background = Pal.niebla, surface = Pal.blanco, onSurface = Pal.tinta),
) { CompositionLocalProvider(LocalTextStyle provides TextStyle(fontFamily = letra, color = Pal.tinta, fontSize = 20.sp, lineHeight = 28.sp), content = contenido) }

@Composable
private fun T(texto: String, tam: TextUnit = 20.sp, fuerte: Boolean = false, color: Color = Pal.tinta, modifier: Modifier = Modifier) =
    Text(texto, modifier, color = color, fontSize = tam, lineHeight = tam * 1.28f, fontWeight = if (fuerte) FontWeight.Bold else FontWeight.Normal)

@Composable
private fun BotonGrande(texto: String, fondo: Color = Pal.oliva, tinta: Color = Pal.blanco, activo: Boolean = true, alTocar: () -> Unit) =
    Button(
        alTocar, Modifier.fillMaxWidth().heightIn(min = 76.dp), enabled = activo, shape = RoundedCornerShape(24.dp),
        colors = ButtonDefaults.buttonColors(fondo, tinta, Pal.apagado, Pal.textoSuave),
    ) { Text(texto, color = if (activo) tinta else Pal.textoSuave, fontSize = 25.sp, lineHeight = 31.sp, fontWeight = FontWeight.Bold, fontFamily = letra) }

@Composable
fun Marco(actual: Solapa, alCambiar: (Solapa) -> Unit, contenido: @Composable () -> Unit) =
    Column(Modifier.fillMaxSize().background(Pal.niebla)) {
        Box(Modifier.weight(1f)) { contenido() }
        Row(Modifier.fillMaxWidth().background(Pal.blanco).navigationBarsPadding().padding(6.dp)) {
            Solapa.entries.forEach { s ->
                val elegida = s == actual
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(if (elegida) Pal.cielo else Color.Transparent)
                        .clickable(role = Role.Tab) { alCambiar(s) }.semantics { selected = elegida }.padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) { Signo(s.signo, Modifier.size(32.dp)); T(s.titulo, 18.sp, elegida) }
            }
        }
    }

@Composable
fun PantallaHoy(
    clima: EstadoClima, porDia: Map<LocalDate, Int>, hoy: LocalDate, descubiertas: Int,
    haySensor: Boolean, enCurso: Boolean, alSalir: () -> Unit,
) = Column(Modifier.fillMaxSize()) {
  // El botón queda siempre a la vista, aunque la letra del teléfono sea gigante.
  Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
    val cielo = when (clima) {
        is EstadoClima.Listo -> when {
            clima.hora !in 7..19 -> Cielo.NOCHE
            clima.actual.codigo >= 51 -> Cielo.LLUVIA
            clima.actual.codigo >= 2 -> Cielo.NUBE
            else -> Cielo.SOL
        }
        else -> Cielo.NUBE
    }
    Escena(cielo, Modifier.fillMaxWidth().height(230.dp))
    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        when (clima) {
            EstadoClima.Cargando -> T("Mirando el cielo…", 30.sp, true)
            EstadoClima.SinDatos -> { T("Sin datos del clima", 30.sp, true); T("Mire por la ventana antes de salir.") }
            is EstadoClima.Listo -> {
                Column {
                    T(clima.consejo.titulo, 34.sp, true)
                    T(clima.consejo.detalle + (clima.consejo.mejorHora?.let { " Mejor a las $it." } ?: ""), 21.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    T("${Math.round(clima.actual.temperatura)}°", 34.sp, true)
                    Spacer(Modifier.width(24.dp))
                    Signo("gota", Modifier.size(30.dp)); Spacer(Modifier.width(8.dp))
                    T("${clima.lluvia}% de lluvia", 21.sp, true)
                }
            }
        }
        val pasos = porDia[hoy] ?: 0
        val meta = Pasos.meta((1L..7L).mapNotNull { porDia[hoy.minusDays(it)] })
        val pct = Pasos.porcentaje(pasos, meta)
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Pal.blanco).padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(112.dp).semantics { contentDescription = "$pct por ciento de la meta de hoy" }, contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize().padding(8.dp)) {
                    val s = Stroke(13.dp.toPx(), cap = StrokeCap.Round)
                    drawArc(Pal.apagado, 0f, 360f, false, style = s); if (pct > 0) drawArc(Pal.sol, -90f, pct * 3.6f, false, style = s)
                }
                T("$pct%", 26.sp, true)
            }
            Spacer(Modifier.width(18.dp))
            Column {
                if (haySensor) { T(pasos.lindo(), 38.sp, true); T("pasos hoy. Su meta: ${meta.lindo()}", 19.sp, color = Pal.textoSuave) }
                else T("Este teléfono no puede contar pasos.", 20.sp)
            }
        }
        if (descubiertas > 0) T(if (descubiertas == 1) "Ya descubrió 1 historia" else "Ya descubrió $descubiertas historias", 19.sp, color = Pal.textoSuave)
        T("Clima: Open-Meteo.com", 16.sp, color = Pal.textoSuave)
    }
  }
  Box(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
    BotonGrande(if (enCurso) "Seguir el paseo" else "Salir a caminar", alTocar = alSalir)
  }
}

/** Foto libre si la hay; mientras carga, o si no hay, la ilustración. */
@Composable
private fun Imagen(h: Hallazgo, modifier: Modifier) {
    val contexto = LocalContext.current
    var foto by remember(h.foto) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(h.foto) { foto = h.foto?.let { u -> withContext(Dispatchers.IO) { Fotos.traer(contexto, u)?.asImageBitmap() } } }
    foto?.let { Image(it, null, modifier, contentScale = ContentScale.Crop) } ?: Lamina(h.dibujo, modifier)
}

/** Caminata libre: la calle en la que está, y un solo botón para preguntar qué hay. */
@Composable
fun PantallaCamino(
    estado: Busqueda, lugar: Lugar?, paseo: Recorrido, aca: Punto?, hallazgos: List<Hallazgo>,
    alPreguntar: () -> Unit, alUbicacion: () -> Unit, alMapa: () -> Unit, alAbrir: (Hallazgo) -> Unit, alTerminar: () -> Unit,
) = Column(Modifier.fillMaxSize().background(Pal.niebla)) {
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
        // El mapa y los pasos se ven juntos, sin mover la pantalla.
        MapaPropio(aca, emptyList(), paseo.puntos, hallazgos, false, Modifier.fillMaxWidth().height(270.dp), alTocar = alMapa)
        Row(Modifier.fillMaxWidth().background(Pal.sol).padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            T(paseo.pasos.lindo(), 52.sp, true, modifier = Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) { T("pasos", 22.sp, true); T("${paseo.minutos} min · ${distancia(paseo.metros)}", 19.sp) }
        }
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (lugar?.calle != null) Column {
                T("Está en", 20.sp, color = Pal.textoSuave)
                T(lugar.calle!!, 36.sp, true)
                lugar.zonas.firstOrNull()?.let { T(it, 21.sp, color = Pal.textoSuave) }
            }
            T(
                when (estado) {
                    Busqueda.SIN_UBICACION -> "Encienda la ubicación para que le cuente su barrio."
                    Busqueda.ESPERANDO_GPS -> "Buscando dónde está. Al aire libre es más rápido."
                    Busqueda.BUSCANDO -> "Mirando qué hay cerca…"
                    Busqueda.LISTO -> "Hay algo para contarle por acá."
                    Busqueda.NADA -> "Por ahora no hay más por acá. Siga caminando."
                    Busqueda.SIN_RED -> "No hay conexión a internet."
                }, 23.sp,
            )
            hallazgos.forEach { h ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Pal.blanco).clickable { alAbrir(h) }.padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Imagen(h, Modifier.width(104.dp).height(78.dp).clip(RoundedCornerShape(14.dp)))
                    Spacer(Modifier.width(14.dp)); T(h.titulo, 20.sp, true)
                }
            }
        }
    }
    Column(Modifier.background(Pal.blanco).navigationBarsPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (estado == Busqueda.SIN_UBICACION) BotonGrande("Encender ubicación", Pal.teja, alTocar = alUbicacion)
        else BotonGrande("¿Qué hay por acá?", Pal.teja, activo = estado != Busqueda.BUSCANDO && estado != Busqueda.ESPERANDO_GPS, alTocar = alPreguntar)
        TextButton(alTerminar, Modifier.fillMaxWidth().heightIn(min = 60.dp)) { T("Terminar por hoy", 22.sp, true, Pal.oliva) }
    }
}

private fun distancia(metros: Int) = if (metros < 1000) "${metros / 10 * 10} metros" else String.format(Locale("es", "AR"), "%.1f km", metros / 1000.0)

@Composable
fun PantallaMapa(aca: Punto?, recorridos: List<Recorrido>, actual: List<Punto>, album: List<Hallazgo>, alAbrir: (Hallazgo) -> Unit) =
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
            T("Mi mapa", 32.sp, true)
            T(if (album.any { it.punto != null }) "Toque un punto amarillo para abrir su historia." else "Acá van a quedar sus caminatas.", 19.sp, color = Pal.textoSuave)
        }
        MapaPropio(aca, recorridos.map { it.puntos }, actual, album, true, Modifier.fillMaxWidth().weight(1f), alAbrir)
    }

/** Cierre del paseo: lo logrado, y todas las historias para escuchar sentado. */
@Composable
fun PantallaResumen(paseo: Recorrido, hallazgos: List<Hallazgo>, hablando: Boolean, hayVoz: Boolean, alEscuchar: () -> Unit, alCerrar: () -> Unit) =
    Column(Modifier.fillMaxSize().background(Pal.niebla)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            MapaPropio(paseo.puntos.lastOrNull(), emptyList(), paseo.puntos, hallazgos, false, Modifier.fillMaxWidth().height(260.dp))
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                T(if (paseo.pasos > 0) "¡Muy bien!" else "Paseo terminado", 34.sp, true)
                T(paseo.pasos.lindo() + " pasos", 44.sp, true)
                T("${paseo.minutos} minutos · ${distancia(paseo.metros)}", 23.sp)
                if (hallazgos.isNotEmpty()) T(if (hallazgos.size == 1) "Descubrió 1 historia." else "Descubrió ${hallazgos.size} historias.", 23.sp)
            }
        }
        Column(Modifier.background(Pal.blanco).navigationBarsPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (hayVoz && hallazgos.isNotEmpty()) BotonGrande(if (hablando) "Parar la voz" else "Escuchar todo", alTocar = alEscuchar)
            TextButton(alCerrar, Modifier.fillMaxWidth().heightIn(min = 60.dp)) { T("Listo", 22.sp, true, Pal.oliva) }
        }
    }

@Composable
fun PantallaHistoria(h: Hallazgo, hablando: Boolean, hayVoz: Boolean, alEscuchar: () -> Unit, alVerFuente: () -> Unit, alCerrar: () -> Unit) =
    Column(Modifier.fillMaxSize().background(Pal.niebla).navigationBarsPadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Imagen(h, Modifier.fillMaxWidth().aspectRatio(1.35f))
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                T(h.titulo, 32.sp, true)
                h.metros?.let { T("A unos ${(it / 10 * 10).coerceAtLeast(10)} metros", 20.sp, color = Pal.textoSuave) }
                T(h.texto, 24.sp)
                h.aviso?.let { T(it, 18.sp, color = Pal.textoSuave) }
                Text("Fuente: ${h.fuente}", Modifier.clickable(role = Role.Button, onClick = alVerFuente).padding(vertical = 12.dp), color = Pal.oliva, fontSize = 18.sp)
            }
        }
        Column(Modifier.background(Pal.blanco).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (hayVoz) BotonGrande(if (hablando) "Parar la voz" else "Escuchar", alTocar = alEscuchar)
            TextButton(alCerrar, Modifier.fillMaxWidth().heightIn(min = 60.dp)) { T("Seguir", 22.sp, true, Pal.oliva) }
        }
    }

@Composable
fun PantallaAlbum(album: List<Hallazgo>, hablando: Boolean, hayVoz: Boolean, alEscuchar: () -> Unit, alOtraVoz: () -> Unit, alAbrir: (Hallazgo) -> Unit) =
    LazyColumn(Modifier.fillMaxSize().statusBarsPadding(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item { T("Mi álbum", 32.sp, true) }
        if (album.isEmpty()) item {
            Lamina("casa", Modifier.fillMaxWidth().aspectRatio(1.6f).clip(RoundedCornerShape(22.dp)), true)
            T("Salga a caminar. Lo que descubra queda guardado acá.", 23.sp, modifier = Modifier.padding(top = 16.dp))
        }
        if (album.isNotEmpty() && hayVoz) item { BotonGrande(if (hablando) "Parar la voz" else "Escuchar todo", alTocar = alEscuchar) }
        if (hayVoz) item { TextButton(alOtraVoz, Modifier.fillMaxWidth().heightIn(min = 60.dp)) { T("Probar otra voz", 22.sp, true, Pal.oliva) } }
        items(album, key = { it.id }) { h ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Pal.blanco).clickable { alAbrir(h) }) {
                Imagen(h, Modifier.fillMaxWidth().aspectRatio(1.9f))
                T(h.titulo, 22.sp, true, modifier = Modifier.padding(16.dp))
            }
        }
    }

@Composable
fun PantallaPasos(porDia: Map<LocalDate, Int>, hoy: LocalDate, alMisDatos: (() -> Unit)? = null, alVerFuente: (String) -> Unit) =
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        T("Mis pasos", 32.sp, true)
        Row(verticalAlignment = Alignment.Bottom) { T((porDia[hoy] ?: 0).lindo(), 60.sp, true); Spacer(Modifier.width(10.dp)); T("hoy", 26.sp, modifier = Modifier.padding(bottom = 9.dp)) }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Pal.blanco).padding(18.dp)) {
            val dias = (6L downTo 0L).map { hoy.minusDays(it) }
            val tope = maxOf(dias.maxOf { porDia[it] ?: 0 }, 1)
            Row(Modifier.fillMaxWidth().height(170.dp), verticalAlignment = Alignment.Bottom) {
                dias.forEach { d ->
                    val n = porDia[d] ?: 0
                    Column(Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = "${n.lindo()} pasos" }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.width(26.dp).height((130f * n / tope).coerceAtLeast(5f).dp).clip(RoundedCornerShape(8.dp)).background(if (d == hoy) Pal.sol else Pal.hoja))
                        T(listOf("L", "M", "M", "J", "V", "S", "D")[d.dayOfWeek.value - 1], 19.sp, d == hoy)
                    }
                }
            }
        }
        val lunes = hoy.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        listOf("Esta semana" to Pasos.suma(porDia, lunes, hoy), "Este mes" to Pasos.suma(porDia, hoy.withDayOfMonth(1), hoy)).forEach { (t, n) ->
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { T(t, 23.sp); T(n.lindo(), 30.sp, true) }
        }
        T("Lo que gana caminando", 28.sp, true, modifier = Modifier.padding(top = 10.dp))
        Salud.para(Pasos.promedioSemanal(porDia, hoy)).forEach { b ->
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Pal.cielo).padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                T(b.titulo, 25.sp, true); T(b.texto, 21.sp)
                Text("Fuente: ${b.fuente}", Modifier.clickable(role = Role.Button) { alVerFuente(b.enlace) }.padding(vertical = 10.dp), color = Pal.oliva, fontSize = 17.sp)
            }
        }
        T("Son resultados de grupos estudiados, no una promesa para cada persona. No reemplaza a su médico.", 18.sp, color = Pal.textoSuave)
        if (alMisDatos != null) TextButton(alMisDatos, Modifier.fillMaxWidth().heightIn(min = 60.dp)) { T("Mis datos", 22.sp, true, Pal.oliva) }
        Firma()
    }

@Composable
private fun Firma() = T("Andares, creada por Roberto Roqué", 18.sp, color = Pal.textoSuave)

@Composable
fun PantallaBienvenida(alSeguir: () -> Unit) =
    Column(Modifier.fillMaxSize().background(Pal.niebla).navigationBarsPadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Escena(Cielo.SOL, Modifier.fillMaxWidth().height(230.dp))
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Column { T("Andares", 24.sp, true, Pal.teja); T("Camine y descubra su barrio", 34.sp, true) }
                listOf("zapatilla" to "Calzado cómodo", "agua" to "Lleve agua", "frenar" to "Si le duele el pecho, se marea o le falta el aire, pare y pida ayuda").forEach { (s, t) ->
                    Row(verticalAlignment = Alignment.CenterVertically) { Signo(s, Modifier.size(58.dp)); Spacer(Modifier.width(18.dp)); T(t, 23.sp) }
                }
                T("Si hace mucho que no camina, consulte antes a su médico.", 20.sp, color = Pal.textoSuave)
                T("Para contarle su barrio, la app consulta a Google, Wikipedia y OpenStreetMap por el lugar donde está. La voz también puede venir de Google por internet. Sus pasos y recorridos quedan solo en este teléfono.", 18.sp, color = Pal.textoSuave)
                Firma()
            }
        }
        Box(Modifier.padding(20.dp)) { BotonGrande("Empezar", alTocar = alSeguir) }
    }

@Composable
private fun Campo(titulo: String, valor: String, teclas: KeyboardOptions, alCambiar: (String) -> Unit) = Column {
    T(titulo, 23.sp, true)
    OutlinedTextField(
        valor, alCambiar, Modifier.fillMaxWidth().semantics { contentDescription = titulo }, singleLine = true, keyboardOptions = teclas,
        textStyle = TextStyle(fontFamily = letra, fontSize = 26.sp, color = Pal.tinta), shape = RoundedCornerShape(18.dp),
        colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Pal.blanco, unfocusedContainerColor = Pal.blanco),
    )
}

/** Registro mínimo y optativo. Con `alBorrar`, sirve para corregir o borrar lo ya registrado. */
@Composable
fun PantallaRegistro(persona: Persona?, alGuardar: (String, Int, String) -> Unit, alSeguir: () -> Unit, alBorrar: (() -> Unit)? = null) {
    var nombre by rememberSaveable { mutableStateOf(persona?.nombre ?: "") }
    var edad by rememberSaveable { mutableStateOf(persona?.edad?.toString() ?: "") }
    var zona by rememberSaveable { mutableStateOf(persona?.zona ?: "") }
    var falta by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize().background(Pal.niebla).statusBarsPadding().navigationBarsPadding().imePadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            T(if (alBorrar == null) "¿Quién sale a caminar?" else "Mis datos", 34.sp, true)
            val palabras = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next)
            Campo("Su nombre", nombre, palabras) { nombre = it.take(40) }
            Campo("Su edad", edad, KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next)) { t -> edad = t.filter(Char::isDigit).take(3) }
            Campo("Su barrio", zona, palabras.copy(imeAction = ImeAction.Done)) { zona = it.take(40) }
            if (falta.isNotEmpty()) T(falta, 22.sp, true, Pal.teja)
            T(
                "Si acepta, Roberto Roqué, creador de Andares, verá su nombre, edad, barrio, el día en que se registró, el último día que la usó y la versión. " +
                    "Es para saber cuántas personas la usan y mejorarla. No se envían sus pasos ni por dónde camina. Puede borrarlo cuando quiera en Pasos, Mis datos." + if (BuildConfig.CONTACTO.isEmpty()) "" else " Consultas: ${BuildConfig.CONTACTO}",
                19.sp, color = Pal.textoSuave,
            )
            if (alBorrar != null) TextButton(alBorrar, Modifier.fillMaxWidth().heightIn(min = 60.dp)) { T("Borrar mis datos", 22.sp, true, Pal.teja) }
        }
        Column(Modifier.background(Pal.blanco).padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
            TextButton(alSeguir, Modifier.fillMaxWidth().heightIn(min = 60.dp)) { T(if (alBorrar == null) "Ahora no" else "Volver", 22.sp, true, Pal.oliva) }
        }
    }
}

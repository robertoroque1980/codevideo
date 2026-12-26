package ar.caminata.app

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ar.caminata.nucleo.*
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import java.util.Locale

private val letra = FontFamily(Font(R.font.atkinson_regular), Font(R.font.atkinson_bold, FontWeight.Bold))
private fun Int.lindo() = String.format(Locale("es", "AR"), "%,d", this)

enum class Solapa(val titulo: String, val signo: String) { HOY("Hoy", "hoy"), ALBUM("Álbum", "album"), PASOS("Mis pasos", "pasos") }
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
    clima: EstadoClima, porDia: Map<LocalDate, Int>, hoy: LocalDate, paseo: PaseoGuiado, descubiertas: Int,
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
        T("${paseo.zona}: ${descubiertas} de ${paseo.paradas.size} historias descubiertas", 19.sp, color = Pal.textoSuave)
        T("Clima: Open-Meteo.com", 16.sp, color = Pal.textoSuave)
    }
  }
  Box(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
    BotonGrande(if (enCurso) "Seguir el paseo" else "Salir a caminar", alTocar = alSalir)
  }
}

/** El camino ilustrado: se pinta a medida que se avanza. */
@Composable
fun PantallaPaseo(paseo: PaseoGuiado, visitadas: Set<String>, pasos: Int, faltan: Int, alLlegar: () -> Unit, alTerminar: () -> Unit) =
    Column(Modifier.fillMaxSize().background(Pal.niebla).systemBarsPadding()) {
        val proxima = paseo.paradas.firstOrNull { it.id !in visitadas }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp)) {
            T(paseo.nombre, 30.sp, true)
            T("${pasos.lindo()} pasos en este paseo", 21.sp, color = Pal.textoSuave)
            Spacer(Modifier.height(16.dp))
            paseo.paradas.forEachIndexed { i, p ->
                val hecha = p.id in visitadas
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(52.dp).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        Canvas(Modifier.fillMaxSize()) {
                            val x = size.width / 2
                            fun tramo(a: Float, b: Float, listo: Boolean) = drawLine(if (listo) Pal.sol else Pal.apagado, Offset(x, a), Offset(x, b), 12.dp.toPx())
                            if (i > 0) tramo(0f, size.height / 2, hecha)
                            if (i < paseo.paradas.lastIndex) tramo(size.height / 2, size.height, paseo.paradas[i + 1].id in visitadas)
                        }
                        Box(Modifier.size(if (p == proxima) 44.dp else 36.dp).clip(CircleShape).background(if (hecha) Pal.sol else if (p == proxima) Pal.teja else Pal.gris), contentAlignment = Alignment.Center) {
                            if (hecha) Signo("tilde", Modifier.size(22.dp), Pal.tinta)
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Row(Modifier.padding(vertical = 7.dp).weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Lamina(p.dibujo, Modifier.width(104.dp).height(78.dp).clip(RoundedCornerShape(14.dp)), !hecha)
                        Spacer(Modifier.width(14.dp))
                        T(p.nombre, 20.sp, p == proxima, if (hecha || p == proxima) Pal.tinta else Pal.textoSuave)
                    }
                }
            }
        }
        Column(Modifier.background(Pal.blanco).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (proxima == null) T("¡Paseo completo!", 26.sp, true)
            else BotonGrande(if (faltan == 0) "Ya llegué" else "Camine $faltan pasos más", Pal.teja, activo = faltan == 0, alTocar = alLlegar)
            TextButton(alTerminar, Modifier.fillMaxWidth().heightIn(min = 60.dp)) { T("Terminar por hoy", 22.sp, true, Pal.oliva) }
        }
    }

@Composable
fun PantallaHistoria(p: Parada, hablando: Boolean, hayVoz: Boolean, alEscuchar: () -> Unit, alVerFuente: () -> Unit, alCerrar: () -> Unit) =
    Column(Modifier.fillMaxSize().background(Pal.niebla).navigationBarsPadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Lamina(p.dibujo, Modifier.fillMaxWidth().aspectRatio(1.35f))
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                T(p.nombre, 32.sp, true)
                T(p.historia, 24.sp)
                Text("Fuente: ${p.fuente}", Modifier.clickable(enabled = p.verificada, role = Role.Button, onClick = alVerFuente).padding(vertical = 12.dp), color = Pal.oliva, fontSize = 18.sp)
                if (!p.verificada) T("Versión de prueba: falta la revisión final de esta historia.", 17.sp, color = Pal.textoSuave)
            }
        }
        Column(Modifier.background(Pal.blanco).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (hayVoz) BotonGrande(if (hablando) "Parar la voz" else "Escuchar", alTocar = alEscuchar)
            TextButton(alCerrar, Modifier.fillMaxWidth().heightIn(min = 60.dp)) { T("Seguir", 22.sp, true, Pal.oliva) }
        }
    }

@Composable
fun PantallaAlbum(paseo: PaseoGuiado, visitadas: Set<String>, alAbrir: (Parada) -> Unit) =
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        T("Álbum de ${paseo.zona}", 32.sp, true)
        paseo.paradas.forEach { p ->
            val tiene = p.id in visitadas
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Pal.blanco).clickable(enabled = tiene) { alAbrir(p) }) {
                Lamina(p.dibujo, Modifier.fillMaxWidth().aspectRatio(1.9f), !tiene)
                T(if (tiene) p.nombre else "Camine para descubrirla", 22.sp, tiene, if (tiene) Pal.tinta else Pal.textoSuave, Modifier.padding(16.dp))
            }
        }
    }

@Composable
fun PantallaPasos(porDia: Map<LocalDate, Int>, hoy: LocalDate, alVerFuente: (String) -> Unit) =
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        T("Mis pasos", 32.sp, true)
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
        listOf("Hoy" to (porDia[hoy] ?: 0), "Esta semana" to Pasos.suma(porDia, lunes, hoy), "Este mes" to Pasos.suma(porDia, hoy.withDayOfMonth(1), hoy)).forEach { (t, n) ->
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
    }

@Composable
fun PantallaBienvenida(alSeguir: () -> Unit) =
    Column(Modifier.fillMaxSize().background(Pal.niebla).navigationBarsPadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Escena(Cielo.SOL, Modifier.fillMaxWidth().height(230.dp))
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                T("Camine y descubra su barrio", 34.sp, true)
                listOf("zapatilla" to "Calzado cómodo", "agua" to "Lleve agua", "frenar" to "Si le duele el pecho, se marea o le falta el aire, pare y pida ayuda").forEach { (s, t) ->
                    Row(verticalAlignment = Alignment.CenterVertically) { Signo(s, Modifier.size(58.dp)); Spacer(Modifier.width(18.dp)); T(t, 23.sp) }
                }
                T("Si hace mucho que no camina, consulte antes a su médico.", 20.sp, color = Pal.textoSuave)
            }
        }
        Box(Modifier.padding(20.dp)) { BotonGrande("Empezar", alTocar = alSeguir) }
    }

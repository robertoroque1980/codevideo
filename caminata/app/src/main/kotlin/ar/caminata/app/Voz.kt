package ar.caminata.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import java.util.Locale

/** Un hablante del teléfono. Suele venir en dos versiones: la que usa internet, más natural, y la guardada. */
data class Hablante(val nombre: String, val conRed: Voice?, val guardada: Voice?)

/** Los hablantes en español, del más conveniente al menos: primero el acento más cercano, después la calidad. */
fun hablantes(voces: Collection<Voice>): List<Hablante> {
    val paises = listOf("AR", "UY", "US", "419", "MX", "CO", "CL", "PE")
    fun acento(v: Voice) = paises.indexOf(v.locale.country).let { if (it < 0) paises.size else it }
    return voces.filter { it.locale.language in setOf("es", "spa") && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty() }
        .groupBy { it.name.removeSuffix("-network").removeSuffix("-local") }.entries
        .sortedWith(compareBy({ acento(it.value.first()) }, { it.key.endsWith("-language") }, { -it.value.maxOf(Voice::getQuality) }, { it.key }))
        .map { (n, v) -> Hablante(n, v.firstOrNull { it.isNetworkConnectionRequired }, v.firstOrNull { !it.isNetworkConnectionRequired }) }
}

/** Voz del teléfono: gratis y sin límite. Se cambia desde el álbum con "Probar otra voz". */
object Voz {
    private const val PAUSA = "pausa"
    private val principal = Handler(Looper.getMainLooper())
    private var motor: TextToSpeech? = null
    private var lista = false
    private var alEstarLista: () -> Unit = {}
    private var opciones: List<Hablante> = emptyList()
    private var textos: List<String> = emptyList()
    private var actual = 0
    private var vuelta = 0
    private var usandoRed = false
    var hablando by mutableStateOf(false)
        private set
    private fun marcar(si: Boolean) { hablando = si; Fondo.voz(si) }
    /** false si el teléfono no tiene voz en español: queda el texto en pantalla. */
    var disponible by mutableStateOf(true)
        private set

    fun decir(contexto: Context, texto: String) = decir(contexto, listOf(texto))

    /** Dice todos los textos seguidos, con una pausa entre uno y otro. */
    fun decir(contexto: Context, nuevos: List<String>) {
        if (nuevos.isEmpty()) return
        val c = contexto.applicationContext
        preparar(c) { textos = nuevos; hablar(c, 0, hayRed(c)) }
    }

    fun probarOtra(contexto: Context) {
        val c = contexto.applicationContext
        preparar(c) {
            if (opciones.size < 2) decir(c, "Este teléfono tiene una sola voz en español.")
            else {
                elegir(c, opciones[(opciones.indexOf(elegido(c)) + 1) % opciones.size].nombre)
                decir(c, "Así suena esta voz. Si le gusta, ya queda elegida.")
            }
        }
    }

    fun callar() { alEstarLista = {}; vuelta++; motor?.stop(); marcar(false) }

    private fun prefs(c: Context) = c.getSharedPreferences("voz", Context.MODE_PRIVATE)
    private fun elegir(c: Context, nombre: String) = prefs(c).edit { putString("hablante", nombre) }
    private fun elegido(c: Context) = prefs(c).getString("hablante", null).let { n -> opciones.firstOrNull { it.nombre == n } } ?: opciones.firstOrNull()
    private fun hayRed(c: Context) = c.getSystemService(ConnectivityManager::class.java).let { it.getNetworkCapabilities(it.activeNetwork) }
        ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true

    private fun preparar(c: Context, listo: () -> Unit) {
        if (lista) { listo(); return }
        alEstarLista = listo
        if (motor != null) return // Se está preparando: hará lo último que se pidió.
        motor = TextToSpeech(c) { estado -> principal.post { iniciar(c, estado) } }
    }

    private fun iniciar(c: Context, estado: Int) {
        val m = motor ?: return
        val idioma = if (estado != TextToSpeech.SUCCESS) null
        else listOf(Locale("es", "AR"), Locale("es", "US"), Locale("es", "ES")).firstOrNull { m.setLanguage(it) >= TextToSpeech.LANG_AVAILABLE }
        disponible = idioma != null
        if (idioma == null) { m.shutdown(); motor = null; alEstarLista = {}; return }
        opciones = hablantes(runCatching { m.voices }.getOrNull().orEmpty()).take(6)
        m.setSpeechRate(0.95f)
        m.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) = siVigente(id) { actual = it }
            override fun onDone(id: String?) = siVigente(id) { if (it == textos.lastIndex) marcar(false) }
            // Si se corta internet, sigue con la voz guardada desde la misma historia.
            @Deprecated("Obligatorio en la clase base")
            override fun onError(id: String?) = siVigente(id) { if (usandoRed) hablar(c, it, false) else marcar(false) }
            override fun onError(id: String?, codigo: Int) = siVigente(id) { if (usandoRed) hablar(c, it, false) else marcar(false) }
        })
        lista = true
        alEstarLista().also { alEstarLista = {} }
    }

    /** Los avisos llegan en otro hilo y pueden ser de algo que ya se frenó: solo valen los de la vuelta en curso. */
    private fun siVigente(id: String?, hacer: (Int) -> Unit) {
        val (v, n) = id?.split(':')?.takeIf { it.size == 2 } ?: return
        principal.post { if (v.toInt() == vuelta) hacer(n.toInt()) }
    }

    private fun hablar(c: Context, desde: Int, conRed: Boolean) {
        val m = motor ?: return
        vuelta++
        m.stop()
        val h = elegido(c)
        val voz = (if (conRed) h?.conRed else null) ?: h?.guardada ?: opciones.firstNotNullOfOrNull { it.guardada }
        usandoRed = voz?.isNetworkConnectionRequired == true
        if (voz != null) m.voice = voz
        marcar(true)
        for (i in desde..textos.lastIndex) {
            m.speak(textos[i], TextToSpeech.QUEUE_ADD, null, "$vuelta:$i")
            if (i < textos.lastIndex) m.playSilentUtterance(1_200, TextToSpeech.QUEUE_ADD, PAUSA)
        }
    }
}

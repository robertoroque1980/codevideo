package ar.caminata.app

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit

/** Las grabaciones son de dominio público o CC0: ver docs/diseno.md. */
enum class Sonido(val nombre: String, val pista: Int?) {
    NADA("Silencio", null), PAJAROS("Pajaritos", R.raw.pajaros), BACH("Violines, Bach", R.raw.bach), CHOPIN("Piano, Chopin", R.raw.chopin)
}

/** Sonido de fondo durante el paseo. Muy bajo, para que se oiga la calle; y todavía más bajo cuando habla la voz. */
object Fondo {
    const val SOLO = .25f
    const val CON_VOZ = .07f
    private val principal = Handler(Looper.getMainLooper())
    private var musica: MediaPlayer? = null
    private var foco: AudioFocusRequest? = null
    private var volumen = 0f
    private var hayVoz = false
    private var enPaseo = false
    var elegido by mutableStateOf(Sonido.NADA)
        private set

    fun empezar(c: Context) { enPaseo = true; elegido = Sonido.entries.firstOrNull { it.name == prefs(c).getString("sonido", null) } ?: Sonido.NADA; poner(c) }
    fun elegir(c: Context, s: Sonido) { prefs(c).edit { putString("sonido", s.name) }; elegido = s; if (enPaseo) poner(c) }
    fun terminar(c: Context) { enPaseo = false; soltar(c) }
    fun voz(habla: Boolean) { hayVoz = habla; principal.removeCallbacks(paso); principal.post(paso) }

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("fondo", Context.MODE_PRIVATE)
    private fun soltar(c: Context) {
        principal.removeCallbacks(paso); musica?.release(); musica = null; volumen = 0f
        foco?.let { c.getSystemService(AudioManager::class.java).abandonAudioFocusRequest(it) }; foco = null
    }
    private fun poner(c: Context) {
        soltar(c)
        val pista = elegido.pista ?: return
        val como = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()
        // Una llamada u otra app con sonido lo calla; al terminar vuelve solo.
        val f = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(como).setWillPauseWhenDucked(false).setOnAudioFocusChangeListener { q ->
            when (q) {
                AudioManager.AUDIOFOCUS_LOSS, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> runCatching { musica?.pause() }
                AudioManager.AUDIOFOCUS_GAIN -> runCatching { musica?.start() }
            }
        }.build()
        if (c.getSystemService(AudioManager::class.java).requestAudioFocus(f) == AudioManager.AUDIOFOCUS_REQUEST_FAILED) return
        foco = f
        musica = runCatching { MediaPlayer.create(c.applicationContext, pista, como, AudioManager.AUDIO_SESSION_ID_GENERATE) }.getOrNull()?.apply { isLooping = true; setVolume(0f, 0f); start() }
        principal.post(paso)
    }
    /** Sube y baja de a poco: nunca de golpe. */
    private val paso = object : Runnable {
        override fun run() {
            val m = musica ?: return
            val meta = if (hayVoz) CON_VOZ else SOLO
            volumen = if (volumen < meta) minOf(meta, volumen + .008f) else maxOf(meta, volumen - .02f)
            runCatching { m.setVolume(volumen, volumen) }
            if (volumen != meta) principal.postDelayed(this, 100)
        }
    }
}

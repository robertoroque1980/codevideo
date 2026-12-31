package ar.caminata.app

import android.content.Context
import androidx.core.content.edit
import ar.caminata.nucleo.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

fun cargarHistorias(contexto: Context): List<HistoriaLocal> {
    val lista = JSONArray(contexto.assets.open("historias_zona.json").bufferedReader().use { it.readText() })
    fun textos(j: JSONObject, n: String) = j.getJSONArray(n).let { a -> (0 until a.length()).map(a::getString) }
    return (0 until lista.length()).map { i ->
        val j = lista.getJSONObject(i)
        HistoriaLocal(
            textos(j, "calles"), if (j.has("desde")) j.getInt("desde") else null, if (j.has("hasta")) j.getInt("hasta") else null, textos(j, "zonas"),
            Hallazgo(
                "local:" + j.getString("id"), Tipo.LOCAL, j.getString("titulo"), j.getString("texto"), j.getString("fuente"),
                j.getString("enlace"), j.getString("dibujo"), aviso = "Basada en la fuente citada. Todavía no la revisó un historiador local.",
            ),
        )
    }
}

/** La misma política que se publica en la web: títulos y párrafos. */
fun cargarPrivacidad(contexto: Context): List<Pair<Boolean, String>> = contexto.assets.open("privacidad.txt").bufferedReader().readLines().filter { it.isNotBlank() }
    .map { it.startsWith("# ") to it.removePrefix("# ").replace("{CONTACTO}", BuildConfig.CONTACTO.ifEmpty { "el correo que figura en la tienda" }) }

/** Datos cortos para acompañar entre historia e historia. Andan sin conexión. */
fun cargarCuriosidades(contexto: Context): List<Hallazgo> = JSONArray(contexto.assets.open("curiosidades.json").bufferedReader().use { it.readText() }).let { a ->
    (0 until a.length()).map { i -> a.getJSONObject(i).let { Hallazgo("dato:" + it.getString("id"), Tipo.DATO, it.getString("titulo"), it.getString("texto"), it.getString("fuente"), it.getString("enlace"), "casa") } }
}

/** Pasos, álbum y recorridos quedan solo en el teléfono. La ficha de registro es lo único que se comparte. */
class Almacen(contexto: Context) {
    private val prefs = contexto.applicationContext.getSharedPreferences("caminata", Context.MODE_PRIVATE)

    private val carpeta = File(contexto.applicationContext.filesDir, "recorridos").apply { mkdirs() }

    var bienvenidaVista: Boolean
        get() = prefs.getBoolean("bienvenida_v3", false)
        set(v) = prefs.edit { putBoolean("bienvenida_v3", v) }

    /** true cuando la persona ya aceptó o dijo "Ahora no": no se le vuelve a preguntar. */
    var registroVisto: Boolean
        get() = prefs.getBoolean("registro_visto", false)
        set(v) = prefs.edit { putBoolean("registro_visto", v) }

    var persona: Persona?
        get() = prefs.getString("persona", null)?.let { t ->
            val j = JSONObject(t)
            Persona(j.getString("id"), j.getString("nombre"), j.getInt("edad"), j.getString("zona"), LocalDate.parse(j.getString("alta")))
        }
        set(p) = prefs.edit {
            putString("persona", p?.let { JSONObject().put("id", it.id).put("nombre", it.nombre).put("edad", it.edad).put("zona", it.zona).put("alta", it.alta.toString()).toString() })
        }
    var registroPendiente: Boolean
        get() = prefs.getBoolean("registro_pendiente", false)
        set(v) = prefs.edit { putBoolean("registro_pendiente", v) }
    var ultimoUsoEnviado: String?
        get() = prefs.getString("registro_uso", null)
        set(v) = prefs.edit { putString("registro_uso", v) }
    var porBorrar: String?
        get() = prefs.getString("registro_borrar", null)
        set(v) = prefs.edit { putString("registro_borrar", v) }

    fun registrarPersona(nombre: String, edad: Int, zona: String, hoy: LocalDate = LocalDate.now()) {
        val antes = persona
        persona = Persona(antes?.id ?: UUID.randomUUID().toString(), nombre, edad, zona, antes?.alta ?: hoy)
        registroPendiente = true
        registroVisto = true
    }
    fun borrarPersona() {
        porBorrar = persona?.id ?: porBorrar
        persona = null; registroPendiente = false; ultimoUsoEnviado = null
    }

    /** Zona del último paseo, redondeada a unos 11 km, para pedir el clima. Sin paseos: zona norte. */
    var zonaClima: Punto
        get() = Punto(prefs.getString("climaLat", null)?.toDouble() ?: -34.5, prefs.getString("climaLon", null)?.toDouble() ?: -58.5)
        set(p) = prefs.edit {
            putString("climaLat", (Math.round(p.lat * 10) / 10.0).toString()); putString("climaLon", (Math.round(p.lon * 10) / 10.0).toString())
        }

    /** Último pronóstico recibido. Si la persona cambió de zona, no cuenta. */
    val pronostico: Pronostico?
        get() = prefs.getString("clima", null)?.takeIf { prefs.getString("climaZona", null) == zonaClima.toString() }?.let { t -> runCatching { ClimaRemoto.interpretar(t, prefs.getLong("climaTomado", 0)) }.getOrNull() }
    fun guardarPronostico(texto: String, zona: Punto, tomado: Long): Pronostico {
        val p = ClimaRemoto.interpretar(texto, tomado) // Si no se entiende, falla acá y no pisa lo guardado.
        prefs.edit { putString("clima", texto); putString("climaZona", zona.toString()); putLong("climaTomado", tomado) }
        return p
    }

    var medida: Medida
        get() = Medida.entries.firstOrNull { it.name == prefs.getString("medida", null) } ?: Medida.COMPLETO
        set(v) = prefs.edit { putString("medida", v.name) }

    /** Lo que ya se dijo entre historias, del más viejo al más nuevo, para no repetir. */
    var dichos: List<String>
        get() = prefs.getString("dichos", null)?.split('\n').orEmpty()
        set(v) = prefs.edit { putString("dichos", v.takeLast(400).joinToString("\n")) }

    /** Lo descubierto, del más nuevo al más viejo. */
    fun album(): List<Hallazgo> {
        val a = JSONArray(prefs.getString("album", "[]"))
        return (0 until a.length()).map { i ->
            val j = a.getJSONObject(i)
            fun op(n: String) = if (j.isNull(n)) null else j.getString(n)
            Hallazgo(
                j.getString("id"), Tipo.valueOf(j.getString("tipo")), j.getString("titulo"), j.getString("texto"), j.getString("fuente"),
                j.getString("enlace"), j.getString("dibujo"), op("foto"), null, op("aviso"),
                if (j.has("lat")) Punto(j.getDouble("lat"), j.getDouble("lon")) else null,
                donde = if (j.has("donde")) j.getString("donde") else null,
            )
        }
    }

    fun guardar(h: Hallazgo) {
        val lista = listOf(h) + album().filter { it.id != h.id }
        val a = JSONArray()
        lista.forEach {
            a.put(JSONObject().put("id", it.id).put("tipo", it.tipo.name).put("titulo", it.titulo).put("texto", it.texto).put("fuente", it.fuente)
                .put("enlace", it.enlace).put("dibujo", it.dibujo).put("foto", it.foto ?: JSONObject.NULL).put("aviso", it.aviso ?: JSONObject.NULL)
                .apply { it.punto?.let { p -> put("lat", p.lat); put("lon", p.lon) }; it.donde?.let { d -> put("donde", d) } })
        }
        prefs.edit { putString("album", a.toString()) }
    }

    /** Suma los pasos nuevos al día de hoy y devuelve cuántos fueron. */
    fun registrar(total: Long, ahoraMs: Long = System.currentTimeMillis(), hoy: LocalDate = LocalDate.now()): Int =
        synchronized(candado) {
            val anterior = if (prefs.contains("lectura")) Lectura(prefs.getLong("lectura", 0), prefs.getLong("momento", 0)) else null
            val nuevos = Pasos.nuevos(anterior, Lectura(total, ahoraMs))
            prefs.edit(commit = true) {
                putLong("lectura", total); putLong("momento", ahoraMs)
                if (nuevos > 0) putInt("dia_$hoy", prefs.getInt("dia_$hoy", 0) + nuevos)
            }
            nuevos
        }

    /** Ajusta el día con pasos que no vinieron del contador del teléfono; negativo para descontar los que ese contador ya trae. */
    fun sumar(n: Int, hoy: LocalDate = LocalDate.now()) = synchronized(candado) {
        prefs.edit(commit = true) { putInt("dia_$hoy", (prefs.getInt("dia_$hoy", 0) + n).coerceAtLeast(0)) }
    }

    fun guardar(r: Recorrido) = runCatching {
        val a = JSONArray(); r.puntos.forEach { a.put(it.lat).put(it.lon) }
        File(carpeta, "${r.id}.json").writeText(JSONObject().put("pasos", r.pasos).put("minutos", r.minutos).put("puntos", a).toString())
    }

    /** Del más viejo al más nuevo; se muestran los últimos 60. */
    fun recorridos(): List<Recorrido> = carpeta.listFiles().orEmpty().sortedBy { it.name }.takeLast(60).mapNotNull { f ->
        runCatching {
            val j = JSONObject(f.readText()); val a = j.getJSONArray("puntos")
            Recorrido(f.nameWithoutExtension.toLong(), j.getInt("pasos"), j.getInt("minutos"), (0 until a.length() step 2).map { Punto(a.getDouble(it), a.getDouble(it + 1)) })
        }.getOrNull()
    }

    fun pasosPorDia(): Map<LocalDate, Int> = prefs.all
        .filterKeys { it.startsWith("dia_") }
        .map { (k, v) -> LocalDate.parse(k.removePrefix("dia_")) to v as Int }.toMap()

    private companion object { val candado = Any() }
}

/**
 * El pronóstico de hoy y mañana, tal como llegó. Se guarda en el teléfono: el consejo se recalcula solo
 * al pasar las horas, sin volver a pedirlo ni gastar datos.
 */
data class Pronostico(val tomado: Long, val ahora: HoraClima?, val nubes: Int?, val horas: Map<LocalDate, List<HoraClima>>) {
    fun estado(momento: LocalDateTime, milisegundos: Long): EstadoClima {
        val edad = (milisegundos - tomado) / 60_000
        if (edad !in -5..ClimaRemoto.SIRVE) return EstadoClima.SinDatos
        val hora = momento.hour; val hoy = horas[momento.toLocalDate()].orEmpty(); val manana = horas[momento.toLocalDate().plusDays(1)].orEmpty()
        val previsto = hoy.firstOrNull { it.hora == hora } ?: return EstadoClima.SinDatos
        // El dato del momento es mejor que el previsto para la hora, pero envejece rápido.
        val fresco = ahora != null && edad <= 45
        val actual = if (fresco) ahora!!.copy(hora = hora, probLluvia = previsto.probLluvia, uv = previsto.uv) else previsto
        val consejo = Clima.aconsejar(hoy.map { if (it.hora == hora) actual else it }, hora, manana) ?: return EstadoClima.SinDatos
        return EstadoClima.Listo(consejo, actual, Clima.lluviaProxima(hoy, hora, manana) ?: 0, hora, if (fresco) nubes else null, tomado, viejo = edad > 90)
    }
}

/** Open-Meteo. Se consulta con la zona redondeada a unos 11 km. */
object ClimaRemoto {
    /** Minutos: cada cuánto se renueva, y hasta cuándo sirve lo guardado si no hay señal. */
    const val RENUEVA = 30L
    const val SIRVE = 12 * 60L
    private val campos = listOf("temperature_2m", "apparent_temperature", "precipitation_probability", "wind_gusts_10m", "uv_index", "weather_code")

    fun direccion(p: Punto) = "https://api.open-meteo.com/v1/forecast?latitude=${p.lat}&longitude=${p.lon}&forecast_days=2&timezone=auto" +
        "&current=temperature_2m,apparent_temperature,weather_code,cloud_cover,wind_gusts_10m&hourly=" + campos.joinToString(",")

    /** Si falla, espera 1, 2, 4, 8, 16 y 30 minutos: vuelve pronto sin insistirle a un servicio gratuito. */
    fun espera(fallas: Int) = if (fallas == 0) 0L else minOf(1L shl (fallas - 1).coerceAtMost(5), RENUEVA)
    fun conviene(p: Pronostico?, ahora: Long, fallas: Int, ultimoIntento: Long) =
        (p == null || ahora - p.tomado >= RENUEVA * 60_000 || ahora < p.tomado) && ahora - ultimoIntento >= espera(fallas) * 60_000

    fun interpretar(texto: String, tomado: Long): Pronostico {
        val j = JSONObject(texto); val h = j.getJSONObject("hourly")
        fun col(n: String) = h.getJSONArray(n)
        val cuando = col("time")
        val horas = (0 until cuando.length()).mapNotNull { i ->
            // Una hora con datos faltantes se descarta: no se completa con ceros.
            if (campos.any { col(it).isNull(i) }) return@mapNotNull null
            LocalDate.parse(cuando.getString(i).take(10)) to HoraClima(
                cuando.getString(i).substring(11, 13).toInt(), col(campos[0]).getDouble(i), col(campos[1]).getDouble(i),
                col(campos[2]).getInt(i), col(campos[3]).getDouble(i), col(campos[4]).getDouble(i), col(campos[5]).getInt(i),
            )
        }.groupBy({ it.first }, { it.second })
        val a = j.optJSONObject("current")?.takeIf { c -> listOf("temperature_2m", "apparent_temperature", "wind_gusts_10m", "weather_code").none(c::isNull) }
        return Pronostico(
            tomado, a?.let { HoraClima(0, it.getDouble("temperature_2m"), it.getDouble("apparent_temperature"), 0, it.getDouble("wind_gusts_10m"), 0.0, it.getInt("weather_code")) },
            a?.takeUnless { it.isNull("cloud_cover") }?.getInt("cloud_cover"), horas,
        )
    }
}

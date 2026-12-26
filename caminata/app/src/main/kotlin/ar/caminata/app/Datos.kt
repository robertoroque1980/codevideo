package ar.caminata.app

import android.content.Context
import androidx.core.content.edit
import ar.caminata.nucleo.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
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
                j.getString("enlace"), j.getString("dibujo"), aviso = "Versión de prueba: falta la revisión final de esta historia.",
            ),
        )
    }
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
            )
        }
    }

    fun guardar(h: Hallazgo) {
        val lista = listOf(h) + album().filter { it.id != h.id }
        val a = JSONArray()
        lista.forEach {
            a.put(JSONObject().put("id", it.id).put("tipo", it.tipo.name).put("titulo", it.titulo).put("texto", it.texto).put("fuente", it.fuente)
                .put("enlace", it.enlace).put("dibujo", it.dibujo).put("foto", it.foto ?: JSONObject.NULL).put("aviso", it.aviso ?: JSONObject.NULL)
                .apply { it.punto?.let { p -> put("lat", p.lat); put("lon", p.lon) } })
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

/** Open-Meteo. Se consulta con la zona redondeada a unos 11 km. */
object ClimaRemoto {
    fun traer(lat: Double, lon: Double): List<HoraClima> {
        val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&forecast_days=1" +
            "&timezone=America%2FArgentina%2FBuenos_Aires" +
            "&hourly=temperature_2m,apparent_temperature,precipitation_probability,wind_gusts_10m,uv_index,weather_code"
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000; c.readTimeout = 10_000
        try { return interpretar(c.inputStream.bufferedReader().use { it.readText() }) } finally { c.disconnect() }
    }

    fun interpretar(texto: String): List<HoraClima> {
        val h = JSONObject(texto).getJSONObject("hourly")
        fun col(n: String) = h.getJSONArray(n)
        val horas = col("time")
        return (0 until horas.length()).mapNotNull { i ->
            // Una hora con datos faltantes se descarta: no se completa con ceros.
            val campos = listOf("temperature_2m", "apparent_temperature", "precipitation_probability", "wind_gusts_10m", "uv_index", "weather_code")
            if (campos.any { col(it).isNull(i) }) return@mapNotNull null
            HoraClima(
                horas.getString(i).substring(11, 13).toInt(), col(campos[0]).getDouble(i), col(campos[1]).getDouble(i),
                col(campos[2]).getInt(i), col(campos[3]).getDouble(i), col(campos[4]).getDouble(i), col(campos[5]).getInt(i),
            )
        }
    }
}

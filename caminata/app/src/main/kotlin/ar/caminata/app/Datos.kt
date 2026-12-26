package ar.caminata.app

import android.content.Context
import androidx.core.content.edit
import ar.caminata.nucleo.*
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

data class PaseoGuiado(val nombre: String, val zona: String, val climaLat: Double, val climaLon: Double, val paradas: List<Parada>)

fun cargarPaseo(contexto: Context): PaseoGuiado {
    val j = JSONObject(contexto.assets.open("paseo_olivos.json").bufferedReader().use { it.readText() })
    val lista = j.getJSONArray("paradas")
    return PaseoGuiado(
        j.getString("nombre"), j.getString("zona"), j.getDouble("climaLat"), j.getDouble("climaLon"),
        (0 until lista.length()).map { i ->
            val p = lista.getJSONObject(i)
            Parada(
                p.getString("id"), p.getString("nombre"), p.getString("dibujo"), p.getString("historia"),
                p.getString("fuente"), p.getString("enlace"), p.getBoolean("verificada"),
                if (p.isNull("lat") || p.isNull("lon")) null else Punto(p.getDouble("lat"), p.getDouble("lon")),
            )
        },
    )
}

/** Todo queda en el teléfono: sin cuenta, sin servidor propio, sin copia en la nube. */
class Almacen(contexto: Context) {
    private val prefs = contexto.applicationContext.getSharedPreferences("caminata", Context.MODE_PRIVATE)

    var bienvenidaVista: Boolean
        get() = prefs.getBoolean("bienvenida", false)
        set(v) = prefs.edit { putBoolean("bienvenida", v) }

    var visitadas: Set<String>
        get() = prefs.getStringSet("visitadas", emptySet())!!.toSet()
        set(v) = prefs.edit { putStringSet("visitadas", v) }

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

    fun pasosPorDia(): Map<LocalDate, Int> = prefs.all
        .filterKeys { it.startsWith("dia_") }
        .map { (k, v) -> LocalDate.parse(k.removePrefix("dia_")) to v as Int }.toMap()

    private companion object { val candado = Any() }
}

/** Open-Meteo. Se consulta con el centro del barrio, nunca con la ubicación de la persona. */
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

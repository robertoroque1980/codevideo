package ar.caminata.app

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

/** Lo único que se comparte, y solo si la persona acepta. `alta` es el día en que se registró. */
data class Persona(val id: String, val nombre: String, val edad: Int, val zona: String, val alta: LocalDate)

/**
 * Registro mínimo en Firestore. El teléfono puede escribir su propia ficha pero no leer ninguna:
 * eso lo hacen cumplir las reglas de `registro/firestore.rules`.
 */
object Registro {
    // Salen de registro/firebase.properties. Vacíos = el registro no aparece en la app.
    private const val PROYECTO = BuildConfig.PROYECTO
    private const val CLAVE = BuildConfig.CLAVE
    const val VERSION = BuildConfig.VERSION_NAME
    val activo get() = PROYECTO.isNotEmpty() && CLAVE.isNotEmpty()

    /** Manda lo que falte. Sin conexión queda pendiente para la próxima vez que se abra la app. */
    fun sincronizar(
        a: Almacen, hoy: LocalDate = LocalDate.now(), proyecto: String = PROYECTO,
        enviar: (String) -> Int = { publicar(it) },
    ) {
        val base = "projects/$proyecto/databases/(default)/documents/personas/"
        a.porBorrar?.let { id ->
            if (enviar(escritura(JSONObject().put("delete", base + id))) != 200) return
            a.porBorrar = null
        }
        val p = a.persona ?: return
        if (a.registroPendiente) {
            val ficha = JSONObject().put("update", JSONObject().put("name", base + p.id).put("fields", campos(p, hoy)))
            if (enviar(escritura(ficha)) == 200) { a.registroPendiente = false; a.ultimoUsoEnviado = hoy.toString() }
        } else if (a.ultimoUsoEnviado != hoy.toString()) {
            val uso = JSONObject()
                .put("update", JSONObject().put("name", base + p.id).put("fields", campos(p, hoy)))
                .put("updateMask", JSONObject().put("fieldPaths", JSONArray(listOf("ultimoUso", "version"))))
                .put("currentDocument", JSONObject().put("exists", true))
            // 403 o 404: la ficha se borró desde el panel. No se vuelve a crear ni se insiste en el día.
            if (enviar(escritura(uso)) in listOf(200, 403, 404)) a.ultimoUsoEnviado = hoy.toString()
        }
    }

    private fun escritura(w: JSONObject) = JSONObject().put("writes", JSONArray().put(w)).toString()

    private fun campos(p: Persona, hoy: LocalDate): JSONObject {
        fun t(s: String) = JSONObject().put("stringValue", s)
        return JSONObject().put("nombre", t(p.nombre)).put("edad", JSONObject().put("integerValue", p.edad.toString()))
            .put("zona", t(p.zona)).put("alta", t(p.alta.toString())).put("ultimoUso", t(hoy.toString())).put("version", t(VERSION))
    }

    private fun publicar(cuerpo: String): Int {
        val c = URL("https://firestore.googleapis.com/v1/projects/$PROYECTO/databases/(default)/documents:commit?key=$CLAVE")
            .openConnection() as HttpURLConnection
        c.connectTimeout = 8_000; c.readTimeout = 12_000; c.doOutput = true
        c.setRequestProperty("Content-Type", "application/json")
        return try { c.outputStream.use { it.write(cuerpo.toByteArray()) }; c.responseCode } catch (_: IOException) { 0 } finally { c.disconnect() }
    }
}

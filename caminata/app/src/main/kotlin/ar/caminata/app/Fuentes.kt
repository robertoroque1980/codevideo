package ar.caminata.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.location.Geocoder
import ar.caminata.nucleo.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.Future

private fun cod(s: String) = URLEncoder.encode(s, "UTF-8")

internal fun bajar(url: String, cuerpo: String? = null): ByteArray {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = 8_000; c.readTimeout = 12_000
    c.setRequestProperty("User-Agent", "Andares/${Registro.VERSION} (Android; app sin fines de lucro)")
    try {
        if (cuerpo != null) { c.doOutput = true; c.outputStream.use { it.write(cuerpo.toByteArray()) } }
        if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
        return c.inputStream.use { it.readBytes() }
    } finally { c.disconnect() }
}

/** La calle, según el servicio de ubicación de Google que ya trae el teléfono. No necesita clave ni pago. */
object Calle {
    @Suppress("DEPRECATION") // La versión nueva solo existe desde Android 13.
    fun averiguar(contexto: Context, p: Punto): Lugar? {
        if (!Geocoder.isPresent()) return null
        val d = Geocoder(contexto, Locale("es", "AR")).getFromLocation(p.lat, p.lon, 1)?.firstOrNull() ?: return null
        return Lugar(
            d.thoroughfare, d.subThoroughfare?.takeWhile(Char::isDigit)?.toIntOrNull(),
            listOfNotNull(d.subLocality, d.locality, d.subAdminArea),
        )
    }
}

object Wikipedia {
    private const val API = "https://es.wikipedia.org/w/api.php?action=query&format=json&formatversion=2&redirects=1" +
        "&prop=extracts%7Ccoordinates%7Cpageimages%7Cpageprops%7Cinfo&exintro=1&explaintext=1&exlimit=20&colimit=20" +
        "&piprop=thumbnail&pithumbsize=900&pilimit=20&ppprop=disambiguation&inprop=url"

    fun cerca(p: Punto, radio: Int): List<Hallazgo> = interpretar(
        String(bajar("$API&generator=geosearch&ggscoord=${p.lat}%7C${p.lon}&ggsradius=$radio&ggslimit=15")), Tipo.LUGAR, p)

    /** Artículo con ese título exacto (o su redirección). */
    fun titulo(t: String, tipo: Tipo): Hallazgo? = interpretar(String(bajar("$API&titles=${cod(t)}")), tipo, null).firstOrNull()

    /** A quién recuerda cada calle, todas en un solo pedido. La clave es el nombre de la calle, en llano. */
    fun nombres(calles: List<String>): Map<String, Hallazgo> {
        val t = calles.map(Explorar::nombrePropio).filter { it.length > 3 }.distinct().take(20)
        return if (t.isEmpty()) emptyMap() else deNombres(String(bajar("$API&titles=" + t.joinToString("%7C") { cod(it) })), t)
    }
    fun deNombres(json: String, pedidos: List<String>): Map<String, Hallazgo> {
        val q = JSONObject(json).optJSONObject("query") ?: return emptyMap()
        // Wikipedia responde con el título final: hay que seguir los cambios desde el que se pidió.
        val pasos = listOf("normalized", "redirects").map { n -> q.optJSONArray(n).let { a -> (0 until (a?.length() ?: 0)).associate { i -> a!!.getJSONObject(i).let { it.getString("from") to it.getString("to") } } } }
        val porTitulo = interpretar(json, Tipo.CALLE, null).associateBy { it.titulo }
        return pedidos.mapNotNull { p -> porTitulo[pasos.fold(p) { t, m -> m[t] ?: t }]?.let { Compania.clave(p) to it } }.toMap()
    }

    /** El resto del artículo, en datos cortos. */
    fun masDe(h: Hallazgo): List<Hallazgo> {
        val j = JSONObject(String(bajar("https://es.wikipedia.org/w/api.php?action=query&format=json&formatversion=2&redirects=1&prop=extracts&explaintext=1&exsectionformat=wiki&titles=${cod(h.titulo)}")))
        val texto = j.optJSONObject("query")?.optJSONArray("pages")?.optJSONObject(0)?.optString("extract").orEmpty()
        return Compania.partes(texto).mapIndexed { i, t -> h.copy(id = "${h.id}#$i:${t.hashCode()}", texto = t, foto = null, punto = null, aviso = null) }
    }

    /** Efemérides del día: se piden una vez y quedan guardadas hasta mañana. */
    fun efemerides(contexto: Context, hoy: java.time.LocalDate): List<Hallazgo> {
        val f = File(contexto.cacheDir, "efemerides-$hoy.json")
        if (!f.exists()) {
            val b = bajar("https://es.wikipedia.org/api/rest_v1/feed/onthisday/events/%02d/%02d".format(Locale.US, hoy.monthValue, hoy.dayOfMonth))
            contexto.cacheDir.listFiles { x -> x.name.startsWith("efemerides-") }?.forEach { it.delete() }
            f.writeBytes(b)
        }
        return runCatching { deEfemerides(f.readText(), hoy) }.getOrElse { f.delete(); emptyList() }
    }
    fun deEfemerides(json: String, hoy: java.time.LocalDate): List<Hallazgo> {
        val a = JSONObject(json).getJSONArray("events")
        return Compania.efemerides((0 until a.length()).map { i ->
            val e = a.getJSONObject(i); val t = Compania.recortar(e.getString("text")).replaceFirstChar(Char::lowercase)
            Hallazgo("dia:${hoy.monthValue}-${hoy.dayOfMonth}:${t.hashCode()}", Tipo.DATO, e.optInt("year").toString(), t, "Wikipedia", "https://es.wikipedia.org/wiki/${hoy.dayOfMonth}_de_${MESES[hoy.monthValue - 1]}", "casa")
        })
    }
    private val MESES = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")

    fun interpretar(json: String, tipo: Tipo, aca: Punto?): List<Hallazgo> {
        val paginas = JSONObject(json).optJSONObject("query")?.optJSONArray("pages") ?: return emptyList()
        return (0 until paginas.length()).mapNotNull { i ->
            val j = paginas.getJSONObject(i)
            val texto = j.optString("extract")
            if (j.has("missing") || texto.isBlank() || j.optJSONObject("pageprops")?.has("disambiguation") == true) return@mapNotNull null
            if (tipo == Tipo.CALLE && !Explorar.esDelPais(texto)) return@mapNotNull null
            val co = j.optJSONArray("coordinates")?.optJSONObject(0)
            Hallazgo(
                "wiki:" + j.getInt("pageid"), tipo, j.getString("title"), Explorar.recortar(texto), "Wikipedia",
                j.optString("fullurl").ifBlank { "https://es.wikipedia.org/?curid=${j.getInt("pageid")}" },
                when (tipo) { Tipo.ARBOL -> "arboles"; Tipo.CALLE -> "cartel"; else -> "casa" },
                j.optJSONObject("thumbnail")?.optString("source"),
                if (aca != null && co != null) Explorar.metros(aca, Punto(co.getDouble("lat"), co.getDouble("lon"))).toInt() else null,
                if (tipo == Tipo.CALLE) "La calle lleva este mismo nombre. Es el origen más probable, no uno confirmado." else null,
                if (aca != null && co != null) Punto(co.getDouble("lat"), co.getDouble("lon")) else null,
            )
        }
    }
}

/** Árboles, edificios con arquitecto o fecha, y origen de nombres que cargaron los vecinos en OpenStreetMap. */
object MapaAbierto {
    data class Dato(val hallazgo: Hallazgo?, val articulo: String?, val tipo: Tipo, val punto: Punto? = null, val calle: String? = null)

    fun cerca(p: Punto): List<Dato> {
        val a = "${p.lat},${p.lon}"
        val q = "[out:json][timeout:10];(node(around:60,$a)[natural=tree][~\"^(species|genus)$\"~\".\"];" +
            "nwr(around:120,$a)[name][historic];nwr(around:120,$a)[name][architect];nwr(around:120,$a)[name][heritage];" +
            "way(around:25,$a)[highway][name][\"name:etymology\"];);out tags center 40;"
        return interpretar(String(bajar("https://overpass-api.de/api/interpreter", "data=" + cod(q))), p)
    }

    const val RADIO_CALLES = 500

    /** El trazado de las calles de alrededor: con eso se sabe por cuál va, dónde doblar y de qué lado queda cada cosa. */
    fun calles(p: Punto): List<Via> = trazado(String(bajar("https://overpass-api.de/api/interpreter", "data=" + cod(
        "[out:json][timeout:10];way(around:$RADIO_CALLES,${p.lat},${p.lon})[highway~\"^(trunk|primary|secondary|tertiary|residential|unclassified|living_street|pedestrian)$\"][name];out geom;"))))

    fun trazado(json: String): List<Via> {
        val es = JSONObject(json).getJSONArray("elements")
        return (0 until es.length()).mapNotNull { i ->
            val e = es.getJSONObject(i); val g = e.optJSONArray("geometry") ?: return@mapNotNull null
            val nombre = e.optJSONObject("tags")?.optString("name")?.ifBlank { null } ?: return@mapNotNull null
            Via(nombre, (0 until g.length()).mapNotNull { k -> g.optJSONObject(k)?.let { Punto(it.getDouble("lat"), it.getDouble("lon")) } })
        }.filter { it.puntos.size > 1 }
    }

    fun interpretar(json: String, aca: Punto): List<Dato> {
        val es: JSONArray = JSONObject(json).getJSONArray("elements")
        val especies = mutableSetOf<String>()
        return (0 until es.length()).mapNotNull { i ->
            val e = es.getJSONObject(i)
            val t = e.optJSONObject("tags") ?: return@mapNotNull null
            fun tag(n: String) = t.optString(n).ifBlank { null }
            val enlace = "https://www.openstreetmap.org/${e.getString("type")}/${e.getLong("id")}"
            val lat = if (e.has("lat")) e.getDouble("lat") else e.optJSONObject("center")?.optDouble("lat")
            val lon = if (e.has("lon")) e.getDouble("lon") else e.optJSONObject("center")?.optDouble("lon")
            val punto = if (lat != null && lon != null) Punto(lat, lon) else null
            if (tag("natural") == "tree") {
                val especie = tag("species") ?: tag("genus") ?: return@mapNotNull null
                return@mapNotNull if (especies.add(especie)) Dato(null, especie, Tipo.ARBOL, punto) else null
            }
            val nombre = tag("name") ?: return@mapNotNull null
            if (tag("highway") != null) {
                val origen = tag("name:etymology") ?: return@mapNotNull null
                return@mapNotNull Dato(Hallazgo("osm:calle:$nombre", Tipo.CALLE, nombre, "Según el mapa que arman los vecinos, esta calle se llama así por $origen.", "OpenStreetMap", enlace, "cartel", calle = nombre), origen, Tipo.CALLE, calle = nombre)
            }
            val wiki = tag("wikipedia")?.takeIf { it.startsWith("es:") }?.removePrefix("es:")
            val detalles = listOfNotNull(
                tag("architect")?.let { "Lo proyectó $it." },
                tag("start_date")?.take(4)?.takeIf { a -> a.all(Char::isDigit) }?.let { "Es de $it." },
                tag("heritage")?.let { "Está registrado como patrimonio." },
            )
            if (detalles.isEmpty() && wiki == null) return@mapNotNull null
            val h = if (detalles.isEmpty()) null else Hallazgo("osm:${e.getLong("id")}", Tipo.LUGAR, nombre, "En el mapa que arman los vecinos figura $nombre. " + detalles.joinToString(" "), "OpenStreetMap", enlace, "casa", metros = punto?.let { Explorar.metros(aca, it).toInt() }, punto = punto)
            Dato(h, wiki, Tipo.LUGAR, punto)
        }
    }
}

data class Resultado(val lugar: Lugar?, val hallazgos: List<Hallazgo>, val huboRed: Boolean, val vias: List<Via>)

/** Junta las fuentes a la vez. Si una falla, las demás igual sirven. */
object Buscador {
    private const val METROS_ENTRE_TRAZADOS = 200.0
    private val hilos = Executors.newFixedThreadPool(5)
    private fun <T> Future<T>.oNada(): T? = runCatching { get() }.getOrNull()
    private var vias: List<Via> = emptyList()
    private var centro: Punto? = null
    private val direcciones = java.util.concurrent.ConcurrentHashMap<String, Lugar>()

    /** `lejos`: la persona preguntó y a la vuelta no hay nada, así que se mira hasta 1.500 metros. Sola, la app no habla de lo que está lejos. */
    fun buscar(contexto: Context, historias: List<HistoriaLocal>, donde: Punto, rumbo: Double?, contados: Set<String>, lejos: Boolean): Resultado {
        val p = Explorar.redondear(donde)
        val fLugar = hilos.submit(Callable { Calle.averiguar(contexto, p) })
        val fWiki = hilos.submit(Callable { Wikipedia.cerca(p, 500) })
        val fMapa = hilos.submit(Callable { MapaAbierto.cerca(p) })
        // Las calles no cambian: se piden de nuevo recién cuando se alejó del centro de lo que ya tiene.
        if (centro?.let { Explorar.metros(it, p) < METROS_ENTRE_TRAZADOS } != true)
            hilos.submit(Callable { MapaAbierto.calles(p) }).oNada()?.takeIf { it.isNotEmpty() }?.let { vias = it; centro = p }
        val aMano = if (centro?.let { Explorar.metros(it, p) < MapaAbierto.RADIO_CALLES } == true) vias else emptyList()
        val google = fLugar.oNada()
        val calle = Guia.calleEn(donde, rumbo, aMano, null) ?: google?.calle
        // En una esquina el teléfono puede dar la altura de la otra calle: esa no sirve.
        val lugar = if (google == null && calle == null) null else Lugar(calle, google?.numero?.takeIf { Guia.misma(google.calle, calle) }, google?.zonas.orEmpty())
        val wiki = fWiki.oNada()
        val mapa = fMapa.oNada()
        val nombre = calle?.let(Explorar::nombrePropio)?.takeIf { it.length > 3 }
        val conArticulo = mapa.orEmpty().filter { it.articulo != null }.distinctBy { it.articulo }.take(4)
        val extra = conArticulo.map { d -> hilos.submit(Callable { Wikipedia.titulo(d.articulo!!, d.tipo)?.copy(punto = d.punto, calle = d.calle) }) } +
            listOfNotNull(nombre?.let { n -> hilos.submit(Callable { Wikipedia.titulo(n, Tipo.CALLE)?.copy(calle = calle) }) })
        fun ordenar(hs: List<Hallazgo>) = Explorar.ordenar(hs.map { Explorar.clasificar(it, calle) }, contados)
        val todos = (lugar?.let { Explorar.locales(historias, it) } ?: emptyList()) + wiki.orEmpty() +
            mapa.orEmpty().mapNotNull { it.hallazgo } + extra.mapNotNull { it.oNada() }
        val nuevos = ordenar(todos).ifEmpty {
            if (!lejos || wiki == null) emptyList() else ordenar(hilos.submit(Callable { Wikipedia.cerca(p, 1500) }).oNada().orEmpty())
        }
        return Resultado(lugar, conDireccion(contexto, nuevos), google != null || wiki != null || mapa != null, aMano)
    }

    /** La calle y la altura de los lugares más cercanos, para poder decir dónde quedan. */
    private fun conDireccion(contexto: Context, hs: List<Hallazgo>): List<Hallazgo> {
        val faltan = hs.filter { it.tipo == Tipo.LUGAR && it.punto != null && !direcciones.containsKey(it.id) }.take(8)
        faltan.map { h -> hilos.submit(Callable { Calle.averiguar(contexto, h.punto!!)?.let { direcciones[h.id] = it } }) }.forEach { it.oNada() }
        return hs.map { h -> direcciones[h.id]?.takeIf { h.tipo == Tipo.LUGAR }?.let { h.copy(calle = it.calle, altura = it.numero) } ?: h }
    }
}

object Fotos {
    /** Foto libre de Wikimedia, guardada para que el álbum funcione sin conexión. */
    fun traer(contexto: Context, url: String): Bitmap? = runCatching {
        val f = File(File(contexto.filesDir, "fotos").apply { mkdirs() }, url.hashCode().toUInt().toString(16))
        if (!f.exists()) f.writeBytes(bajar(url))
        BitmapFactory.decodeFile(f.path) ?: run { f.delete(); null }
    }.getOrNull()
}

package ar.caminata.nucleo

import kotlin.math.*

/** Un tramo de calle con su trazado, en orden. Dos calles se cruzan donde comparten un punto. */
data class Via(val nombre: String, val puntos: List<Punto>)

/** Dónde está la persona en este momento y hacia dónde va. `rumbo` en grados desde el norte; null hasta que camina un poco. */
data class Aqui(val punto: Punto, val rumbo: Double?, val calle: String?, val altura: Int?)

enum class Donde { ACA, ADELANTE, ATRAS, CERCA }

/** `frase` siempre dice primero dónde: "Más adelante, a dos cuadras, sobre la avenida Maipú…". */
data class Ubicacion(val donde: Donde, val metros: Int, val frase: String, val desvio: Desvio? = null)

/** Para llegar hay que doblar: cuánto falta hasta la esquina, para qué lado, por qué calle y cuánto se camina por ella. */
data class Desvio(val falta: Double, val giro: String, val calle: String, val metros: Double, val altura: String?, val lado: String?)

/** Un lugar que vale desviarse. `otras`: cuántas cosas más hay a su alrededor. */
data class Invitacion(val hallazgo: Hallazgo, val desvio: Desvio, val otras: Int)

/** Hacia dónde camina, según lo andado. El GPS quieto salta solo: hace falta avanzar de verdad para cambiar de rumbo. */
class Marcha {
    private var huella = listOf<Punto>()
    var rumbo: Double? = null
        private set

    fun agregar(p: Punto, precision: Double) {
        val i = huella.indexOfLast { Explorar.metros(it, p) >= maxOf(AVANCE, precision) }
        if (i >= 0) { rumbo = Guia.rumbo(huella[i], p); huella = huella.drop(i) }
        if (huella.isEmpty() || Explorar.metros(huella.last(), p) >= 5) huella = (huella + p).takeLast(40)
    }
    private companion object { const val AVANCE = 20.0 }
}

/** Convierte un punto del mapa en indicaciones para alguien que va caminando. */
object Guia {
    /** Está pasando por el lugar: casi enfrente, o apenas lo pasó mientras la voz terminaba otra cosa. */
    private const val AL_LADO = 60
    private const val POR_LLEGAR = 35.0
    /** Con más de estas cosas esperando, se espacian menos las historias y vale proponer un desvío. */
    const val MUCHAS = 3
    const val METROS_ENTRE_INVITACIONES = 300.0
    private const val ACUMULA = 500
    private const val DESVIO_MAXIMO = 400.0
    private const val METROS_SI_HAY_MUCHAS = 40.0
    private const val DE_LA_CALLE = 35.0

    private data class V(val x: Double, val y: Double) {
        operator fun minus(o: V) = V(x - o.x, y - o.y)
        operator fun times(k: Double) = V(x * k, y * k)
        val largo get() = hypot(x, y)
        fun por(o: V) = x * o.x + y * o.y
        /** Positivo si `o` queda a la izquierda de este sentido. */
        fun cruz(o: V) = x * o.y - y * o.x
        fun unidad() = largo.let { if (it < 1e-9) V(0.0, 0.0) else V(x / it, y / it) }
    }
    private fun plano(p: Punto, o: Punto) = V(Math.toRadians(p.lon - o.lon) * cos(Math.toRadians(o.lat)) * 6_371_000.0, Math.toRadians(p.lat - o.lat) * 6_371_000.0)
    private fun sentido(grados: Double) = Math.toRadians(grados).let { V(sin(it), cos(it)) }

    fun rumbo(a: Punto, b: Punto): Double = plano(b, a).let { (Math.toDegrees(atan2(it.x, it.y)) + 360) % 360 }

    /** El punto más cercano de una calle, a qué distancia queda y cómo corre la calle ahí. */
    private class Eje(val via: Via, val pie: V, val metros: Double, val sentido: V)
    private fun eje(via: Via, p: Punto, o: Punto): Eje? = via.puntos.zipWithNext().mapNotNull { (a, b) ->
        val va = plano(a, o); val d = plano(b, o) - va; val vp = plano(p, o)
        if (d.largo < .5) return@mapNotNull null
        val k = ((vp - va).por(d) / d.por(d)).coerceIn(0.0, 1.0)
        val pie = V(va.x + d.x * k, va.y + d.y * k)
        Eje(via, pie, (vp - pie).largo, d.unidad())
    }.minByOrNull { it.metros }

    fun misma(a: String?, b: String?) = a != null && b != null && clave(a) == clave(b)
    private fun clave(calle: String) = Explorar.llano(Explorar.nombrePropio(calle).ifBlank { calle })

    /** La calle por la que va. En una esquina hay dos igual de cerca: gana la que corre en el sentido en que camina. */
    fun calleEn(p: Punto, rumbo: Double?, vias: List<Via>, anterior: String?): String? = vias.mapNotNull { eje(it, p, p) }
        .filter { it.metros <= DE_LA_CALLE }
        .minByOrNull { e -> e.metros + (if (rumbo == null) 0.0 else (1 - abs(e.sentido.por(sentido(rumbo)))) * 25) - if (misma(e.via.nombre, anterior)) 5 else 0 }
        ?.via?.nombre

    /** Entre qué esquinas está. Una esquina es un punto que su calle comparte con otra. Null si falta el trazado o el rumbo. */
    fun cuadra(aqui: Aqui, vias: List<Via>): Cuadra? {
        val o = aqui.punto; val g = aqui.rumbo?.let(::sentido) ?: return null
        val mia = vias.filter { misma(it.nombre, aqui.calle) }
        val s = mia.mapNotNull { eje(it, o, o) }.minByOrNull { it.metros }?.takeIf { it.metros <= DE_LA_CALLE }?.sentido?.takeIf { abs(it.por(g)) > .7 } ?: return null
        val voy = if (s.por(g) >= 0) s else s * -1.0
        val propios = mia.flatMap { it.puntos }.toSet()
        val esquinas = vias.filter { !misma(it.nombre, aqui.calle) }.flatMap { v -> v.puntos.filter { it in propios }.map { v.nombre to plano(it, o) } }
            .filter { (_, v) -> abs(voy.cruz(v)) < 40 && v.largo < 400 }.map { (n, v) -> Triple(n, voy.por(v), v) }
        val sigue = esquinas.filter { it.second > 0 }.minByOrNull { it.second }
        val antes = esquinas.filter { it.second <= 0 }.maxByOrNull { it.second }
        if (sigue == null && antes == null) return null
        // Vale igual en los dos sentidos: volver por la misma cuadra no es una cuadra nueva.
        return Cuadra("${clave(aqui.calle!!)}/${listOf(antes, sigue).map { it?.first.orEmpty() }.sorted().joinToString("-")}", antes?.second?.let { -it }, sigue?.second, sigue?.first)
    }

    /** "Av. Maipú" → "la avenida Maipú"; "Roque Sáenz Peña" → "la calle Roque Sáenz Peña". */
    fun nombrar(calle: String): String {
        val (tipo, resto) = calle.trim().split(Regex("[. ]+"), 2).let { it[0] to it.getOrNull(1).orEmpty() }
        if (resto.isBlank()) return "la calle $calle"
        return when (Explorar.llano(tipo)) {
            "av", "avda", "avenida" -> "la avenida $resto"; "calle" -> "la calle $resto"; "diagonal" -> "la diagonal $resto"
            "pasaje", "pje" -> "el pasaje $resto"; "boulevard", "bulevar", "blvd", "bv" -> "el bulevar $resto"; "paseo" -> "el paseo $resto"
            else -> "la calle ${calle.trim()}"
        }
    }
    private fun porCien(altura: Int?) = altura?.takeIf { it >= 100 }?.let { "a la altura del ${it / 100 * 100}" }
    fun direccion(calle: String, altura: Int?) = listOfNotNull("Sobre ${nombrar(calle)}", porCien(altura)).joinToString(", ")

    private val NUMEROS = listOf("dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho", "nueve", "diez", "once", "doce", "trece", "catorce", "quince")
    fun cuadras(metros: Double): String = when {
        metros < 75 -> "media cuadra"; metros < 150 -> "una cuadra"
        else -> "${NUMEROS[((metros / 100).roundToInt() - 2).coerceIn(0, NUMEROS.lastIndex)]} cuadras"
    }
    private fun lado(sentido: V, hacia: V, minimo: Double) = sentido.cruz(hacia).let { if (abs(it) < minimo) null else if (it > 0) "a su izquierda" else "a su derecha" }

    /**
     * Dónde queda `lugar` para quien está en `aqui`. `calle` y `altura` son la dirección del lugar, si se conoce.
     * Lo que no se puede saber (de qué lado, por dónde doblar) se omite: nunca se supone.
     */
    fun ubicar(lugar: Punto, calle: String?, altura: Int?, aqui: Aqui, vias: List<Via>): Ubicacion {
        val o = aqui.punto; val v = plano(lugar, o); val metros = v.largo
        val mia = vias.filter { misma(it.nombre, aqui.calle) }
        val miEje = mia.mapNotNull { eje(it, o, o) }.minByOrNull { it.metros }
        val giro = aqui.rumbo?.let(::sentido)
        // El sentido de la calle es más firme que el del GPS.
        val voy = giro?.let { g -> miEje?.sentido?.takeIf { abs(it.por(g)) > .7 }?.let { if (it.por(g) >= 0) it else it * -1.0 } ?: g }

        // Sobre qué calle está el lugar: si da a la mía, la mía; si no, la de su dirección, y si no, la más cercana.
        val enLaMia = mia.mapNotNull { eje(it, lugar, o) }.minByOrNull { it.metros }
        val suya = vias.filter { misma(it.nombre, calle) }.mapNotNull { eje(it, lugar, o) }.minByOrNull { it.metros }
        val cerca = vias.mapNotNull { eje(it, lugar, o) }.minByOrNull { it.metros }?.takeIf { it.metros <= 80 }
        val e = enLaMia?.takeIf { it.metros <= DE_LA_CALLE || misma(calle, aqui.calle) } ?: suya ?: if (calle == null) cerca else null
        val donde = e?.via?.nombre ?: calle
        val num = porCien(altura.takeIf { calle == null || misma(calle, donde) })
        val sobre = donde?.let { "sobre ${nombrar(it)}" }
        val propia = e != null && misma(e.via.nombre, aqui.calle) || e == null && misma(calle, aqui.calle)
        fun u(d: Donde, vararg partes: String?) = Ubicacion(d, metros.roundToInt(), partes.filterNotNull().joinToString(", "))
        fun vereda(s: V?) = s?.let { if (e != null) lado(it, v - e.pie, 5.0) else lado(it, v, 15.0) }

        val avance = voy?.por(v)
        if (metros <= AL_LADO && (if (propia && avance != null) avance <= POR_LLEGAR else metros <= 40))
            return u(Donde.ACA, if (avance != null && avance < -25) "Acá, apenas atrás" else if (propia) "Acá" else "Acá nomás", sobre, num, if (propia || e == null) vereda(voy) else voy?.let { lado(it, v, 15.0) })
        if (voy == null || avance == null) return u(Donde.CERCA, "Cerca", "a unas ${cuadras(metros)}".replace("unas media", "media").replace("unas una", "una"), sobre, num)
        if (propia) return if (avance >= 0) u(Donde.ADELANTE, "Más adelante", "a ${cuadras(avance)}", sobre, num, vereda(voy))
            else u(Donde.ATRAS, "Quedó atrás", "a ${cuadras(-avance)}", sobre, num)

        // Otra calle: la esquina que comparten es donde hay que doblar.
        val esquina = if (e == null) null else {
            val deElla = vias.filter { misma(it.nombre, e.via.nombre) }.flatMap { it.puntos }.toSet()
            mia.flatMap { it.puntos }.filter { it in deElla }.minByOrNull { plano(it, o).largo + (v - plano(it, o)).largo }?.let { plano(it, o) }
        }
        if (e != null && esquina != null) {
            val falta = voy.por(esquina); val atras = falta < -30
            val llego = if (atras) voy * -1.0 else voy
            val tramo = e.pie - esquina
            // Si el lugar está en la esquina misma no hay para qué doblar.
            if (tramo.largo < 25) return if (atras) u(Donde.ATRAS, "Quedó atrás", "a ${cuadras(-falta)}", "en la esquina con ${nombrar(e.via.nombre)}")
                else u(Donde.ADELANTE, "Más adelante", "a ${cuadras(abs(falta))}", "en la esquina con ${nombrar(e.via.nombre)}", lado(voy, v - esquina, 5.0))
            val sigue = tramo.unidad()
            val giro = if (llego.por(sigue) > .85) null else if (llego.cruz(sigue) > 0) "izquierda" else "derecha"
            val doblar = if (giro == null) "siguiendo derecho por" else "doblando a la $giro por"
            val corre = if (e.sentido.por(sigue) >= 0) e.sentido else e.sentido * -1.0
            val fin = arrayOf("$doblar ${nombrar(e.via.nombre)}", "a ${cuadras(tramo.largo)}", num, vereda(corre))
            return when {
                atras -> u(Donde.ATRAS, "Quedó atrás", "volviendo ${cuadras(-falta)}", *fin)
                else -> (if (falta <= 30) u(Donde.ADELANTE, "Acá en la esquina", *fin) else u(Donde.ADELANTE, "Más adelante", "en ${cuadras(falta)}", *fin))
                    .copy(desvio = giro?.let { Desvio(falta, it, e.via.nombre, tramo.largo, num, vereda(corre)) })
            }
        }
        val hacia = lado(voy, v, metros * .5)?.replace("a su", "hacia su")
        val lejos = "a unas ${cuadras(metros)}".replace("unas media", "media").replace("unas una", "una")
        return if (avance >= -30) u(Donde.ADELANTE, "Más adelante", lejos, hacia, sobre, num) else u(Donde.ATRAS, "Quedó atrás", lejos, sobre, num)
    }

    fun ubicar(h: Hallazgo, aqui: Aqui, vias: List<Via>) = h.punto?.takeIf { h.tipo == Tipo.LUGAR || h.tipo == Tipo.ARBOL }?.let { ubicar(it, h.calle, h.altura, aqui, vias) }

    /** Lo primero que se oye: dónde está y de qué se va a hablar. */
    fun presentar(h: Hallazgo, aqui: Aqui, vias: List<Via>): String {
        val u = ubicar(h, aqui, vias)
        val calle = h.calle
        return when {
            u != null && h.tipo == Tipo.ARBOL -> "${u.frase}: un árbol. ${h.titulo}"
            u != null -> "${u.frase}: ${h.titulo}"
            h.tipo == Tipo.ZONA -> "Le hablo de la zona por la que camina: ${h.titulo}"
            calle == null -> h.titulo
            h.tipo == Tipo.CALLE -> "Va por ${nombrar(calle)}. Le hablo del nombre de la calle" + if (h.aviso != null) ". Muy probablemente viene de acá" else ""
            h.altura != null -> "Acá, ${direccion(calle, h.altura).replaceFirstChar(Char::lowercase)}: ${h.titulo}"
            else -> "Va por ${nombrar(calle)}. Le hablo de esta calle: ${h.titulo}"
        }
    }

    /** Lo que corresponde al lugar exacto por donde pasa, con lo que se pierde al seguir caminando primero. */
    fun deAca(pendientes: List<Hallazgo>, aqui: Aqui, vias: List<Via>): List<Hallazgo> = pendientes.mapNotNull { h ->
        val u = ubicar(h, aqui, vias)
        when {
            u != null -> if (u.donde == Donde.ACA) h to (if (h.tipo == Tipo.LUGAR) 0 else 3) else null
            h.tipo == Tipo.LUGAR || h.tipo == Tipo.ARBOL -> null
            h.tipo == Tipo.ZONA -> h to 4
            !misma(h.calle, aqui.calle) -> null
            h.altura != null -> if (aqui.altura != null && abs(aqui.altura - h.altura) <= 100) h to 0 else null
            else -> h to if (h.tipo == Tipo.LOCAL) 1 else 2
        }
    }.sortedWith(compareBy({ it.second }, { (h, _) -> h.punto?.let { Explorar.metros(it, aqui.punto) } ?: 0.0 })).map { it.first }

    /** Lugares con su indicación al momento, del más cercano al más lejano. */
    fun alrededor(pendientes: List<Hallazgo>, aqui: Aqui, vias: List<Via>): List<Pair<Hallazgo, Ubicacion>> =
        pendientes.filter { it.tipo == Tipo.LUGAR }.mapNotNull { h -> ubicar(h, aqui, vias)?.let { h to it } }.sortedBy { it.second.metros }

    /**
     * Si se juntaron más de tres cosas que siguiendo derecho se perdería, elige un desvío: el lugar con más para ver
     * alrededor. Se propone recién cerca de la esquina, para que no haya que acordarse ni mirar el teléfono.
     * Lo que está más adelante en su misma calle no se anuncia: se cuenta al llegar.
     */
    fun invitar(pendientes: List<Hallazgo>, aqui: Aqui, vias: List<Via>, yaInvitados: Set<String> = emptySet()): Invitacion? {
        val juntas = alrededor(pendientes, aqui, vias).filter { (_, u) -> u.donde != Donde.ACA && u.metros <= ACUMULA }
        if (juntas.size <= MUCHAS) return null
        return juntas.filter { (h, u) -> h.id !in yaInvitados && u.donde == Donde.ADELANTE && u.desvio.let { it != null && it.falta in -10.0..120.0 && it.metros <= DESVIO_MAXIMO } }
            .map { (h, u) -> Invitacion(h, u.desvio!!, juntas.count { (o, _) -> o.id != h.id && Explorar.metros(o.punto!!, h.punto!!) <= 150 }) }
            .minWithOrNull(compareBy({ -it.otras }, { it.desvio.metros }))
    }

    fun invitacion(i: Invitacion, aqui: Aqui): String = buildString {
        val d = i.desvio
        aqui.calle?.let { append("Viene ${direccion(it, aqui.altura).replaceFirst("Sobre", "por")}. ") }
        append(if (d.falta <= 40) "Si acá en la esquina" else if (d.falta < 75) "Si en la próxima esquina" else "Si en una cuadra")
        append(" dobla a la ${d.giro} por ${nombrar(d.calle)} y camina ${cuadras(d.metros)}, va a encontrar ")
        listOfNotNull(d.altura, d.lado).takeIf { it.isNotEmpty() }?.let { append(it.joinToString(", ") + ", ") }
        append("${i.hallazgo.titulo}. ")
        if (i.otras > 0) append(if (i.otras == 1) "Por ahí hay otra cosa para contarle. " else "Por ahí hay ${if (i.otras in 2..15) NUMEROS[i.otras - 2] else "varias"} cosas más para contarle. ")
        append("Si llega hasta ahí, puede parar unos minutos y le cuento más. Si no, siga como venía.")
    }

    /** Aceptó: ya va por la calle propuesta y hacia el lugar. Null si todavía no, o si va para el otro lado. */
    fun confirmar(h: Hallazgo, calle: String, aqui: Aqui, vias: List<Via>): String? {
        val u = ubicar(h, aqui, vias) ?: return null
        if (!misma(calle, aqui.calle) || u.donde != Donde.ADELANTE || u.desvio != null) return null
        return "Va bien, ya está en ${nombrar(calle)}. Siga ${cuadras(u.metros.toDouble())}. No hace falta que mire el teléfono: le aviso al llegar."
    }

    /** Lo de una altura precisa no espera: unos metros más y ya pasó. Tampoco si se acumulan muchas cosas. */
    fun puedeContar(ultima: Punto?, aqui: Punto, deAca: List<Hallazgo>, segundos: Long = 0): Boolean {
        val h = deAca.firstOrNull() ?: return false
        val seVa = h.tipo == Tipo.LUGAR || h.altura != null
        // Se paró a escuchar: si en ese lugar hay algo más, sigue sin exigirle que camine.
        if (seVa && ultima != null && segundos >= 60 && Explorar.metros(ultima, aqui) < METROS_SI_HAY_MUCHAS) return true
        return ultima == null || Explorar.metros(ultima, aqui) >= if (seVa || deAca.size > MUCHAS) METROS_SI_HAY_MUCHAS else Explorar.METROS_ENTRE_HISTORIAS
    }
}

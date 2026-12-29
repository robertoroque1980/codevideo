package ar.caminata.app

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import kotlin.math.*
import kotlin.random.Random

/**
 * Materiales con base física (PBR): cada uno tiene relieve (normales), cavidades (oclusión), color y rugosidad,
 * y se ilumina con el sol o la luna de ese momento. Se calcula en el teléfono, sin descargar texturas ni
 * exigir una placa de video nueva, y una sola vez por cambio de luz.
 */

/** Un nivel de textura: normal (x, z; la y es "hacia arriba"), cavidad y tono, todo repetible en los bordes. */
private class Nivel(val n: Int, val nx: FloatArray, val nz: FloatArray, val cavidad: FloatArray, val tono: FloatArray)

private class Relieve(alto: FloatArray, tono: FloatArray, n: Int, fuerza: Float) {
    val niveles: List<Nivel>
    init {
        val nx = FloatArray(n * n); val nz = FloatArray(n * n); val cav = FloatArray(n * n)
        for (y in 0 until n) for (x in 0 until n) {
            val i = y * n + x
            val dx = (alto[y * n + (x + 1) % n] - alto[y * n + (x + n - 1) % n]) * fuerza
            val dz = (alto[(y + 1) % n * n + x] - alto[(y + n - 1) % n * n + x]) * fuerza
            val l = 1 / sqrt(dx * dx + dz * dz + 1)
            nx[i] = -dx * l; nz[i] = -dz * l; cav[i] = alto[i].coerceIn(0f, 1f)
        }
        // Copias cada vez más chicas: lo lejano se promedia en vez de titilar.
        val l = mutableListOf(Nivel(n, nx, nz, cav, tono))
        while (l.last().n > 4) {
            val a = l.last(); val m = a.n / 2
            fun mitad(f: FloatArray) = FloatArray(m * m) { k -> val x = k % m * 2; val y = k / m * 2; (f[y * a.n + x] + f[y * a.n + x + 1] + f[(y + 1) * a.n + x] + f[(y + 1) * a.n + x + 1]) / 4 }
            l += Nivel(m, mitad(a.nx), mitad(a.nz), mitad(a.cavidad), mitad(a.tono))
        }
        niveles = l
    }
    /** @param pixeles cuántos píxeles de pantalla ocupa la textura entera ahí. */
    fun nivel(pixeles: Float) = niveles[log2(niveles[0].n / pixeles.coerceAtLeast(1f)).roundToInt().coerceIn(0, niveles.size - 1)]
}

/** Lectura suavizada; [nx, nz, cavidad, tono] quedan en `r`. */
private fun Nivel.leer(u: Float, v: Float, r: FloatArray) {
    val x = u * n - .5f; val y = v * n - .5f; val x0 = floor(x); val y0 = floor(y); val fx = x - x0; val fy = y - y0
    val m = n - 1; val ax = x0.toInt() and m; val bx = ax + 1 and m; val ay = (y0.toInt() and m) * n; val by = (y0.toInt() + 1 and m) * n
    val a = (1 - fx) * (1 - fy); val b = fx * (1 - fy); val c = (1 - fx) * fy; val d = fx * fy
    r[0] = nx[ay + ax] * a + nx[ay + bx] * b + nx[by + ax] * c + nx[by + bx] * d
    r[1] = nz[ay + ax] * a + nz[ay + bx] * b + nz[by + ax] * c + nz[by + bx] * d
    r[2] = cavidad[ay + ax] * a + cavidad[ay + bx] * b + cavidad[by + ax] * c + cavidad[by + bx] * d
    r[3] = tono[ay + ax] * a + tono[ay + bx] * b + tono[by + ax] * c + tono[by + bx] * d
}

private object Texturas {
    private const val N = 256

    /** Material hecho de piezas apoyadas unas sobre otras: hojas de pasto, piedritas, hojas de árbol o vetas de corteza. */
    private fun piezas(cuantas: Int, largo: ClosedFloatingPointRange<Float>, ancho: Float, giro: Float, fuerza: Float, semilla: Int): Relieve {
        val r = Random(semilla); val alto = FloatArray(N * N); val tono = FloatArray(N * N) { .4f }
        repeat(cuantas) { k ->
            val cx = r.nextFloat() * N; val cy = r.nextFloat() * N; val a = PI.toFloat() / 2 + (r.nextFloat() - .5f) * giro
            val l = largo.start + (largo.endInclusive - largo.start) * r.nextFloat(); val w = l * ancho * (.7f + .6f * r.nextFloat())
            val base = .55f * k / cuantas + .15f * r.nextFloat(); val color = r.nextFloat(); val ca = cos(a); val sa = sin(a); val caida = (r.nextFloat() - .5f) * .3f
            val m = ceil(max(l, w)).toInt()
            for (dy in -m..m) for (dx in -m..m) {
                val p = (dx * ca + dy * sa) / l; val q = (-dx * sa + dy * ca) / w; val d = p * p + q * q
                if (d >= 1) continue
                val h = base + .30f * sqrt(1 - d) + caida * p
                val i = (cy.toInt() + dy and N - 1) * N + (cx.toInt() + dx and N - 1)
                if (h > alto[i]) { alto[i] = h; tono[i] = color }
            }
        }
        return Relieve(alto, tono, N, fuerza)
    }

    val pasto by lazy { piezas(2600, 9f..20f, .11f, 1.5f, 3.2f, 1) }
    val piedritas by lazy { piezas(1500, 3.5f..8f, .8f, 6.3f, 2.6f, 2) }
    val hojas by lazy { piezas(900, 9f..15f, .52f, 6.3f, 3.6f, 3) }
    val corteza by lazy { piezas(420, 22f..60f, .13f, .35f, 3.4f, 4) }

    /** Oleaje: suma de ondas que encajan en los bordes. */
    val agua by lazy {
        val r = Random(5); val alto = FloatArray(N * N)
        val seno = FloatArray(N) { sin(it * 2 * PI.toFloat() / N) }
        repeat(26) {
            val fx = r.nextInt(-5, 6); val fy = r.nextInt(2, 15); val fase = r.nextInt(N); val a = 1f / (2 + fy)
            for (y in 0 until N) for (x in 0 until N) alto[y * N + x] += a * seno[(fx * x + fy * y + fase) and N - 1]
        }
        Relieve(alto, FloatArray(N * N) { .5f }, N, 2.4f)
    }
}

/** Brillo especular de Cook-Torrance: distribución GGX, geometría de Smith (forma corta) y Fresnel de Schlick. */
private fun especular(nl: Float, nv: Float, nh: Float, vh: Float, rugosidad: Float, f0: Float): Float {
    if (nl <= 0f) return 0f
    val a = rugosidad * rugosidad; val a2 = a * a; val d = nh * nh * (a2 - 1) + 1
    val f = f0 + (1 - f0) * (1 - vh).coerceIn(0f, 1f).pow(5)
    val k = a / 2
    return a2 / (PI.toFloat() * d * d) * f / (4 * (nl * (1 - k) + k) * (nv * (1 - k) + k)) * nl
}

class Materia(
    /** Variación de luz del pasto y del sendero (gris medio = igual que el color liso), para combinar con `Overlay`. */
    val pasto: ImageBitmap, val sendero: ImageBitmap, val corteza: ImageBitmap,
    /** Color final, con reflejos. */
    val agua: ImageBitmap, val arbol: ImageBitmap, val jacaranda: ImageBitmap,
) {
    companion object {
        const val HORIZONTE = .40f; const val FIN_AGUA = .62f; const val INICIO_SUELO = .50f
        private const val ANCHO = 540
        private const val FOCO = .9f
        private var ultima: Pair<Any, Materia>? = null
        private fun clave(luz: Luz, w: Int, h: Int) = Triple(luz, w, h)
        fun guardada(luz: Luz, w: Int, h: Int) = ultima?.takeIf { it.first == clave(luz, w, h) }?.second

        /** Tarda; va en segundo plano. `w` y `h` son los de la pantalla. */
        fun de(luz: Luz, w: Int, h: Int): Materia {
            guardada(luz, w, h)?.let { return it }
            val alto = (ANCHO.toLong() * h / w).toInt().coerceIn(200, 1600)
            val foco = Foco.de(luz, alto.toFloat() / ANCHO)
            return Materia(
                suelo(foco, alto, Texturas.pasto, .55f, .85f), suelo(foco, alto, Texturas.piedritas, .34f, .6f), tronco(foco), rio(luz, foco, alto),
                copa(luz, foco, listOf(0xFF2F4F2C, 0xFF4C7440, 0xFF8FB45A), 2), copa(luz, foco, listOf(0xFF6A5590, 0xFF8F78BF, 0xFFBCA8E2), 4),
            ).also { ultima = clave(luz, w, h) to it }
        }

        private fun byte(f: Float) = (f * 255 + .5f).toInt().coerceIn(0, 255)
        private fun imagen(w: Int, h: Int, px: IntArray) = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()

        /** Piso en perspectiva: cada píxel se proyecta sobre el plano del suelo. */
        private fun suelo(f: Foco, alto: Int, t: Relieve, lado: Float, rugosidad: Float): ImageBitmap {
            val y0 = (alto * INICIO_SUELO).toInt(); val filas = alto - y0; val px = IntArray(ANCHO * filas); val r = FloatArray(4)
            // Luz que recibiría el piso liso: todo se mide contra eso, así el material no cambia la exposición de la escena.
            val ly = f.y.coerceAtLeast(.30f); val lx = f.x; val lz = f.z
            for (y in 0 until filas) {
                val baja = (y0 + y - alto * HORIZONTE) / ANCHO; val z = FOCO / baja
                val nivel = t.nivel(lado * ANCHO * sqrt(baja / z * (FOCO / z)).coerceAtMost(4f))
                val v = z / lado; val fuerza = (1.2f - z * .16f).coerceIn(.35f, 1f)
                val largo = sqrt(baja * baja + FOCO * FOCO); val vy = baja / largo; val vz = -FOCO / largo
                val hx = lx; val hy = ly + vy; val hz = lz + vz; val hl = 1 / sqrt(hx * hx + hy * hy + hz * hz)
                for (x in 0 until ANCHO) {
                    nivel.leer((x - ANCHO / 2f) / ANCHO / baja / lado, v, r)
                    val nx = r[0] * fuerza; val nz = r[1] * fuerza; val ny = sqrt((1 - nx * nx - nz * nz).coerceAtLeast(.05f))
                    val nl = (nx * lx + ny * ly + nz * lz).coerceAtLeast(0f)
                    val nh = ((nx * hx + ny * hy + nz * hz) * hl).coerceIn(0f, 1f)
                    val brillo = especular(nl, (ny * vy + nz * vz).coerceAtLeast(.05f), nh, ((vy * hy + vz * hz) * hl).coerceIn(0f, 1f), rugosidad, .04f)
                    val cielo = .62f + .55f * r[2]
                    val luz = cielo * (1 - f.directa) + (nl / ly).coerceAtMost(2.2f) * (.72f + .4f * r[2]) * f.directa + brillo * f.directa * 1.5f
                    val g = byte(luz * (.86f + .28f * r[3]) * .5f)
                    px[y * ANCHO + x] = (255 shl 24) or (g * 0x010101)
                }
            }
            return imagen(ANCHO, filas, px)
        }

        private fun tronco(f: Foco): ImageBitmap {
            val w = 96; val h = 256; val px = IntArray(w * h); val r = FloatArray(4); val t = Texturas.corteza.niveles[0]
            for (y in 0 until h) for (x in 0 until w) {
                val c = (x + .5f) / w * 2 - 1; t.leer(asin(c) * .22f, y / 256f, r)
                val nx = c + r[0] * .9f; val frente = sqrt((1 - c * c).coerceAtLeast(0f))
                val nl = (nx * f.x + frente * .45f + r[1] * .3f).coerceAtLeast(0f)
                val g = byte((.55f + .5f * r[2]) * (.65f + .8f * nl * f.directa + .3f * frente) * .5f); px[y * w + x] = (255 shl 24) or (g * 0x010101)
            }
            return imagen(w, h, px)
        }

        /** Agua: refleja el cielo según el ángulo (Fresnel) y el sol en cada ola. */
        private fun rio(luz: Luz, f: Foco, alto: Int): ImageBitmap {
            val y0 = (alto * HORIZONTE).toInt(); val filas = (alto * FIN_AGUA).toInt() - y0; val px = IntArray(ANCHO * filas); val r = FloatArray(4); val s = FloatArray(4)
            // Cielo precalculado por altura, para reflejarlo.
            val cielo = Array(65) { k -> val q = 1 - k / 64f; val c = luz.cielo; if (q < .45f) lerp(c[0], c[1], q / .45f) else if (q < .8f) lerp(c[1], c[2], (q - .45f) / .35f) else lerp(c[2], c[3], (q - .8f) / .2f) }
            val rio = Color(0xFFB08558).let { Color(it.red * luz.ambiente.red, it.green * luz.ambiente.green, it.blue * luz.ambiente.blue) }
            val sol = f.color; val arriba = y0.toFloat() / ANCHO
            for (y in 0 until filas) {
                val baja = (y + .6f) / ANCHO; val z = FOCO / baja; val porTextura = ANCHO * baja * sqrt(baja / FOCO).coerceAtLeast(.02f)
                val n1 = Texturas.agua.nivel(porTextura * 2.2f); val n2 = Texturas.agua.nivel(porTextura * .7f)
                val fuerza = (.62f - .30f * (1 - baja / .3f)).coerceIn(.16f, .5f)
                val rug = (.34f - .5f * baja).coerceIn(.16f, .34f)
                for (x in 0 until ANCHO) {
                    val dx = (x - ANCHO / 2f) / ANCHO; val mx = dx / baja
                    n1.leer(mx / 2.2f, z / 2.2f, r); n2.leer(mx / .7f + .37f, z / .7f + .11f, s)
                    val nx = (r[0] + .7f * s[0]) * fuerza * .55f; val nz = (r[1] + .7f * s[1]) * fuerza; val ny = 1 / sqrt(1 + nx * nx + nz * nz)
                    val l = 1 / sqrt(dx * dx + baja * baja + FOCO * FOCO); val vx = -dx * l; val vy = baja * l; val vz = -FOCO * l
                    val nv = ((nx * vx + vy + nz * vz) * ny).coerceIn(.03f, 1f)
                    val fresnel = .02f + .98f * (1 - nv).pow(5)
                    // Rayo reflejado, llevado otra vez a una altura del cielo pintado
                    val ry = 2 * nv * ny - vy; val rz = (2 * nv * nz * ny - vz).coerceAtLeast(.05f)
                    val c = cielo[((ry / rz * FOCO / arriba).coerceIn(0f, 1f) * 64).toInt()]
                    val hx = f.x + vx; val hy = f.y + vy; val hz = f.z + vz; val hl = 1 / sqrt(hx * hx + hy * hy + hz * hz)
                    val nl = ((nx * f.x + f.y + nz * f.z) * ny).coerceAtLeast(0f)
                    val e = (especular(nl, nv, ((nx * hx + hy + nz * hz) * ny * hl).coerceIn(0f, 1f), ((vx * hx + vy * hy + vz * hz) * hl).coerceIn(0f, 1f), rug, .02f) * f.fuerza).let { it / (1 + it) }
                    val m = (.16f + .84f * fresnel).coerceAtMost(.9f); val turbia = (.80f + .30f * nl / f.y.coerceAtLeast(.25f)).coerceAtMost(1.12f)
                    px[y * ANCHO + x] = (255 shl 24) or
                        (byte((rio.red * turbia * (1 - m) + c.red * m) * (1 - e) + sol.red * e) shl 16) or
                        (byte((rio.green * turbia * (1 - m) + c.green * m) * (1 - e) + sol.green * e) shl 8) or
                        byte((rio.blue * turbia * (1 - m) + c.blue * m) * (1 - e) + sol.blue * e)
                }
            }
            return imagen(ANCHO, filas, px)
        }

        /** Copa: racimos redondos cubiertos de hojas. El cuadro va de -1,15 a 1,15 a lo ancho y a lo alto. */
        private fun copa(luz: Luz, f: Foco, tonos: List<Long>, semilla: Int): ImageBitmap {
            val n = 400; val px = IntArray(n * n); val r = FloatArray(4); val azar = Random(semilla)
            val racimos = List(30) { k ->
                val a = azar.nextFloat() * 2 * PI.toFloat(); val d = if (k < 13) .74f else sqrt(azar.nextFloat()) * .62f
                val ang = if (k < 13) k * 2 * PI.toFloat() / 13 + azar.nextFloat() * .3f else a
                val x = cos(ang) * d; val y = sin(ang) * d * .80f
                floatArrayOf(x, y, sqrt((1 - x * x - y * y).coerceAtLeast(0f)) * .55f, .21f + .15f * azar.nextFloat(), azar.nextFloat(), azar.nextFloat())
            } + floatArrayOf(0f, 0f, 0f, .78f, .3f, .6f) // Uno grande atrás, para que no queden huecos.
            val color = tonos.map { Color(it).let { c -> floatArrayOf(c.red * luz.ambiente.red, c.green * luz.ambiente.green, c.blue * luz.ambiente.blue) } }
            // La copa la vemos desde este lado: la luz de frente rodea y pasa a través de las hojas.
            val lx = f.x; val ly = f.y; val lz = .45f; val ll = 1 / sqrt(lx * lx + ly * ly + lz * lz); val t = Texturas.hojas.niveles[0]
            for (y in 0 until n) for (x in 0 until n) {
                val px0 = (x + .5f) / n * 2.3f - 1.15f; val py = (y + .5f) / n * 2.3f - 1.15f
                var mejor = -1f; var cual: FloatArray? = null; var ox = 0f; var oy = 0f; var borde = 0f
                t.leer(px0 * .82f + .5f, py * .82f + .5f, r); val hoja = r[2]
                for (c in racimos) {
                    val dx = px0 - c[0]; val dy = py - c[1]; val radio = c[3] + (hoja - .55f) * .13f; val d2 = dx * dx + dy * dy
                    if (d2 >= radio * radio) continue
                    val alto = sqrt(radio * radio - d2); val z = c[2] + alto
                    if (z > mejor) { mejor = z; cual = c; ox = dx / radio; oy = dy / radio; borde = alto / radio }
                }
                val c = cual ?: continue
                t.leer(px0 * .82f + .5f + c[4], py * .82f + .5f + c[5], r)
                var nx = ox * .55f + px0 * .45f + r[0] * .75f; var ny = -oy * .55f - py * .45f - r[1] * .75f; var nz = .35f + borde * .5f
                val l = 1 / sqrt(nx * nx + ny * ny + nz * nz); nx *= l; ny *= l; nz *= l
                val nl = (nx * lx + ny * ly + nz * lz) * ll; val directa = ((nl + .25f) / 1.25f).coerceAtLeast(0f)
                val nh = ((nx * lx + ny * ly + nz * (lz + 1)) / sqrt(lx * lx + ly * ly + (lz + 1) * (lz + 1))).coerceIn(0f, 1f)
                val e = especular(nl.coerceAtLeast(0f), nz.coerceAtLeast(.05f), nh, .7f, .52f, .04f) * f.directa * .9f
                val hueco = (.35f + .75f * r[2]) * (.55f + .5f * borde.coerceAtMost(.9f)) * (.72f + .35f * (.5f - py * .5f))
                val q = ((r[3] * .8f + directa * 1.1f * f.directa + .15f) * hueco * 1.5f).coerceIn(0f, 1.99f); val k = q.toInt(); val m = q - k
                val brillo = (.62f + .30f * directa * f.directa + .22f * (ny * .5f + .5f)) * (.62f + .45f * hueco)
                fun canal(i: Int, s: Float) = byte((color[k][i] * (1 - m) + color[k + 1][i] * m) * brillo + s * e)
                px[y * n + x] = (255 shl 24) or (canal(0, f.color.red) shl 16) or (canal(1, f.color.green) shl 8) or canal(2, f.color.blue)
            }
            // Borde suave: el alfa se promedia con los vecinos.
            val suave = px.copyOf()
            for (y in 1 until n - 1) for (x in 1 until n - 1) {
                val i = y * n + x; var a = 0; var ri = 0; var g = 0; var b = 0; var hay = 0
                if (px[i] != 0 && px[i - 1] != 0 && px[i + 1] != 0 && px[i - n] != 0 && px[i + n] != 0) continue
                for (dy in -1..1) for (dx in -1..1) { val p = px[i + dy * n + dx]; if (p != 0) { hay++; a += 255; ri += p shr 16 and 255; g += p shr 8 and 255; b += p and 255 } }
                if (hay > 0) suave[i] = (a / 9 shl 24) or (ri / hay shl 16) or (g / hay shl 8) or b / hay
            }
            return imagen(n, n, suave)
        }
    }
}

/** De dónde viene la luz (x derecha, y arriba, z hacia el horizonte), con qué color y cuánto pesa frente a la del cielo. */
class Foco(val x: Float, val y: Float, val z: Float, val color: Color, val directa: Float, val fuerza: Float) {
    companion object {
        /** Mirando al río desde la costa norte, el sol sale a la derecha y cruza hacia la izquierda. En fracciones del ancho y del alto. */
        fun solX(luz: Luz) = .80f - .34f * luz.avance
        fun solY(luz: Luz) = Materia.HORIZONTE * (1 - .80f * (max(luz.altura, 0f) / 78f).pow(.62f)) - min(luz.altura, 0f) * -.006f
        const val LUNA_X = .74f; const val LUNA_Y = .136f

        /** El foco sale del lugar donde el astro está pintado: así el reflejo cae justo debajo. */
        fun de(luz: Luz, proporcion: Float): Foco {
            val luna = luz.altura < -4f
            val x = (if (luna) LUNA_X else solX(luz)) - .5f; val y = ((Materia.HORIZONTE - if (luna) LUNA_Y else solY(luz)) * proporcion).coerceAtLeast(.015f)
            val l = 1 / sqrt(x * x + y * y + .81f)
            val lleno = (1 - cos(luz.luna * 2 * PI.toFloat())) / 2; val velo = (1 - luz.nubes * .85f) * if (luz.lluvia) .25f else 1f
            return Foco(x * l, y * l, .9f * l, if (luna) Color(0xFFE8EEFF) else lerp(luz.brillo, Color.White, .3f), (if (luna) .35f * lleno else .62f) * velo, (if (luna) 2.2f * lleno else 5f) * velo)
        }
    }
}

package ar.caminata.nucleo

import kotlin.math.*

/** Posición en píxeles del mapa mundial a un nivel de acercamiento dado (teselas de 256). */
data class Mundo(val x: Double, val y: Double)

object Mapa {
    const val LADO = 256
    fun aMundo(p: Punto, z: Int): Mundo {
        val n = LADO * 2.0.pow(z)
        val s = sin(Math.toRadians(p.lat)).coerceIn(-0.9999, 0.9999)
        return Mundo((p.lon + 180) / 360 * n, (0.5 - ln((1 + s) / (1 - s)) / (4 * PI)) * n)
    }
    fun aPunto(m: Mundo, z: Int): Punto {
        val n = LADO * 2.0.pow(z)
        return Punto(Math.toDegrees(atan(sinh(PI * (1 - 2 * m.y / n)))), m.x / n * 360 - 180)
    }
    /** Teselas (x, y) que cubren una ventana centrada en `c`. */
    fun visibles(c: Mundo, ancho: Double, alto: Double, z: Int): List<Pair<Int, Int>> {
        val tope = (1 shl z) - 1
        val xs = floor((c.x - ancho / 2) / LADO).toInt()..floor((c.x + ancho / 2) / LADO).toInt()
        val ys = floor((c.y - alto / 2) / LADO).toInt()..floor((c.y + alto / 2) / LADO).toInt()
        return ys.flatMap { y -> xs.map { x -> x to y } }.filter { (x, y) -> x in 0..tope && y in 0..tope }
    }
}

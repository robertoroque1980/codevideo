package ar.caminata.nucleo

import kotlin.math.abs
import kotlin.test.*

class MovimientoTest {
    private val p = Punto(-34.5, -58.48)
    private fun DetectorVehiculo.viaje(v: Double, desde: Int, hasta: Int) = (desde..hasta step 5).forEach { ubicacion(it * 1000L, p, v) }

    @Test fun `caminar rapido no es un vehiculo`() { val d = DetectorVehiculo(); d.viaje(1.9, 0, 120); assertFalse(d.enVehiculo) }
    @Test fun `un salto del gps no alcanza`() {
        val d = DetectorVehiculo(); d.viaje(1.2, 0, 20); d.ubicacion(25_000, p, 12.0); d.viaje(1.2, 30, 40); assertFalse(d.enVehiculo)
    }
    @Test fun `auto y bicicleta se detectan en diez segundos`() {
        for (v in listOf(4.0, 12.0)) { val d = DetectorVehiculo(); d.viaje(v, 0, 10); assertTrue(d.enVehiculo) }
    }
    @Test fun `el semaforo no lo da por bajado, caminar si`() {
        val d = DetectorVehiculo(); d.viaje(10.0, 0, 15); d.viaje(0.0, 20, 80); d.pasos(6); assertTrue(d.enVehiculo)
        d.viaje(10.0, 85, 95); d.pasos(30); assertTrue(d.enVehiculo, "los pasos de un colectivo en marcha no cuentan")
        d.viaje(1.1, 100, 110); d.pasos(12); d.pasos(12); assertFalse(d.enVehiculo)
    }
    @Test fun `sin velocidad del telefono la calcula`() {
        val d = DetectorVehiculo(); (0..4).forEach { d.ubicacion(it * 5_000L, Punto(-34.5 + it * 0.0005, -58.48), null) }; assertTrue(d.enVehiculo)
    }
    @Test fun `el recorrido no suma los saltos`() {
        val r = Recorrido(0, 0, 0, listOf(p, Punto(-34.5009, -58.48), Punto(-34.6, -58.48)))
        assertEquals(100, r.metros)
    }
    @Test fun `el mapa va y vuelve`() {
        val q = Mapa.aPunto(Mapa.aMundo(p, 17), 17)
        assertTrue(abs(q.lat - p.lat) < 1e-9 && abs(q.lon - p.lon) < 1e-9)
        val m = Mapa.aMundo(Punto(0.0, 0.0), 1); assertEquals(256.0, m.x, 1e-6); assertEquals(256.0, m.y, 1e-6)
        assertEquals(listOf(0 to 0, 1 to 0, 0 to 1, 1 to 1), Mapa.visibles(m, 100.0, 100.0, 1))
    }
}

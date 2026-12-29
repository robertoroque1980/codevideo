package ar.caminata.nucleo

import kotlin.math.*
import kotlin.test.*

class CompaniaTest {
    private fun p(x: Double, y: Double) = Punto(-34.51 + y / 111_195.0, -58.49 + x / (111_195.0 * cos(Math.toRadians(34.51))))
    private val vias = listOf(Via("Maipú", (0..5).map { p(it * 100.0, 0.0) })) + (0..5).map { Via("Cruce $it", listOf(p(it * 100.0, 100.0), p(it * 100.0, 0.0), p(it * 100.0, -100.0))) }
    private fun aqui(x: Double) = Aqui(p(x, 3.0), 90.0, "Maipú", null)
    private fun h(id: String, tipo: Tipo = Tipo.DATO, calle: String? = null) = Hallazgo(id, tipo, id, "Texto de $id.", "f", "https://x", "casa", calle = calle)

    @Test fun `sabe entre que esquinas va`() {
        val c = Guia.cuadra(aqui(130.0), vias)!!
        assertEquals("Cruce 2", c.esquina); assertEquals(30.0, c.desde!!, 1.0); assertEquals(70.0, c.hasta!!, 1.0)
        assertEquals("Cruce 1", Guia.cuadra(aqui(130.0).copy(rumbo = 270.0), vias)!!.esquina)
        assertEquals(c.id, Guia.cuadra(aqui(130.0).copy(rumbo = 270.0), vias)!!.id); assertNull(Guia.cuadra(aqui(130.0).copy(rumbo = null), vias))
    }
    private fun turnos(vias: List<Via>, medida: Medida = Medida.COMPLETO): List<Pair<Int, Momento>> { val t = Turnos(); return (5..495 step 5).mapNotNull { x ->
        val q = aqui(x.toDouble()); t.toca(q.punto, Guia.cuadra(q, vias), medida)?.let { t.hecho(q.punto); x to it } } }

    @Test fun `cada cuadra tiene algo al principio y algo al final`() {
        val r = turnos(vias)
        for (c in 0..4) assertEquals(listOf(Momento.INICIO, Momento.FIN), r.filter { it.first / 100 == c }.map { it.second }.filter { it != Momento.SILENCIO }, "cuadra $c de $r")
        assertTrue(r.zipWithNext().all { (a, b) -> b.first - a.first in 25..90 }, "$r")
        assertTrue(r.drop(1).none { it.first % 100 < 10 }, "no habla mientras cruza: $r")
    }
    @Test fun `intermedio cuenta una por cuadra y lo justo ninguna`() {
        val r = turnos(vias, Medida.MEDIO)
        for (c in 1..4) assertEquals(1, r.count { it.first / 100 == c }, "cuadra $c de $r")
        assertEquals(emptyList(), turnos(vias, Medida.JUSTO)); assertTrue(turnos(emptyList(), Medida.MEDIO).size in 4..6)
    }
    @Test fun `sin plano habla cada media cuadra`() = assertTrue(turnos(emptyList()).let { it.size in 9..10 && it.drop(1).all { m -> m.second == Momento.SILENCIO } })

    private val r = Compania.Reserva(mapOf("cruce 2" to h("esquina", Tipo.CALLE)), listOf(h("sigue", Tipo.CALLE, "Maipú"), h("ajena", Tipo.CALLE, "Otra")), listOf(h("1928")), listOf(h("c1"), h("c2")))
    private fun elegir(m: Momento, dichos: List<String> = emptyList(), paseo: Set<String> = emptySet()) = Compania.elegir(m, Guia.cuadra(aqui(130.0), vias), r, aqui(130.0), dichos, paseo)
    @Test fun `primero lo propio de la cuadra y sin repetir`() {
        assertTrue(elegir(Momento.FIN)!!.texto.startsWith("Está llegando a la esquina con la calle Cruce 2")); assertEquals("sigue", elegir(Momento.INICIO)!!.hallazgo.id)
        val paseo = linkedSetOf<String>(); while (true) { val b = elegir(Momento.FIN, emptyList(), paseo) ?: break; assertTrue(paseo.add(b.hallazgo.id)) }
        assertEquals(setOf("esquina", "sigue", "1928", "c1", "c2"), paseo.toSet())
        assertEquals("c1", elegir(Momento.INICIO, listOf("esquina", "sigue", "1928", "c1", "c2"))!!.hallazgo.id, "otro día repite la más vieja")
    }
    @Test fun `las efemerides tristes no pasan`() {
        fun e(t: String) = h("x").copy(id = t, texto = t)
        val ok = "en Buenos Aires, el Club Atlético Vélez Sarsfield se consagra campeón del Torneo Nacional, su primer título."
        val mundo = "en París se inaugura una gran exposición de pintura al aire libre."
        assertEquals(listOf(ok, mundo), Compania.efemerides(listOf(mundo, "en Argentina, el presidente Carlos Menem sanciona el decreto que indulta a los exmiembros de las juntas militares.",
            "en Buenos Aires, la dictadura de Videla secuestra al sindicalista peronista Jorge Di Pascuale.", ok,
            "en Buenos Aires, el Gobierno argentino embarca toneladas de trigo para paliar el hambre en España.", "en Italia se firma un tratado comercial con el reino vecino del norte.").map(::e)).map { it.texto })
    }
    @Test fun `parte un articulo en datos que se entienden solos`() {
        val a = "Alberdi fue un jurista argentino. Autor de las Bases.\n\n== Biografía ==\nAlberdi estudió música de joven y publicó un método para aprender a tocar el piano con facilidad. Le gustaba componer valses y minués.\n" +
            "También escribió para varios diarios de la época, donde firmaba con el seudónimo de Figarillo en homenaje a Larra.\nAlberdi vivió la guerra y la batalla que enfrentó a los ejércitos de la Confederación y de Buenos Aires.\n== Referencias ==\n" + "Texto de una nota al pie que no tiene que aparecer nunca entre los datos que se cuentan al caminar por la calle."
        assertEquals(listOf("Alberdi estudió música de joven y publicó un método para aprender a tocar el piano con facilidad. Le gustaba componer valses y minués."), Compania.partes(a))
    }
    private fun clima(t: Double, uv: Double = 0.0, cod: Int = 0, lluvia: Int = 0) = HoraClima(11, t, t, lluvia, 0.0, uv, cod)
    @Test fun `cuida segun el tiempo y siempre con buen animo`() {
        val calor = Cuidado.saludo(clima(33.0, 9.0)); listOf("agua", "sombra", "protector", "33 grados", "vuelta corta").forEach { assertContains(calor, it) }
        assertFalse("protector" in Cuidado.saludo(clima(18.0, 1.0))); assertContains(Cuidado.saludo(clima(18.0, 3.0)), "protector"); assertContains(Cuidado.saludo(clima(5.0)), "abríguese")
        assertContains(Cuidado.saludo(clima(20.0, cod = 95)), "tormenta"); assertFalse("grados" in Cuidado.saludo(null))
        assertTrue(Cuidado.cada(clima(30.0)) < Cuidado.cada(clima(18.0)))
        for (h in listOf(null, clima(33.0, 9.0), clima(18.0), clima(5.0, cod = 95))) { assertTrue(Cuidado.saludo(h).let { it.startsWith("¡Qué bueno") && it.endsWith("Yo voy con usted.") && "  " !in it }); repeat(12) { assertTrue(Cuidado.recordatorio(h, it).length < 160) } }
        assertNull(Cuidado.animo(100, 200, 100, 200, 2000)); assertContains(Cuidado.animo(990, 1010, 990, 1010, 2000)!!, "1000"); assertContains(Cuidado.animo(1990, 2010, 1990, 2010, 2000)!!, "meta")
    }
}

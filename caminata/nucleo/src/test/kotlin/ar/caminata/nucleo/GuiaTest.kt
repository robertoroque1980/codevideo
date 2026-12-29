package ar.caminata.nucleo

import kotlin.test.*

/** Un plano de prueba con cuadras de 100 metros. x hacia el este, y hacia el norte. Córdoba corre de oeste a este; las demás la cruzan. */
class GuiaTest {
    private fun p(x: Int, y: Int) = Punto(-34.51 + y / 111_195.0, -58.49 + x / (111_195.0 * Math.cos(Math.toRadians(34.51))))
    private fun calle(n: String, vararg ps: Punto) = Via(n, ps.toList())
    private val vias = listOf(
        calle("Córdoba", p(-300, 0), p(-200, 0), p(-100, 0), p(0, 0), p(100, 0)), calle("Córdoba", p(100, 0), p(200, 0), p(300, 0)),
        calle("Francisco Borges", p(100, 400), p(100, 200), p(100, 0), p(100, -200), p(100, -400)),
        calle("Avenida Maipú", p(-100, 300), p(-100, 0), p(-100, -300)),
    )
    private val este = Aqui(p(20, 2), 88.0, "Córdoba", 2900)
    private fun lugar(id: String, x: Int, y: Int, calle: String? = null, altura: Int? = null) = Hallazgo(id, Tipo.LUGAR, id, "x".repeat(60), "f", "https://x", "casa", punto = p(x, y), calle = calle, altura = altura)
    private fun u(x: Int, y: Int, calle: String? = null, altura: Int? = null, a: Aqui = este) = Guia.ubicar(p(x, y), calle, altura, a, vias)

    @Test fun `lo que tiene al lado dice calle, altura y vereda`() {
        assertEquals("Acá, sobre la calle Córdoba, a la altura del 2900, a su derecha", u(30, -15, "Córdoba", 2950).frase)
        assertEquals("a su izquierda", u(30, 15).frase.substringAfterLast(", "))
        assertEquals("a su izquierda", u(30, -15, a = este.copy(punto = p(40, 0), rumbo = 270.0)).frase.substringAfterLast(", "), "volviendo, la vereda se invierte")
        assertEquals("Acá, sobre la calle Córdoba", u(30, -15, a = este.copy(rumbo = null)).frase, "sin rumbo no se supone el lado")
    }
    @Test fun `adelante y atras`() {
        assertEquals(Donde.ADELANTE, u(70, 15).donde, "a 50 metros todavía no llegó")
        assertEquals("Más adelante, a dos cuadras, sobre la calle Córdoba, a la altura del 3100, a su izquierda", u(220, 15, "Cordoba", 3110).frase)
        assertEquals("Quedó atrás, a dos cuadras, sobre la calle Córdoba", u(-190, 15).frase)
        assertTrue(u(-20, 15).frase.startsWith("Acá, apenas atrás"))
    }
    @Test fun `dice por donde doblar`() {
        assertEquals("Más adelante, en una cuadra, doblando a la derecha por la calle Francisco Borges, a tres cuadras, a la altura del 1200, a su izquierda", u(115, -300, "Francisco Borges", 1230).frase)
        assertEquals("izquierda", u(115, 300).desvio!!.giro)
        assertEquals("a su derecha", u(115, 300).desvio!!.lado)
        assertTrue(u(-85, 200).frase.startsWith("Quedó atrás, volviendo una cuadra, doblando a la derecha por la avenida Maipú, a dos cuadras"), u(-85, 200).frase)
        assertNull(u(115, -300, "Francisco Borges", 1230).let { Guia.ubicar(p(115, -300), "Otra", 500, este, vias) }.desvio, "sin esquina conocida no se inventa el camino")
    }
    @Test fun `en la esquina gana la calle por la que camina`() {
        assertEquals("Córdoba", Guia.calleEn(p(100, 3), 90.0, vias, null)); assertEquals("Francisco Borges", Guia.calleEn(p(100, 3), 180.0, vias, null))
        assertNull(Guia.calleEn(p(0, 150), 90.0, vias, null))
    }
    @Test fun `el rumbo sale de caminar y no de los saltos del GPS`() {
        val m = Marcha(); m.agregar(p(0, 0), 8.0); m.agregar(p(6, 4), 8.0); assertNull(m.rumbo)
        for (x in 10..60 step 5) m.agregar(p(x, 0), 8.0)
        assertEquals(90.0, m.rumbo!!, 12.0)
        for (y in 5..60 step 5) m.agregar(p(60, -y), 8.0)
        assertEquals(180.0, m.rumbo!!, 1.0)
    }
    @Test fun `sola no habla de lo que falta para llegar`() {
        val cosas = listOf(lugar("adelante", 200, 10), lugar("aca", 30, 10), lugar("atras", -200, 10))
        assertEquals(listOf("aca"), Guia.deAca(cosas, este, vias).map { it.id })
        // Mucho junto, pero todo sobre su misma calle: no se anuncia, se cuenta al llegar.
        assertNull(Guia.invitar((1..5).map { lugar("l$it", 60 + it * 40, 10) }, este, vias))
    }
    @Test fun `propone un desvio solo si se juntan mas de tres y con la esquina cerca`() {
        val sur = listOf(lugar("Casa Borges", 115, -300, "Francisco Borges", 1230), lugar("b", 115, -250), lugar("c", 85, -330))
        assertNull(Guia.invitar(sur, este, vias))
        val i = Guia.invitar(sur + lugar("d", 115, 380), este, vias)!!
        assertEquals("Francisco Borges", i.desvio.calle); assertEquals(2, i.otras)
        val casa = i.copy(hallazgo = sur[0], desvio = Guia.ubicar(sur[0], este, vias)!!.desvio!!)
        assertEquals(
            "Viene por la calle Córdoba, a la altura del 2900. Si en una cuadra dobla a la derecha por la calle Francisco Borges y camina tres cuadras, " +
                "va a encontrar a la altura del 1200, a su izquierda, Casa Borges. Por ahí hay dos cosas más para contarle. " +
                "Si llega hasta ahí, puede parar unos minutos y le cuento más. Si no, siga como venía.", Guia.invitacion(casa, este),
        )
        assertNull(Guia.invitar(sur + lugar("d", 115, 380), este.copy(punto = p(-90, 0)), vias), "la esquina está lejos: todavía no")
        assertNull(Guia.invitar(sur + lugar("d", 115, 380), este.copy(punto = p(160, 0)), vias), "ya pasó la esquina")
    }
    @Test fun `si dobla lo confirma, y para el otro lado no`() {
        val h = lugar("Casa", 115, -300); val a = Aqui(p(100, -50), 180.0, "Francisco Borges", null)
        assertTrue(Guia.confirmar(h, "Francisco Borges", a, vias)!!.startsWith("Va bien, ya está en la calle Francisco Borges. Siga"))
        assertNull(Guia.confirmar(h, "Francisco Borges", a.copy(rumbo = 0.0), vias)); assertNull(Guia.confirmar(h, "Francisco Borges", este, vias))
    }
    @Test fun `dice primero de que esta hablando`() {
        val c = Hallazgo("c", Tipo.CALLE, "Juan Bautista Alberdi", "x", "f", "https://x", "cartel", calle = "Juan Bautista Alberdi")
        assertTrue(Guia.presentar(c, este, vias).startsWith("Va por la calle Juan Bautista Alberdi. Le hablo del nombre de la calle"))
        val l = c.copy(tipo = Tipo.LOCAL, titulo = "La Escuela", calle = "Corrientes", altura = 1441)
        assertEquals("Acá, sobre la calle Corrientes, a la altura del 1400: La Escuela", Guia.presentar(l, este, vias))
        assertEquals(emptyList(), Guia.deAca(listOf(c, l), este, vias), "son de otra calle")
        assertEquals("la avenida del Libertador", Guia.nombrar("Av. del Libertador")); assertEquals("la calle Roque Sáenz Peña", Guia.nombrar("Roque Sáenz Peña"))
    }
    @Test fun `espacia las historias, salvo lo que se pierde al pasar`() {
        val calle = Hallazgo("c", Tipo.CALLE, "c", "x", "f", "https://x", "cartel", calle = "Córdoba"); val l = lugar("l", 0, 0)
        assertTrue(Guia.puedeContar(null, p(0, 0), listOf(calle))); assertFalse(Guia.puedeContar(null, p(0, 0), emptyList()))
        assertFalse(Guia.puedeContar(p(0, 0), p(60, 0), listOf(calle))); assertTrue(Guia.puedeContar(p(0, 0), p(60, 0), listOf(l)))
        assertTrue(Guia.puedeContar(p(0, 0), p(60, 0), List(4) { calle }))
        assertFalse(Guia.puedeContar(p(0, 0), p(5, 0), listOf(l), 20)); assertTrue(Guia.puedeContar(p(0, 0), p(5, 0), listOf(l), 90), "se paró a escuchar")
    }
    @Test fun `un barrio no esta a dos cuadras`() {
        fun t(titulo: String, texto: String) = Explorar.clasificar(lugar(titulo, 100, 100).copy(texto = texto), "Avenida Maipú").tipo
        assertEquals(Tipo.ZONA, t("Olivos (Buenos Aires)", "Olivos es una localidad del partido de Vicente López.")); assertEquals(Tipo.ZONA, t("Vicente López", "Vicente López es uno de los 135 partidos. Es un partido."))
        assertEquals(Tipo.CALLE, t("Avenida Maipú (Vicente López)", "La avenida Maipú es una arteria."))
        assertEquals(Tipo.LUGAR, t("Quinta", "La quinta es la residencia del presidente, en la ciudad de Olivos."))
    }
}

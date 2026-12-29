package ar.caminata.nucleo

import kotlin.test.*

class ExplorarTest {
    private val aca = Punto(-34.5, -58.48)
    private fun h(id: String, tipo: Tipo = Tipo.LOCAL, m: Int? = null) = Hallazgo(id, tipo, id, "x".repeat(60), "f", "https://x", "cartel", metros = m)
    private fun local(id: String, calle: String, desde: Int? = null, hasta: Int? = null) = HistoriaLocal(listOf(calle), desde, hasta, listOf("olivos"), h(id))

    @Test fun `un grado de latitud son 111 km`() = assertEquals(111_195.0, Explorar.metros(Punto(0.0, 0.0), Punto(1.0, 0.0)), 1.0)

    @Test fun `busca al moverse y no con mala senal`() {
        assertTrue(Explorar.debeBuscar(null, aca, 10.0))
        assertFalse(Explorar.debeBuscar(aca, Punto(-34.5002, -58.48), 10.0))
        assertTrue(Explorar.debeBuscar(aca, Punto(-34.5006, -58.48), 10.0))
        assertFalse(Explorar.debeBuscar(null, aca, 90.0))
    }
    @Test fun `reconoce la calle como la escribe el telefono`() {
        val hs = listOf(local("m", "maipu"), local("e", "entre rios"))
        fun ids(c: String?, z: String = "Olivos") = Explorar.locales(hs, Lugar(c, null, listOf(z))).map { it.id }
        assertEquals(listOf("m"), ids("Av. Maipú")); assertEquals(listOf("m"), ids("Avenida Maipú"))
        assertEquals(listOf("e"), ids("Entre Ríos")); assertEquals(emptyList(), ids(null))
        assertEquals(emptyList(), ids("Av. Maipú", "Recoleta"), "misma calle en otro barrio")
    }
    @Test fun `la altura importa`() {
        val hs = listOf(local("toda", "corrientes"), local("escuela", "corrientes", 1380, 1500))
        fun ids(n: Int?) = Explorar.locales(hs, Lugar("Corrientes", n, listOf("Olivos"))).map { it.id }
        assertEquals(listOf("escuela", "toda"), ids(1441)); assertEquals(listOf("toda"), ids(500)); assertEquals(listOf("toda"), ids(null))
    }
    @Test fun `ordena y no repite`() = assertEquals(
        listOf("a", "cerca", "lejos", "calle", "arbol"),
        Explorar.ordenar(listOf(h("arbol", Tipo.ARBOL), h("lejos", Tipo.LUGAR, 90), h("calle", Tipo.CALLE), h("cerca", Tipo.LUGAR, 20), h("a"), h("a"), h("ya")), setOf("ya")).map { it.id },
    )
    @Test fun `limpia el nombre de la calle`() {
        assertEquals("San Martín", Explorar.nombrePropio("Av. Gral. San Martín"))
        assertEquals("Juan Bautista Alberdi", Explorar.nombrePropio("Juan Bautista Alberdi"))
    }
    @Test fun `recorta en fin de oracion`() {
        val t = "Miguel de Azcuénaga (Buenos Aires, 1754) fue un militar. " + "Otra oración larga. ".repeat(40)
        val r = Explorar.recortar(t)
        assertTrue(r.startsWith("Miguel de Azcuénaga fue un militar.")); assertTrue(r.endsWith("larga.")); assertTrue(r.length <= Explorar.LARGO_MAXIMO)
    }
    @Test fun `descarta homonimos de otro pais`() {
        assertTrue(Explorar.esDelPais("fue un militar argentino")); assertTrue(Explorar.esDelPais("Virreinato del Río de la Plata"))
        assertFalse(Explorar.esDelPais("es un futbolista español"))
    }
    @Test fun `la salud no promete de mas`() {
        val todos = Salud.para(6000); assertEquals(todos.size - 2, Salud.para(null).size); assertEquals(todos.size - 1, Salud.para(4400).size)
        assertEquals(todos.size, todos.map { it.titulo }.toSet().size)
        for (b in todos) { assertTrue(b.enlace.startsWith("https://"), b.titulo); assertTrue(b.fuente.contains(Regex("20[0-9]{2}")), b.titulo); assertFalse(Regex("cura|garantiza|evita que").containsMatchIn(b.texto), b.titulo) }
    }
    @Test fun `el dato cambia cada dia y se recorren todos sin repetir`() {
        val d = Salud.para(null)
        assertNotEquals(Salud.elDe(20000, 0, d), Salud.elDe(20001, 0, d))
        assertEquals(d.toSet(), d.indices.map { Salud.elDe(20000, it, d) }.toSet())
    }
}

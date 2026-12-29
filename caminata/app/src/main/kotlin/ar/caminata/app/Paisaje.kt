package ar.caminata.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.*
import kotlin.random.Random

private fun Color.por(o: Color) = Color(red * o.red, green * o.green, blue * o.blue, alpha)

/** La costa del río a pantalla completa, con la luz del momento. Sin `materia` se pinta lisa: es lo primero que se ve y lo que se desenfoca. */
fun DrawScope.paisaje(luz: Luz, materia: Materia? = null) = clipRect {
    val w = size.width; val h = size.height
    val hz = h * Materia.HORIZONTE
    fun t(c: Long) = Color(c).por(luz.ambiente)
    fun halo(c: Color, x: Float, y: Float, r: Float) = drawCircle(Brush.radialGradient(listOf(c, c.copy(alpha = 0f)), Offset(x, y), r), r, Offset(x, y))
    /** Mancha ovalada de borde suave, apoyada en el piso. */
    fun mancha(c: Color, x: Float, y: Float, rx: Float, ry: Float) = withTransform({ scale(1f, ry / rx, Offset(x, y)) }) { drawCircle(Brush.radialGradient(0f to c, .55f to c.copy(alpha = c.alpha * .7f), 1f to c.copy(alpha = 0f), center = Offset(x, y), radius = rx), rx, Offset(x, y)) }
    val oscuro = ((-2f - luz.altura) / 8f).coerceIn(0f, 1f)
    val dorado = (1 - abs(luz.altura - 3f) / 14f).coerceIn(0f, 1f)
    val velo = 1 - luz.nubes * .75f

    // Cielo
    drawRect(Brush.verticalGradient(0f to luz.cielo[0], .45f to luz.cielo[1], .80f to luz.cielo[2], 1f to luz.cielo[3], endY = hz), size = Size(w, hz + 1))
    val azar = Random(7)
    if (oscuro > 0f) repeat(120) {
        val x = azar.nextFloat() * w; val y = azar.nextFloat().pow(1.4f) * hz * .92f; val b = azar.nextFloat()
        drawCircle(Color.White.copy(alpha = oscuro * velo * (.25f + .7f * b)), w * (.0010f + .0018f * b * b), Offset(x, y))
    }

    // Sol: el mismo lugar desde donde ilumina los materiales.
    val solX = w * Foco.solX(luz); val solY = h * Foco.solY(luz)
    if (luz.altura > -8f) {
        halo(luz.brillo.copy(alpha = (.45f + .40f * dorado) * velo), solX, solY, w * (.70f + .35f * dorado))
        halo(luz.brillo.copy(alpha = .75f * velo), solX, solY, w * .20f)
        if (!luz.lluvia && luz.altura > -3f) drawCircle(mezclar(Color(0xFFFFFBEA), Color(0xFFFFD27A), dorado).copy(alpha = velo.coerceAtLeast(.35f)), w * .052f, Offset(solX, solY))
    }
    // Luna, con la fase del día. En el hemisferio sur crece desde la izquierda.
    if (oscuro > 0f && !luz.lluvia) {
        val c = Offset(w * Foco.LUNA_X, h * Foco.LUNA_Y); val r = w * .055f
        val lleno = (1 - cos(luz.luna * 2 * PI.toFloat())) / 2
        halo(Color(0xFFDCE6FF).copy(alpha = .38f * oscuro * lleno * velo), c.x, c.y, w * .42f)
        drawCircle(Color(0xFFDCE6FF).copy(alpha = .07f * oscuro), r, c)
        val crece = luz.luna < .5f
        val fase = Path().apply {
            val n = 32
            for (i in 0..n) { val a = -PI / 2 + PI * i / n; val s = if (crece) -1 else 1; val x = c.x + s * r * cos(a).toFloat(); val y = c.y + r * sin(a).toFloat(); if (i == 0) moveTo(x, y) else lineTo(x, y) }
            for (i in n downTo 0) { val a = -PI / 2 + PI * i / n; val s = if (crece) -1 else 1; lineTo(c.x + s * r * cos(a).toFloat() * (1 - 2 * lleno), c.y + r * sin(a).toFloat()) }
            close()
        }
        drawPath(fase, Color(0xFFFBF6E3).copy(alpha = oscuro))
    }

    // Nubes: muchas manchas suaves, claras arriba y con sombra abajo
    val nube = Random(21); val cuantas = (luz.nubes * 13).roundToInt()
    repeat(cuantas) {
        val cx = nube.nextFloat() * w * 1.2f - w * .1f; val cy = hz * (.12f + .68f * nube.nextFloat()); val e = w * (.10f + .16f * nube.nextFloat()) * (.6f + .5f * luz.nubes)
        val clara = mezclar(mezclar(if (luz.lluvia) Color(0xFFC2CCD0) else Color.White, luz.cielo[2], .18f + .5f * oscuro), luz.brillo, .25f * dorado).por(mezclar(Color.White, luz.ambiente, .75f))
        val sombra = mezclar(luz.cielo[1], clara, if (luz.lluvia) .35f else .55f)
        repeat(14) { val a = nube.nextFloat() * 2 - 1; val s = 1 - a * a; val r = e * (.22f + .30f * s * nube.nextFloat()); halo(sombra.copy(alpha = .34f), cx + a * e, cy + e * .10f, r) }
        repeat(18) { val a = nube.nextFloat() * 2 - 1; val s = 1 - a * a; val r = e * (.18f + .30f * s * nube.nextFloat()); halo(clara.copy(alpha = .46f), cx + a * e * .9f, cy - e * .16f * s * nube.nextFloat(), r) }
    }

    // La ciudad a lo lejos, apenas asomada en la bruma
    val lejos = mezclar(t(0xFF7F95A3), luz.cielo[3], .52f)
    val edificios = Random(5); var x = w * .50f
    while (x < w) {
        val bw = w * (.012f + .022f * edificios.nextFloat()); val bh = h * (.006f + .030f * edificios.nextFloat().pow(2) * ((x / w - .42f) * 1.7f))
        drawRect(lejos, Offset(x, hz - bh), Size(bw + 1, bh + 1))
        if (oscuro > 0f) repeat(3) { drawRect(Color(0xFFFFD98A).copy(alpha = oscuro * .85f), Offset(x + bw * edificios.nextFloat() * .8f, hz - bh * edificios.nextFloat()), Size(w * .0032f, w * .0032f)) }
        x += bw + w * .004f * edificios.nextFloat()
    }

    // Río color de león: refleja el cielo cerca del horizonte
    val rio = t(0xFFB98D60)
    drawRect(Brush.verticalGradient(0f to mezclar(rio, luz.cielo[3], .62f), .35f to mezclar(rio, luz.cielo[2], .34f), 1f to mezclar(rio, luz.cielo[1], .14f), startY = hz, endY = h * .66f), Offset(0f, hz), Size(w, h * .3f))
    fun lamina(i: ImageBitmap, x: Float, y: Float, an: Float, al: Float, modo: BlendMode = BlendMode.SrcOver, fuerza: Float = 1f) =
        drawImage(i, dstOffset = IntOffset(x.roundToInt(), y.roundToInt()), dstSize = IntSize(an.roundToInt(), al.roundToInt()), alpha = fuerza, blendMode = modo, filterQuality = FilterQuality.Medium)
    materia?.let { lamina(it.agua, 0f, hz, w, h * (Materia.FIN_AGUA - Materia.HORIZONTE)) }
    val olas = Random(11)
    if (materia == null) repeat(110) {
        val p = olas.nextFloat().pow(1.6f); val y = hz + h * .20f * p + 1; val largo = w * (.015f + .09f * p) * (.5f + olas.nextFloat()); val ox = olas.nextFloat() * w
        drawLine((if (it % 3 == 0) Color.White else luz.cielo[2]).copy(alpha = .10f + .16f * p), Offset(ox, y), Offset(ox + largo, y), h * (.0006f + .0016f * p), StrokeCap.Round)
    }
    // Camino de luz sobre el agua, del sol o de la luna
    val reflejo = if (luz.altura > -4f) (.30f + .62f * dorado) * velo else if (luz.lluvia) 0f else .55f * oscuro * velo
    val rx = if (luz.altura > -4f) solX else w * .74f
    if (materia == null) repeat(64) {
        val p = it / 64f; val y = hz + h * .19f * p + 1; val a = w * (.018f + .085f * p) * (.35f + olas.nextFloat())
        val o = rx + (olas.nextFloat() - .5f) * w * (.02f + .09f * p)
        drawLine((if (luz.noche) Color(0xFFE8EEFF) else mezclar(luz.brillo, Color.White, .35f)).copy(alpha = reflejo * (1 - p * .6f)), Offset(o - a / 2, y), Offset(o + a / 2, y), h * (.0010f + .0020f * p), StrokeCap.Round)
    }

    // Veleros con su reflejo
    fun velero(bx: Float, by: Float, e: Float, vela: Long) {
        val v = mezclar(Color.White, luz.brillo, .22f).por(mezclar(luz.ambiente, Color.White, .25f)); val c = t(vela)
        fun tri(col: Color, vararg p: Float) = drawPath(Path().apply { moveTo(bx + p[0] * e, by + p[1] * e); lineTo(bx + p[2] * e, by + p[3] * e); lineTo(bx + p[4] * e, by + p[5] * e); close() }, col)
        drawPath(Path().apply { moveTo(bx, by + .1f * e); lineTo(bx + .5f * e, by + .1f * e); lineTo(bx + .1f * e, by + .85f * e); close() }, v.copy(alpha = .26f))
        drawPath(Path().apply { moveTo(bx + .03f * e, by - 1.3f * e); quadraticTo(bx + .48f * e, by - .7f * e, bx + .56f * e, by - .08f * e); lineTo(bx + .03f * e, by - .08f * e); close() }, v)
        tri(c, -.03f, -1.12f, -.03f, -.08f, -.42f, -.08f)
        drawPath(Path().apply { moveTo(bx - .5f * e, by - .03f * e); lineTo(bx + .66f * e, by - .03f * e); quadraticTo(bx + .5f * e, by + .17f * e, bx + .3f * e, by + .17f * e); lineTo(bx - .3f * e, by + .17f * e); close() }, t(0xFF2F3E3A))
    }
    velero(w * .565f, hz + h * .020f, w * .040f, 0xFFD9A441)
    velero(w * .40f, hz + h * .052f, w * .085f, 0xFFB5482E)

    // Costa: tres planos de pasto, del más lejano al más cercano
    fun contorno(y0: Float, c1: Float, c2: Float, y1: Float) = Path().apply {
        moveTo(0f, h * y0); cubicTo(w * .30f, h * c1, w * .65f, h * c2, w, h * y1); lineTo(w, h); lineTo(0f, h); close()
    }
    fun loma(y0: Float, c1: Float, c2: Float, y1: Float, arriba: Color, abajo: Color) = drawPath(contorno(y0, c1, c2, y1), Brush.verticalGradient(listOf(arriba, abajo), startY = h * min(y0, y1), endY = h * 1f))
    val pasto = mezclar(t(0xFF8FB35E), luz.brillo, .22f * dorado)
    // Arboleda lejana sobre la costa izquierda
    val bosque = Random(3)
    repeat(46) { val p = bosque.nextFloat(); drawCircle(mezclar(t(0xFF55774A), luz.cielo[3], .34f - .14f * bosque.nextFloat()), w * (.020f + .024f * (1 - p)), Offset(w * .34f * p, h * (.512f + .012f * p) - w * .030f * (1 - p) * bosque.nextFloat() * 2)) }
    loma(.515f, .520f, .575f, .555f, mezclar(pasto, luz.cielo[3], .20f), t(0xFF6E9350))
    loma(.560f, .600f, .575f, .610f, pasto, t(0xFF557B41))

    fun piso(i: ImageBitmap) = lamina(i, 0f, h * Materia.INICIO_SUELO, w, h * (1 - Materia.INICIO_SUELO), BlendMode.Overlay)
    materia?.let { m -> clipPath(contorno(.515f, .520f, .575f, .555f)) { piso(m.pasto) } }

    // Sendero en S que se angosta hacia el agua
    val sendero = Path().apply {
        moveTo(w * .16f, h * 1.01f); cubicTo(w * .20f, h * .84f, w * .84f, h * .76f, w * .66f, h * .655f); cubicTo(w * .60f, h * .615f, w * .50f, h * .600f, w * .53f, h * .562f)
        lineTo(w * .555f, h * .562f); cubicTo(w * .545f, h * .600f, w * .70f, h * .610f, w * .765f, h * .655f); cubicTo(w * 1.02f, h * .78f, w * .68f, h * .86f, w * .74f, h * 1.01f); close()
    }
    drawPath(sendero, Brush.verticalGradient(listOf(mezclar(t(0xFFF6E8CC), luz.brillo, .25f * dorado).copy(alpha = 0f), mezclar(t(0xFFF6E8CC), luz.brillo, .25f * dorado), t(0xFFE8D4AD), t(0xFFDCC59C)), startY = h * .555f, endY = h))

    materia?.let { m -> clipPath(sendero) { piso(m.sendero) } }

    // Sombras largas cuando el sol está bajo
    val baja = (1 - luz.altura / 60f).coerceIn(.15f, 1f) * if (luz.altura > 0) velo else .25f
    fun sombra(px: Float, py: Float, r: Float) {
        val corre = (px - solX) / w * r * 1.6f * baja
        mancha(t(0xFF24361F).copy(alpha = .55f * velo.coerceAtLeast(.4f)), px + corre / 2, py + r * .05f, r * 1.15f + abs(corre) / 2, r * .26f)
    }

    /** Copa hecha de hojas: sombra abajo, luz del lado del sol. */
    fun arbol(px: Float, base: Float, e: Float, alto: Float, tonos: List<Long>, semilla: Int) {
        val r = Random(semilla); val cy = base - alto
        sombra(px, base, e * .95f)
        val tronco = t(0xFF5D4632)
        val palo = Path().apply {
            moveTo(px - e * .10f, base + e * .02f); cubicTo(px - e * .03f, base - alto * .3f, px - e * .07f, base - alto * .5f, px - e * .22f, cy)
            lineTo(px + e * .24f, cy); cubicTo(px + e * .05f, base - alto * .5f, px + e * .05f, base - alto * .3f, px + e * .12f, base + e * .02f); close()
        }
        drawPath(palo, Brush.horizontalGradient(listOf(tronco, mezclar(tronco, Color.Black, .35f)), startX = px - e * .12f, endX = px + e * .12f))
        if (materia != null) {
            clipPath(palo) { var y = base - alto; val paso = e * .9f; while (y < base + e * .05f) { lamina(materia.corteza, px - e * .24f, y, e * .48f, paso, BlendMode.Overlay); y += paso } }
            lamina(if (tonos[0] == 0xFF6A5590) materia.jacaranda else materia.arbol, px - 1.15f * e, cy - 1.0f * e, 2.3f * e, 2.0f * e)
            return
        }
        val lado = if (solX < px) -1f else 1f
        val capas = listOf(Triple(tonos[0], 110, .15f), Triple(tonos[1], 420, .068f), Triple(tonos[2], 420, .036f))
        capas.forEachIndexed { k, (tono, n, hoja) ->
            repeat(n) {
                val a = r.nextFloat() * 2 * PI.toFloat(); val d = sqrt(r.nextFloat()) * (1 - .10f * k)
                val ox = cos(a) * d * e; val oy = sin(a) * d * e * .72f
                if (k > 0 && (ox * lado - oy) < e * ((k - 1.9f) * .75f + .9f * (r.nextFloat() - .5f))) return@repeat
                val c = mezclar(mezclar(t(tono), t(tonos[max(k - 1, 0)]), r.nextFloat() * .7f), luz.brillo, if (k == 2) .08f + .26f * dorado * velo else 0f)
                drawOval(c.copy(alpha = if (k == 0) 1f else .85f), Offset(px + ox + lado * e * .05f * k - e * hoja, cy + oy - e * .05f * k - e * hoja * .8f), Size(2 * e * hoja, 1.6f * e * hoja))
            }
        }
    }
    arbol(w * .92f, h * .635f, w * .20f, h * .135f, listOf(0xFF6A5590, 0xFF8F78BF, 0xFFBCA8E2), 4) // jacarandá
    val petalos = Random(9)
    repeat(46) { drawCircle(t(0xFFB7A2DF).copy(alpha = .8f), w * .004f * (.6f + petalos.nextFloat()), Offset(w * (.72f + .28f * petalos.nextFloat()), h * (.628f + .030f * petalos.nextFloat()))) }

    // Farol: se prende cuando cae el sol
    val fx = w * .47f; val fy = h * .640f; val fa = h * .115f
    drawLine(t(0xFF26332F), Offset(fx, fy), Offset(fx, fy - fa), w * .010f, StrokeCap.Round)
    drawLine(t(0xFF26332F), Offset(fx - w * .024f, fy - fa), Offset(fx + w * .024f, fy - fa), w * .010f, StrokeCap.Round)
    if (oscuro > 0f) { halo(Color(0xFFFFC765).copy(alpha = .62f * oscuro), fx, fy - fa - w * .02f, w * .26f); mancha(Color(0xFFFFD27A).copy(alpha = .50f * oscuro), fx, fy, w * .34f, h * .034f) }
    drawCircle(mezclar(t(0xFFF1EBDB), Color(0xFFFFEDB8), oscuro), w * .022f, Offset(fx, fy - fa - w * .022f))

    loma(.735f, .700f, .800f, .835f, t(0xFF62893F).copy(alpha = .0f), t(0xFF2F4F2A).copy(alpha = .75f))
    arbol(w * .07f, h * .700f, w * .33f, h * .330f, listOf(0xFF2F4F2C, 0xFF4C7440, 0xFF8FB45A), 2)

    // Pastos y flores del primer plano
    val cerca = Random(13)
    repeat(150) {
        val gx = cerca.nextFloat() * w; val gy = h * (.80f + .21f * cerca.nextFloat()); val g = h * (.012f + .022f * cerca.nextFloat()); val d = (cerca.nextFloat() - .5f) * g
        drawLine(t(if (it % 3 == 0) 0xFF7FA650 else 0xFF40662F).copy(alpha = .7f), Offset(gx, gy), Offset(gx + d, gy - g), w * .0045f, StrokeCap.Round)
        if (it % 9 == 0) drawCircle(t(if (it % 2 == 0) 0xFFF6D25A else 0xFFF4F0E6), w * .008f, Offset(gx + d, gy - g))
    }

    if (luz.lluvia) { val gota = Random(17); repeat(170) { val gx = gota.nextFloat() * w * 1.1f; val gy = gota.nextFloat() * h; val g = h * (.012f + .020f * gota.nextFloat()); drawLine(Color.White.copy(alpha = .16f + .20f * gota.nextFloat()), Offset(gx, gy), Offset(gx - g * .22f, gy + g), w * .0028f, StrokeCap.Round) } }
    // Un último baño de luz que une todo
    if (luz.altura > -6f) halo(luz.brillo.copy(alpha = (.08f + .24f * dorado) * velo), solX, solY, h * .8f)
}

private fun mezclar(a: Color, b: Color, t: Float) = lerp(a, b, t.coerceIn(0f, 1f))

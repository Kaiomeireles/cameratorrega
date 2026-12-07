@file:Suppress("MagicNumber", "LongMethod", "LongParameterList", "CyclomaticComplexMethod")

package br.com.gavision.afericao.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import br.com.gavision.afericao.core.Vec2
import br.com.gavision.afericao.diagnostics.DebugSettings
import br.com.gavision.afericao.diagnostics.FaceRegions
import br.com.gavision.afericao.diagnostics.InspectedLandmark
import br.com.gavision.afericao.diagnostics.LandmarkCategory
import br.com.gavision.afericao.diagnostics.Layer
import br.com.gavision.afericao.framing.ViewTransform
import br.com.gavision.afericao.tracking.FaceMesh
import br.com.gavision.afericao.vision.Connectors
import kotlin.math.cos
import kotlin.math.sin

/** Uma cor por categoria de reconhecimento (secao 15.1). */
object Palette {
    val oval = Color(0xFFFFEB3B)
    val eye = Color(0xFF00E676)
    val iris = Color(0xFF00E5FF)
    val brow = Color(0xFFFF9100)
    val nose = Color(0xFFE040FB)
    val lips = Color(0xFFFF4081)
    val other = Color(0xFF90A4AE)
    val body = Color(0xFF69F0AE)
    val faceBox = Color(0xFF448AFF)
    val bodyBox = Color(0xFF76FF03)
    val pupilMediaPipe = Color(0xFFFF1744)
    val pupilRefined = Color.White
    val pupilStable = Color(0xFFFFD600)
    val gaze = Color(0xFFFF6E40)
    val grid = Color(0x33FFFFFF)
    val axis = Color(0x88FFFFFF)

    fun of(c: LandmarkCategory) =
        when (c) {
            LandmarkCategory.FACE_OVAL -> oval
            LandmarkCategory.EYE -> eye
            LandmarkCategory.IRIS -> iris
            LandmarkCategory.BROW -> brow
            LandmarkCategory.NOSE -> nose
            LandmarkCategory.LIPS -> lips
            LandmarkCategory.BODY -> body
            LandmarkCategory.FACE_OTHER -> other
        }
}

private fun ViewTransform.o(p: Vec2): Offset = toScreen(p).let { Offset(it.x.toFloat(), it.y.toFloat()) }

private fun DrawScope.lines(
    t: ViewTransform,
    pts: List<Vec2>,
    pairs: List<Pair<Int, Int>>,
    color: Color,
    width: Float,
) {
    if (pairs.isEmpty()) return
    val arr = ArrayList<Offset>(pairs.size * 2)
    for ((a, b) in pairs) {
        if (a >= pts.size || b >= pts.size) continue
        arr += t.o(pts[a])
        arr += t.o(pts[b])
    }
    drawPoints(arr, PointMode.Lines, color, width)
}

private fun DrawScope.arrow(
    from: Offset,
    to: Offset,
    color: Color,
    width: Float,
) {
    drawLine(color, from, to, width)
    val ang = kotlin.math.atan2((to.y - from.y).toDouble(), (to.x - from.x).toDouble())
    for (s in listOf(-0.5, 0.5)) {
        val a = ang + Math.PI + s
        drawLine(color, to, Offset(to.x + (14 * cos(a)).toFloat(), to.y + (14 * sin(a)).toFloat()), width)
    }
}

private fun DrawScope.label(
    text: String,
    at: Offset,
    color: Color,
    sizePx: Float,
) {
    val paint =
        android.graphics.Paint().apply {
            this.color = android.graphics.Color.argb((color.alpha * 255).toInt(), (color.red * 255).toInt(), (color.green * 255).toInt(), (color.blue * 255).toInt())
            textSize = sizePx
            isAntiAlias = true
        }
    drawContext.canvas.nativeCanvas.drawText(text, at.x, at.y, paint)
}

fun DrawScope.drawGrid(
    t: ViewTransform,
    w: Int,
    h: Int,
) {
    val step = 100
    var x = 0
    while (x <= w) {
        drawLine(if (x == w / 2 / step * step) Palette.axis else Palette.grid, t.o(Vec2(x.toDouble(), 0.0)), t.o(Vec2(x.toDouble(), h.toDouble())), 1f)
        x += step
    }
    var y = 0
    while (y <= h) {
        drawLine(Palette.grid, t.o(Vec2(0.0, y.toDouble())), t.o(Vec2(w.toDouble(), y.toDouble())), 1f)
        y += step
    }
    // eixos centrais da captura
    drawLine(Palette.axis, t.o(Vec2(w / 2.0, 0.0)), t.o(Vec2(w / 2.0, h.toDouble())), 2f)
    drawLine(Palette.axis, t.o(Vec2(0.0, h / 2.0)), t.o(Vec2(w.toDouble(), h / 2.0)), 2f)
}

fun DrawScope.drawRoi(
    t: ViewTransform,
    w: Int,
    h: Int,
) {
    fun rect(
        x0: Double,
        y0: Double,
        x1: Double,
        y1: Double,
        c: Color,
    ) {
        val pts = listOf(Vec2(x0, y0), Vec2(x1, y0), Vec2(x1, y1), Vec2(x0, y1), Vec2(x0, y0)).map { t.o(it) }
        for (i in 0 until 4) drawLine(c, pts[i], pts[i + 1], 3f)
    }
    rect(0.0, 0.0, w.toDouble(), h.toDouble(), Color(0xFF29B6F6)) // area original da captura
    val c = t.crop
    rect(c.x, c.y, c.x + c.width, c.y + c.height, Color(0xFFFFCA28)) // area visivel apos recorte
}

fun DrawScope.drawFace(
    t: ViewTransform,
    s: DebugState,
    cfg: DebugSettings,
) {
    val face = s.face ?: return
    val pts = face.landmarks.map { Vec2(it.x * face.imageWidth, it.y * face.imageHeight) }
    if (cfg.isOn(Layer.FACE_MESH)) lines(t, pts, Connectors.tesselation, Color(0x55B0BEC5), 1f)
    if (cfg.isOn(Layer.FACE_CONTOURS)) {
        lines(t, pts, Connectors.faceOval, Palette.oval, 3f)
        lines(t, pts, Connectors.eyes, Palette.eye, 3f)
        lines(t, pts, Connectors.irises, Palette.iris, 3f)
        lines(t, pts, Connectors.brows, Palette.brow, 3f)
        lines(t, pts, Connectors.lips, Palette.lips, 2f)
        // ponte nasal
        lines(t, pts, listOf(168 to 6, 6 to 197, 197 to 195, 195 to 5, 5 to 4), Palette.nose, 3f)
    }
    if (cfg.isOn(Layer.FACE_POINTS)) {
        val groups = pts.indices.groupBy { FaceRegions.of(it) }
        for ((cat, idx) in groups) drawPoints(idx.map { t.o(pts[it]) }, PointMode.Points, Palette.of(cat), 5f)
    }
    if (cfg.isOn(Layer.LANDMARK_NUMBERS)) {
        pts.forEachIndexed { i, p -> label(i.toString(), t.o(p) + Offset(3f, -3f), Palette.of(FaceRegions.of(i)), 13f) }
    }
    if (cfg.isOn(Layer.BOUNDING_BOXES)) {
        val b = box(pts)
        val corners = listOf(Vec2(b[0], b[1]), Vec2(b[2], b[1]), Vec2(b[2], b[3]), Vec2(b[0], b[3]), Vec2(b[0], b[1])).map { t.o(it) }
        for (i in 0 until 4) drawLine(Palette.faceBox, corners[i], corners[i + 1], 3f)
    }
    if (cfg.isOn(Layer.CENTER_LINES)) drawFaceGuides(t, pts)
}

private fun box(pts: List<Vec2>) = doubleArrayOf(pts.minOf { it.x }, pts.minOf { it.y }, pts.maxOf { it.x }, pts.maxOf { it.y })

private fun DrawScope.drawFaceGuides(
    t: ViewTransform,
    pts: List<Vec2>,
) {
    fun ext(
        a: Vec2,
        b: Vec2,
        k: Double,
    ): Pair<Vec2, Vec2> {
        val d = b - a
        return (a - d * k) to (b + d * k)
    }
    // linha central facial (testa -> queixo), prolongada
    val (m0, m1) = ext(pts[FaceMesh.FOREHEAD_TOP], pts[FaceMesh.CHIN], 0.3)
    drawLine(Color(0xFFE040FB), t.o(m0), t.o(m1), 2f)
    // linha horizontal pupilar
    val (p0, p1) = ext(pts[FaceMesh.IRIS_CENTER_A], pts[FaceMesh.IRIS_CENTER_B], 1.0)
    drawLine(Color(0xFFFF1744), t.o(p0), t.o(p1), 2f)
    // pares simetricos (cantos dos olhos, boca, laterais do rosto)
    for ((a, b) in listOf(33 to 263, 133 to 362, 61 to 291, 234 to 454, 70 to 300, 105 to 334)) {
        drawLine(Color(0x66FFFFFF), t.o(pts[a]), t.o(pts[b]), 1f)
    }
}

fun DrawScope.drawBody(
    t: ViewTransform,
    s: DebugState,
    cfg: DebugSettings,
) {
    val pose = s.pose ?: return
    val pts = pose.landmarks.map { Vec2(it.x * pose.imageWidth, it.y * pose.imageHeight) }
    lines(t, pts, Connectors.skeleton, Palette.body, 4f)
    pose.landmarks.forEachIndexed { i, l ->
        val a = ((l.visibility ?: 1.0).coerceIn(0.15, 1.0)).toFloat()
        drawCircle(Palette.body.copy(alpha = a), 7f, t.o(pts[i]))
        if (cfg.isOn(Layer.LANDMARK_NUMBERS)) label(i.toString(), t.o(pts[i]) + Offset(8f, -6f), Palette.body, 16f)
    }
    if (cfg.isOn(Layer.BOUNDING_BOXES)) {
        val b = box(pts)
        val c = listOf(Vec2(b[0], b[1]), Vec2(b[2], b[1]), Vec2(b[2], b[3]), Vec2(b[0], b[3]), Vec2(b[0], b[1])).map { t.o(it) }
        for (i in 0 until 4) drawLine(Palette.bodyBox, c[i], c[i + 1], 3f)
    }
}

fun DrawScope.drawEyes(
    t: ViewTransform,
    s: DebugState,
    cfg: DebugSettings,
) {
    if (cfg.isOn(Layer.EYE_TRACKING)) {
        for (p in s.pupils) {
            val o = t.o(p.mediapipe)
            drawLine(Palette.pupilMediaPipe, o - Offset(16f, 0f), o + Offset(16f, 0f), 3f)
            drawLine(Palette.pupilMediaPipe, o - Offset(0f, 16f), o + Offset(0f, 16f), 3f)
            p.refined?.let { drawCircle(Palette.pupilRefined, 8f, t.o(it), style = Stroke(3f)) }
        }
        if (cfg.isOn(Layer.STABILIZATION)) for (st in s.stabilizedPupils) drawCircle(Palette.pupilStable, 11f, t.o(st), style = Stroke(3f))
    }
    val g = s.gaze ?: return
    val face = s.face ?: return
    if (cfg.isOn(Layer.GAZE_VECTORS)) {
        // vetor por olho: deslocamento da iris dentro do olho (eixo da imagem), ampliado para ficar visivel
        val ids = listOf(FaceMesh.IRIS_CENTER_A to (g.ratioHorizontalImageLeftEye to g.ratioVerticalImageLeftEye), FaceMesh.IRIS_CENTER_B to (g.ratioHorizontalImageRightEye to g.ratioVerticalImageRightEye))
        for ((id, r) in ids) {
            val c = face.pixel(id)
            val to = Vec2(c.x + (r.first - 0.5) * 400, c.y + (r.second - 0.5) * 400)
            arrow(t.o(c), t.o(to), Palette.gaze, 4f)
        }
        // olhar combinado (cabeca + olhos) a partir da ponta do nariz, em coordenadas da imagem
        val nose = face.pixel(FaceMesh.NOSE_TIP)
        val cy = g.combinedYawDeg
        val cp = g.combinedPitchDeg
        if (cy != null && cp != null) {
            // yaw do usuario + = direita do usuario = esquerda da imagem (camera de frente)
            val to = Vec2(nose.x - cy * 6, nose.y - cp * 6)
            arrow(t.o(nose), t.o(to), Color(0xFFFFFF00), 5f)
        }
    }
}

fun DrawScope.drawHeadAxes(
    t: ViewTransform,
    s: DebugState,
) {
    val m = s.face?.transform ?: return
    val face = s.face
    val origin = face.pixel(FaceMesh.NOSE_TIP)
    val len = 140.0
    // colunas da matriz (ordem de coluna): x, y (cima), z (para o observador); imagem: y para baixo
    val axes = listOf(Triple(0, Color.Red, "X"), Triple(1, Color.Green, "Y"), Triple(2, Color(0xFF42A5F5), "Z"))
    for ((c, color, name) in axes) {
        val x = m[c * 4].toDouble()
        val y = m[c * 4 + 1].toDouble()
        val n = kotlin.math.sqrt(x * x + y * y + m[c * 4 + 2].toDouble().let { it * it })
        val to = Vec2(origin.x + x / n * len, origin.y - y / n * len)
        arrow(t.o(origin), t.o(to), color, 5f)
        label(name, t.o(to) + Offset(6f, -6f), color, 28f)
    }
}

fun DrawScope.drawInspected(
    t: ViewTransform,
    sel: InspectedLandmark,
) {
    val o = t.o(sel.pixel)
    drawCircle(Color.White, 16f, o, style = Stroke(4f))
    drawCircle(Palette.of(sel.category), 9f, o)
}

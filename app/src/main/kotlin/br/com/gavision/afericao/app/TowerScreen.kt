package br.com.gavision.afericao.app

import android.graphics.Matrix
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.gavision.afericao.core.Vec2
import br.com.gavision.afericao.diagnostics.DiagLine
import br.com.gavision.afericao.diagnostics.Validity
import br.com.gavision.afericao.framing.AdaptiveFramer
import br.com.gavision.afericao.framing.FaceBox
import br.com.gavision.afericao.framing.Guidance
import br.com.gavision.afericao.framing.GuideConfig
import br.com.gavision.afericao.framing.PoseAngles
import br.com.gavision.afericao.framing.PositioningGuide
import br.com.gavision.afericao.framing.ViewTransform
import kotlin.math.hypot

private val Ink = Color(0xFF05080C)
private val Accent = Color(0xFF3DDCFF)
private val Good = Color(0xFF4CF0A8)
private val Warn = Color(0xFFFFC857)
private val Soft = Color(0xFFB8C4CF)

/** Fracao da altura da imagem que o rosto deve ocupar. Guiamento por tamanho aparente, NAO e medida de distancia. */
private const val FACE_FRACTION_MIN = 0.30
private const val FACE_FRACTION_MAX = 0.58

/** Tempo em posicao ideal ate a captura automatica. */
private const val HOLD_SECONDS = 1.6

/** Um resultado congelado. So metricas: nenhuma imagem do rosto e guardada. */
private class Capture(val lines: List<DiagLine>, val details: List<DiagLine>)

private fun faceBoxOf(
    state: DebugState,
    w: Int,
    h: Int,
): FaceBox? {
    val f = state.face ?: return null
    val xs = f.landmarks.map { it.x * w }
    val ys = f.landmarks.map { it.y * h }
    return FaceBox((xs.min() + xs.max()) / 2, (ys.min() + ys.max()) / 2, xs.max() - xs.min(), ys.max() - ys.min())
}

private fun pupilPair(state: DebugState): Pair<Vec2, Vec2>? {
    val stable = state.stabilizedPupils
    if (stable.size == 2) return stable[0] to stable[1]
    val raw = state.pupils
    if (raw.size != 2) return null
    return (raw[0].refined ?: raw[0].mediapipe) to (raw[1].refined ?: raw[1].mediapipe)
}

private fun guidanceFor(
    state: DebugState,
    box: FaceBox?,
    motionPxPerSecond: Double,
    guide: PositioningGuide,
): Guidance {
    val w = state.bitmap.width.toDouble()
    val h = state.bitmap.height.toDouble()
    val base =
        guide.evaluate(
            box,
            w,
            h,
            null,
            state.head?.let { PoseAngles(it.yawDeg, it.pitchDeg, it.rollDeg) },
            motionPxPerSecond,
        )
    if (box == null || base == Guidance.NO_FACE || base == Guidance.FACE_CUT) return base
    val fraction = box.height / h
    return when {
        fraction > FACE_FRACTION_MAX -> Guidance.TOO_CLOSE
        fraction < FACE_FRACTION_MIN -> Guidance.TOO_FAR
        else -> base
    }
}

private fun buildCapture(state: DebugState): Capture {
    val pair = pupilPair(state)
    val pd = pair?.let { hypot(it.first.x - it.second.x, it.first.y - it.second.y) }
    val head = state.head
    val lines =
        listOf(
            DiagLine(
                "Distancia pupilar",
                pd?.let { "%.1f px".format(it) } ?: "indisponivel",
                if (pd != null) Validity.EXPERIMENTAL else Validity.UNAVAILABLE,
                "em pixels da imagem; mm exigem calibracao",
            ),
            DiagLine("Distancia pupilar (mm)", "indisponivel", Validity.UNAVAILABLE, "camera sem calibracao validada"),
            DiagLine(
                "Postura da cabeca",
                head?.let { "yaw %.1f  pitch %.1f  roll %.1f".format(it.yawDeg, it.pitchDeg, it.rollDeg) } ?: "indisponivel",
                if (head != null) Validity.EXPERIMENTAL else Validity.UNAVAILABLE,
                "sinais da matriz ainda nao validados",
            ),
            DiagLine("Olhos", if (state.eyesClosed) "fechados" else "abertos", Validity.VALIDATED),
        )
    // a distancia entre pupilas ja esta nas linhas acima; evita duas linhas com selos de validade diferentes
    return Capture(lines, state.measurementLines.filterNot { it.label.startsWith("Distancia entre pupilas") })
}

@Composable
fun TowerScreen(
    engine: DebugEngine,
    onOpenDiagnostics: (() -> Unit)?,
) {
    val state by engine.state.collectAsState()
    val s = state
    val guide = remember { PositioningGuide(GuideConfig()) }
    var capture by remember { mutableStateOf<Capture?>(null) }
    var readySince by remember { mutableStateOf<Double?>(null) }
    var lastCenter by remember { mutableStateOf<Vec2?>(null) }
    var lastTime by remember { mutableStateOf(0.0) }
    var motion by remember { mutableStateOf(0.0) }
    var canvasSize by remember { mutableStateOf(IntSize(1, 1)) }

    val w = s?.bitmap?.width ?: 1
    val h = s?.bitmap?.height ?: 1
    val box = s?.let { faceBoxOf(it, w, h) }

    // velocidade do rosto em px/s, suavizada: alimenta o criterio "fique parado"
    LaunchedEffect(s?.timeSeconds) {
        if (s == null) return@LaunchedEffect
        val c = box?.let { Vec2(it.centerX, it.centerY) }
        val prev = lastCenter
        val dt = s.timeSeconds - lastTime
        if (c != null && prev != null && dt > 0.0) {
            motion = motion * 0.7 + hypot(c.x - prev.x, c.y - prev.y) / dt * 0.3
        } else if (c == null) {
            motion = 0.0
        }
        lastCenter = c
        lastTime = s.timeSeconds
    }

    val guidance = if (s == null) Guidance.NO_FACE else guidanceFor(s, box, motion, guide)
    val ready = guidance == Guidance.READY && capture == null

    LaunchedEffect(s?.timeSeconds, ready) {
        if (s == null || capture != null) return@LaunchedEffect
        if (!ready) {
            readySince = null
            return@LaunchedEffect
        }
        val since = readySince ?: s.timeSeconds.also { readySince = it }
        if (s.timeSeconds - since >= HOLD_SECONDS) {
            capture = buildCapture(s)
            readySince = null
        }
    }
    val progress = if (ready) readySince?.let { ((s?.timeSeconds ?: it) - it) / HOLD_SECONDS }?.coerceIn(0.0, 1.0) ?: 0.0 else 0.0

    Box(Modifier.fillMaxSize().background(Ink)) {
        if (s == null) {
            Text("Iniciando camera...", color = Soft, fontSize = 18.sp, modifier = Modifier.align(Alignment.Center))
        } else {
            val aspect = canvasSize.width.toDouble() / canvasSize.height
            val framer = remember(w, h, aspect) { AdaptiveFramer(w.toDouble(), h.toDouble(), aspect) }
            var lastT by remember { mutableStateOf(s.timeSeconds) }
            val dt = (s.timeSeconds - lastT).coerceIn(0.001, 0.5)
            lastT = s.timeSeconds
            if (capture == null) framer.update(box?.mirroredHorizontally(w.toDouble()), dt)
            val tf = ViewTransform(w, h, canvasSize.width, canvasSize.height, 0, true, framer.crop)
            val pair = pupilPair(s)
            val accent = if (ready) Good else Accent

            Canvas(Modifier.fillMaxSize()) {
                if (canvasSize.width != size.width.toInt() || canvasSize.height != size.height.toInt()) {
                    canvasSize = IntSize(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1))
                }
                clipRect {
                    val a = tf.toScreenAffine
                    val m =
                        Matrix().apply {
                            setValues(floatArrayOf(a.a.toFloat(), a.b.toFloat(), a.e.toFloat(), a.c.toFloat(), a.d.toFloat(), a.f.toFloat(), 0f, 0f, 1f))
                        }
                    drawContext.canvas.nativeCanvas.drawBitmap(s.bitmap, m, null)
                }
                // moldura oval de posicionamento: escurece o entorno, nao a imagem do rosto
                val ow = size.width * 0.62f
                val oh = ow * 1.28f
                val oc = Offset(size.width / 2, size.height * 0.44f)
                val oval = Path().apply { addOval(androidx.compose.ui.geometry.Rect(oc.x - ow / 2, oc.y - oh / 2, oc.x + ow / 2, oc.y + oh / 2)) }
                clipPath(oval, ClipOp.Difference) { drawRect(Color(0x99000000)) }
                drawOval(accent.copy(alpha = 0.9f), Offset(oc.x - ow / 2, oc.y - oh / 2), Size(ow, oh), style = Stroke(4f))
                if (progress > 0.0) {
                    drawArc(
                        Good,
                        -90f,
                        (360 * progress).toFloat(),
                        false,
                        Offset(oc.x - ow / 2 - 14, oc.y - oh / 2 - 14),
                        Size(ow + 28, oh + 28),
                        style = Stroke(8f, cap = StrokeCap.Round),
                    )
                }
                // linha dos olhos e pupilas: mesma matriz da imagem, portanto sempre alinhadas
                if (pair != null) {
                    val p0 = tf.toScreen(pair.first)
                    val p1 = tf.toScreen(pair.second)
                    drawLine(accent.copy(alpha = 0.7f), Offset(p0.x.toFloat(), p0.y.toFloat()), Offset(p1.x.toFloat(), p1.y.toFloat()), 2f)
                    for (p in listOf(p0, p1)) {
                        drawCircle(accent, 14f, Offset(p.x.toFloat(), p.y.toFloat()), style = Stroke(3f))
                        drawCircle(accent, 3f, Offset(p.x.toFloat(), p.y.toFloat()))
                    }
                }
            }
        }

        Column(Modifier.fillMaxWidth().statusBarsPadding().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("GA VISION", color = Color.White, fontWeight = FontWeight.Light, fontSize = 18.sp, letterSpacing = 6.sp, modifier = Modifier.weight(1f))
                if (onOpenDiagnostics != null) {
                    Text(
                        "diagnostico",
                        color = Soft,
                        fontSize = 12.sp,
                        modifier = Modifier.clip(RoundedCornerShape(50)).clickable { onOpenDiagnostics() }.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
            Box(Modifier.height(14.dp))
            val msg = if (capture != null) "Aferição concluída" else guidance.message
            Text(
                msg,
                color = if (ready || capture != null) Good else Color.White,
                fontSize = 28.sp,
                fontWeight = FontWeight.Light,
                modifier =
                    Modifier.clip(RoundedCornerShape(50)).background(Color(0x990A1016)).padding(horizontal = 28.dp, vertical = 14.dp),
            )
        }

        val c = capture
        if (c == null) {
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (ready) "Mantenha a posição" else "A captura é automática quando a posição estiver ideal",
                    color = Soft,
                    fontSize = 16.sp,
                )
                Box(Modifier.height(16.dp))
                BigButton("Capturar agora", Accent) { s?.let { capture = buildCapture(it) } }
            }
        } else {
            ResultSheet(c, Modifier.align(Alignment.BottomCenter)) {
                capture = null
                readySince = null
            }
        }
    }
}

@Composable
private fun BigButton(
    text: String,
    color: Color,
    onClick: () -> Unit,
) {
    Box(
        Modifier.clip(RoundedCornerShape(50)).background(color).clickable { onClick() }.padding(horizontal = 44.dp, vertical = 22.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Medium) }
}

@Composable
private fun ResultSheet(
    c: Capture,
    modifier: Modifier,
    onNew: () -> Unit,
) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)).background(Color(0xF00A1016)).padding(24.dp),
    ) {
        Text("RESULTADO", color = Accent, fontSize = 13.sp, letterSpacing = 4.sp)
        Box(Modifier.height(12.dp))
        Column(Modifier.height(300.dp).verticalScroll(rememberScrollState())) {
            for (l in c.lines + c.details) ResultRow(l)
        }
        Box(Modifier.height(8.dp))
        Text(
            "Valores em pixels. Medidas em milimetros so serao apresentadas com calibracao validada.",
            color = Warn,
            fontSize = 13.sp,
        )
        Box(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { BigButton("Nova aferição", Accent, onNew) }
    }
}

@Composable
private fun ResultRow(l: DiagLine) {
    val tone =
        when (l.validity) {
            Validity.VALIDATED -> Good
            Validity.EXPERIMENTAL -> Warn
            Validity.UNAVAILABLE -> Soft
        }
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(l.label, color = Color.White, fontSize = 16.sp, modifier = Modifier.weight(1f))
            Text(l.value, color = tone, fontSize = 16.sp, fontFamily = FontFamily.Monospace)
        }
        Text("${l.validity.label}${if (l.note.isNotEmpty()) " · ${l.note}" else ""}", color = Soft, fontSize = 12.sp)
    }
}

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.gavision.afericao.calibration.BoardSpec
import br.com.gavision.afericao.calibration.CalibrationStatus
import br.com.gavision.afericao.framing.ViewTransform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val Ink = Color(0xFF05080C)
private val Accent = Color(0xFF3DDCFF)
private val Good = Color(0xFF4CF0A8)
private val Warn = Color(0xFFFFC857)
private val Soft = Color(0xFFB8C4CF)
private val PRESETS = listOf(BoardSpec(9, 6), BoardSpec(8, 5), BoardSpec(7, 5), BoardSpec(10, 7))
private const val SQUARE_STEP_MM = 0.5
private const val LOOP_MS = 300L

/**
 * Calibracao intrinseca com tabuleiro de xadrez impresso. A imagem aparece SEM espelho: e a mesma imagem que o
 * detector ve, entao o que se ve na tela e o que sera calibrado.
 */
@Composable
fun CalibrationScreen(
    engine: DebugEngine,
    onExit: () -> Unit,
) {
    val context = LocalContext.current
    val ctl = remember { CalibrationController(engine, context) }
    val state by engine.state.collectAsState()
    var canvasSize by remember { mutableStateOf(IntSize(1, 1)) }

    LaunchedEffect(ctl) {
        while (true) {
            withContext(Dispatchers.Default) { ctl.step() }
            delay(LOOP_MS)
        }
    }

    Column(Modifier.fillMaxSize().background(Ink).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("CALIBRAÇÃO DA CÂMERA", color = Color.White, fontSize = 16.sp, letterSpacing = 3.sp, modifier = Modifier.weight(1f))
            Pill("voltar") { onExit() }
        }
        Box(Modifier.weight(1f).fillMaxWidth().background(Color.Black)) {
            val s = state
            if (s == null) {
                Text("Iniciando camera...", color = Soft, modifier = Modifier.align(Alignment.Center))
            } else {
                val tf = ViewTransform(s.bitmap.width, s.bitmap.height, canvasSize.width, canvasSize.height, 0, false, null)
                val det = ctl.live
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
                        if (det != null) drawBoard(tf, det)
                    }
                }
            }
        }
        Panel(ctl, Modifier.fillMaxWidth())
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBoard(
    tf: ViewTransform,
    det: LiveDetection,
) {
    val cols = det.spec.cols
    val pts = det.corners.map { tf.toScreen(it) }.map { Offset(it.x.toFloat(), it.y.toFloat()) }
    for (j in 0 until det.spec.rows) {
        for (i in 0 until cols - 1) drawLine(Accent.copy(alpha = 0.6f), pts[j * cols + i], pts[j * cols + i + 1], 2f)
    }
    for (p in pts) drawCircle(Good, 5f, p, style = Stroke(2f))
}

@Composable
private fun Panel(
    ctl: CalibrationController,
    modifier: Modifier,
) {
    val result = ctl.result
    Column(
        modifier.clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(Color(0xFF0A1016)).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (result == null) {
            Collecting(ctl)
        } else {
            Finished(ctl, result)
        }
    }
}

@Composable
private fun Collecting(ctl: CalibrationController) {
    Text(ctl.message, color = if (ctl.live != null) Good else Color.White, fontSize = 22.sp, fontWeight = FontWeight.Light)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f)) {
            Text("Vistas ${ctl.count} de $TARGET_VIEWS", color = Color.White, fontSize = 16.sp)
            Box(Modifier.height(6.dp))
            Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)).background(Color(0xFF1B2733))) {
                Box(Modifier.fillMaxWidth((ctl.count.toFloat() / TARGET_VIEWS).coerceIn(0f, 1f)).height(8.dp).background(Accent))
            }
            Box(Modifier.height(6.dp))
            Text("Cobertura da imagem: ${ctl.covered} de 9 regiões", color = Soft, fontSize = 13.sp)
        }
        Text(
            "tabuleiro ${ctl.spec.cols}x${ctl.spec.rows} cantos\nquadrado %.1f mm".format(ctl.spec.squareMm),
            color = Soft,
            fontSize = 13.sp,
            fontFamily = FontFamily.Monospace,
        )
    }
    Text(
        "Mova o tabuleiro: perto e longe, inclinado, nos cantos e no centro da imagem. Segure parado até registrar.",
        color = Soft,
        fontSize = 13.sp,
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill("quadrado −") { ctl.changeSpec(ctl.spec.copy(squareMm = (ctl.spec.squareMm - SQUARE_STEP_MM).coerceAtLeast(SQUARE_STEP_MM))) }
        Pill("quadrado +") { ctl.changeSpec(ctl.spec.copy(squareMm = ctl.spec.squareMm + SQUARE_STEP_MM)) }
        Pill("grade") {
            val next = PRESETS[(PRESETS.indexOfFirst { it.cols == ctl.spec.cols && it.rows == ctl.spec.rows } + 1) % PRESETS.size]
            ctl.changeSpec(next.copy(squareMm = ctl.spec.squareMm))
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Pill("reiniciar") { ctl.restart() }
        Pill("autoteste") { ctl.runSelfTest() }
        if (ctl.count >= MIN_VIEWS_TO_CALCULATE) Big("Calcular calibração", Accent) { ctl.calibrate() }
    }
    ctl.selfTest?.let { Text(it, color = if (it.contains("OK")) Good else Warn, fontSize = 12.sp, fontFamily = FontFamily.Monospace) }
    Text(
        "O lado do quadrado precisa ser MEDIDO no papel impresso. Erro de 1% aqui vira 1% em todas as medidas em mm.",
        color = Warn,
        fontSize = 12.sp,
    )
}

private const val MIN_VIEWS_TO_CALCULATE = 8

@Composable
private fun Finished(
    ctl: CalibrationController,
    r: CalibrationResult,
) {
    val ok = r.status == CalibrationStatus.CONSISTENT
    Text(
        when {
            r.status == null -> "Não foi possível calibrar"
            ok -> "Calibração consistente"
            else -> "Calibração insuficiente"
        },
        color = if (ok) Good else Warn,
        fontSize = 24.sp,
        fontWeight = FontWeight.Light,
    )
    Column(Modifier.height(260.dp).verticalScroll(rememberScrollState())) {
        Table(r.lines)
        for (p in r.problems) Text("• $p", color = Warn, fontSize = 13.sp, modifier = Modifier.padding(vertical = 2.dp))
    }
    Text(
        when {
            ok && r.saved -> "Gravada neste aparelho. Ainda NÃO validada: falta medir um objeto de tamanho conhecido, independente do tabuleiro."
            else -> "Nada foi gravado. Refaça com mais vistas, melhor variedade e tabuleiro bem plano."
        },
        color = Soft,
        fontSize = 13.sp,
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Big("Nova calibração", Accent) { ctl.restart() } }
}

@Composable
private fun Pill(
    text: String,
    onClick: () -> Unit,
) {
    Text(
        text,
        color = Color.White,
        fontSize = 14.sp,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(Color(0xFF1B2733)).clickable { onClick() }.padding(horizontal = 18.dp, vertical = 12.dp),
    )
}

@Composable
private fun Big(
    text: String,
    color: Color,
    onClick: () -> Unit,
) {
    Box(
        Modifier.clip(RoundedCornerShape(50)).background(color).clickable { onClick() }.padding(horizontal = 26.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Medium) }
}

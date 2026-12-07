@file:Suppress("MagicNumber", "LongMethod", "LongParameterList", "CyclomaticComplexMethod", "TooManyFunctions")

package br.com.gavision.afericao.app

import android.content.pm.ApplicationInfo
import android.graphics.Matrix
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.com.gavision.afericao.core.Vec2
import br.com.gavision.afericao.diagnostics.AppMode
import br.com.gavision.afericao.diagnostics.AxisDirection
import br.com.gavision.afericao.diagnostics.Counter
import br.com.gavision.afericao.diagnostics.DiagLine
import br.com.gavision.afericao.diagnostics.DiagnosticsExporter
import br.com.gavision.afericao.diagnostics.InspectedLandmark
import br.com.gavision.afericao.diagnostics.LandmarkInspector
import br.com.gavision.afericao.diagnostics.Layer
import br.com.gavision.afericao.diagnostics.Validity
import br.com.gavision.afericao.framing.AdaptiveFramer
import br.com.gavision.afericao.framing.FaceBox
import br.com.gavision.afericao.framing.ViewTransform
import br.com.gavision.afericao.vision.Backend
import java.io.File

private val TABS = listOf("Camera", "Desempenho", "Olhar/Cabeca", "Afericao", "Calibracao", "Camadas", "Ferramentas", "Logs")
private val MONO = FontFamily.Monospace

@Composable
fun DebugScreen(engine: DebugEngine) {
    val live by engine.state.collectAsState()
    val settings by engine.settings.collectAsState()
    val controls by engine.controls.collectAsState()
    var frozenState by remember { mutableStateOf<DebugState?>(null) }
    val state = if (controls.frozen) (frozenState ?: live) else live
    LaunchedEffect(controls.frozen) { frozenState = if (controls.frozen) live else null }
    var tab by remember { mutableStateOf(0) }
    var mode by remember { mutableStateOf(AppMode.DEBUG_VISION) }
    var selected by remember { mutableStateOf<InspectedLandmark?>(null) }
    val latencyHistory = remember { mutableStateListOf<Float>() }
    LaunchedEffect(state?.perf) {
        state?.perf?.stages?.get(br.com.gavision.afericao.diagnostics.Stage.PIPELINE)?.let {
            latencyHistory.add(it.last.toFloat())
            if (latencyHistory.size > 120) latencyHistory.removeAt(0)
        }
    }

    if (mode == AppMode.CALIBRATION) {
        CalibrationScreen(engine) { mode = AppMode.DEBUG_VISION }
        return
    }
    if (mode == AppMode.PRODUCTION) {
        val debuggable = (LocalContext.current.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        TowerScreen(engine, if (debuggable) ({ mode = AppMode.DEBUG_VISION }) else null)
        return
    }
    Column(Modifier.fillMaxSize().background(Color(0xFF0B0F14)).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(6.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            for (m in AppMode.entries) FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m.label + if (m.implemented) "" else " (nao implementado)", fontSize = 12.sp) })
            Button(onClick = { engine.update { it.copy(frozen = !it.frozen) } }) { Text(if (controls.frozen) "Descongelar" else "Congelar", fontSize = 12.sp) }
        }
        if (mode != AppMode.DEBUG_VISION) {
            Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
                Text("Modo ${mode.label}: ainda nao implementado nesta etapa.\nA infraestrutura de diagnostico continua ativa no Debug Vision.", color = Color.White, fontFamily = MONO)
            }
        } else {
            Box(Modifier.weight(1.15f).fillMaxWidth()) { CameraView(state, settings, selected, onSelect = { selected = it }, onDrawn = { engine.perf.tick(Counter.RENDER) }) }
            Panel(engine, tab, { tab = it }, state, latencyHistory, Modifier.weight(0.85f))
        }
    }
}

@Composable
private fun CameraView(
    state: DebugState?,
    cfg: br.com.gavision.afericao.diagnostics.DebugSettings,
    selected: InspectedLandmark?,
    onSelect: (InspectedLandmark?) -> Unit,
    onDrawn: () -> Unit,
) {
    if (state == null) {
        Box(Modifier.fillMaxSize(), Alignment.Center) { Text("Aguardando primeiro quadro da camera...", color = Color.White) }
        return
    }
    val w = state.bitmap.width
    val h = state.bitmap.height
    var canvasSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize(1, 1)) }
    val aspect = canvasSize.width.toDouble() / canvasSize.height
    val framer = remember(w, h, aspect) { AdaptiveFramer(w.toDouble(), h.toDouble(), aspect) }
    var lastT by remember { mutableStateOf(state.timeSeconds) }
    if (cfg.isOn(Layer.AUTO_FRAMING) && !cfg.isOn(Layer.ORIGINAL_IMAGE)) {
        val dt = (state.timeSeconds - lastT).coerceIn(0.001, 0.5)
        lastT = state.timeSeconds
        val f = state.face
        val box =
            f?.let { fo ->
                val xs = fo.landmarks.map { it.x * w }
                val ys = fo.landmarks.map { it.y * h }
                FaceBox((xs.min() + xs.max()) / 2, (ys.min() + ys.max()) / 2, xs.max() - xs.min(), ys.max() - ys.min())
            }
        framer.update(if (cfg.isOn(Layer.MIRROR)) box?.mirroredHorizontally(w.toDouble()) else box, dt)
    }
    val crop = if (cfg.isOn(Layer.AUTO_FRAMING) && !cfg.isOn(Layer.ORIGINAL_IMAGE)) framer.crop else null
    val tf =
        remember(w, h, canvasSize, cfg.isOn(Layer.MIRROR), crop) {
            ViewTransform(w, h, canvasSize.width, canvasSize.height, 0, cfg.isOn(Layer.MIRROR), crop)
        }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Canvas(
            Modifier.fillMaxSize()
                .pointerInput(tf, state) {
                    detectTapGestures { pos ->
                        val cap = tf.toCapture(Vec2(pos.x.toDouble(), pos.y.toDouble()))
                        onSelect(LandmarkInspector.nearest(state.face, state.pose, cap, 40.0 / tf.scale))
                    }
                },
        ) {
            if (canvasSize.width != size.width.toInt() || canvasSize.height != size.height.toInt()) {
                canvasSize = androidx.compose.ui.unit.IntSize(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1))
            }
            onDrawn()
            clipRect {
                val a = tf.toScreenAffine
                val m = Matrix().apply { setValues(floatArrayOf(a.a.toFloat(), a.b.toFloat(), a.e.toFloat(), a.c.toFloat(), a.d.toFloat(), a.f.toFloat(), 0f, 0f, 1f)) }
                drawContext.canvas.nativeCanvas.drawBitmap(state.bitmap, m, null)
                if (cfg.isOn(Layer.GRID)) drawGrid(tf, w, h)
                if (cfg.isOn(Layer.ROI)) drawRoi(tf, w, h)
                drawFace(tf, state, cfg)
                if (cfg.isOn(Layer.BODY_SKELETON)) drawBody(tf, state, cfg)
                drawEyes(tf, state, cfg)
                if (cfg.isOn(Layer.HEAD_AXES)) drawHeadAxes(tf, state)
                selected?.let { drawInspected(tf, it) }
            }
        }
        Hud(state, cfg, Modifier.align(Alignment.TopStart))
        selected?.let {
            Column(Modifier.align(Alignment.BottomStart).background(Color(0xCC000000)).padding(8.dp)) {
                Text("[${it.source}] #${it.index} ${it.category.label}", color = Color.White, fontFamily = MONO, fontSize = 12.sp)
                Text("x=%.4f y=%.4f z=%.4f".format(it.x, it.y, it.z), color = Color.White, fontFamily = MONO, fontSize = 12.sp)
                Text("px=(%.1f, %.1f)".format(it.pixel.x, it.pixel.y), color = Color.White, fontFamily = MONO, fontSize = 12.sp)
                if (it.source == "pose") Text("visib=%s presenca=%s".format(it.visibility?.let { v -> "%.2f".format(v) } ?: "n/d", it.presence?.let { v -> "%.2f".format(v) } ?: "n/d"), color = Color.White, fontFamily = MONO, fontSize = 12.sp)
            }
        }
    }
}

private fun dir(
    a: AxisDirection?,
    neg: String,
    pos: String,
) =
    when (a) {
        AxisDirection.NEGATIVE -> neg
        AxisDirection.POSITIVE -> pos
        AxisDirection.CENTER -> "centro"
        null -> "n/d"
    }

@Composable
private fun Hud(
    s: DebugState,
    cfg: br.com.gavision.afericao.diagnostics.DebugSettings,
    modifier: Modifier,
) {
    val g = s.gaze
    val hp = s.head
    val lines =
        buildList {
            add("rosto: ${if (s.face != null) "SIM (${s.face.landmarks.size} pts)" else "NAO"}  corpo: ${if (s.pose != null) "SIM" else "NAO"}")
            add("cabeca yaw %s pitch %s roll %s".format(hp?.let { "%.1f".format(it.yawDeg) } ?: "n/d", hp?.let { "%.1f".format(it.pitchDeg) } ?: "n/d", hp?.let { "%.1f".format(it.rollDeg) } ?: "n/d"))
            add("cabeca: H ${dir(g?.headHorizontal, "esq", "dir")} V ${dir(g?.headVertical, "baixo", "cima")}  (usuario)")
            add("olhos : H ${dir(g?.eyesHorizontal, "esq", "dir")} V ${dir(g?.eyesVertical, "baixo", "cima")}  (estimativa)")
            add("olhos fechados: ${if (s.eyesClosed) "SIM" else "nao"}  piscadas: ${s.blinkCount}")
            add("FPS cap %.0f  pipe %.0f  render %.0f".format(s.perf.fps.getValue(Counter.CAPTURE), s.perf.fps.getValue(Counter.PROCESSING), s.perf.fps.getValue(Counter.RENDER)))
            add("imagem ${s.bitmap.width}x${s.bitmap.height}  espelho ${if (cfg.isOn(Layer.MIRROR)) "ON" else "off"}")
        }
    Column(modifier.background(Color(0x99000000)).padding(6.dp)) {
        for (l in lines) Text(l, color = Color(0xFF80FFEA), fontFamily = MONO, fontSize = 11.sp)
    }
}

@Composable
private fun Panel(
    engine: DebugEngine,
    tab: Int,
    onTab: (Int) -> Unit,
    state: DebugState?,
    history: List<Float>,
    modifier: Modifier,
) {
    Column(modifier.fillMaxWidth().background(Color(0xFF111820))) {
        ScrollableTabRow(selectedTabIndex = tab, edgePadding = 0.dp, containerColor = Color(0xFF111820)) {
            TABS.forEachIndexed { i, t -> Tab(selected = tab == i, onClick = { onTab(i) }, text = { Text(t, fontSize = 12.sp) }) }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(8.dp)) {
            if (state == null && tab != 5 && tab != 6 && tab != 7) {
                Text("sem quadros ainda", color = Color.Gray, fontFamily = MONO)
                return@Column
            }
            when (tab) {
                0 -> CameraTab(engine, state!!)
                1 -> PerfTab(engine, state!!, history)
                2 -> GazeTab(state!!)
                3 -> Table(state!!.measurementLines)
                4 -> {
                    Table(state!!.calibrationLines)
                    Text("Calibration Mode: nao implementado nesta etapa. Sem calibracao nenhuma afericao em mm e validada.", color = Color(0xFFFFB74D), fontFamily = MONO, fontSize = 11.sp)
                }
                5 -> LayersTab(engine)
                6 -> ToolsTab(engine, state)
                else -> LogTab(engine)
            }
        }
    }
}

@Composable
internal fun Table(lines: List<DiagLine>) {
    for (l in lines) {
        val c =
            when (l.validity) {
                Validity.VALIDATED -> Color(0xFF69F0AE)
                Validity.EXPERIMENTAL -> Color(0xFFFFD54F)
                Validity.UNAVAILABLE -> Color(0xFF90A4AE)
            }
        Row(Modifier.fillMaxWidth().padding(vertical = 1.dp)) {
            Text(l.label, color = Color.White, fontFamily = MONO, fontSize = 11.sp, modifier = Modifier.weight(0.42f))
            Column(Modifier.weight(0.58f)) {
                Text("${l.value}  [${l.validity.label}]", color = c, fontFamily = MONO, fontSize = 11.sp)
                if (l.note.isNotEmpty()) Text(l.note, color = Color.Gray, fontFamily = MONO, fontSize = 10.sp)
            }
        }
    }
}

@Composable
private fun CameraTab(
    engine: DebugEngine,
    s: DebugState,
) {
    Table(s.camera.lines())
    val models by engine.modelInfo.collectAsState()
    Text("Modelos:", color = Color.White, fontFamily = MONO, fontSize = 11.sp)
    for (m in models) Text(m, color = Color(0xFF80DEEA), fontFamily = MONO, fontSize = 10.sp)
}

@Composable
private fun PerfTab(
    engine: DebugEngine,
    s: DebugState,
    history: List<Float>,
) {
    val p = s.perf
    val rows =
        buildList {
            for (c in Counter.entries) add(DiagLine("FPS ${c.label}", "%.1f".format(p.fps.getValue(c)), if (p.fps.getValue(c) > 0) Validity.VALIDATED else Validity.UNAVAILABLE, if (p.fps.getValue(c) == 0.0) "sem eventos na janela" else ""))
            for ((st, v) in p.stages) add(DiagLine(st.label, "ult %.1f / media %.1f / p95 %.1f ms (n=%d)".format(v.last, v.mean, v.p95, v.samples), Validity.VALIDATED))
            add(DiagLine("Quadros capturados (sensor)", "${p.captured}", Validity.VALIDATED))
            add(DiagLine("Entregues ao pipeline", "${p.processed}", Validity.VALIDATED, "contador de pipeline completo"))
            add(DiagLine("Descartados (decodificacao/erro)", "${p.dropped}", Validity.VALIDATED, "perdas por backpressure do CameraX nao sao observaveis diretamente"))
            add(DiagLine("Rostos detectados", "${s.tracking.facesNow}", Validity.VALIDATED))
            add(DiagLine("Landmarks retornados", "${s.tracking.landmarksNow}", Validity.VALIDATED))
            add(DiagLine("Perdas de rastreamento", "${s.tracking.losses} (perda atual %.1f s)".format(s.tracking.currentLossSeconds), Validity.VALIDATED))
            add(DiagLine("Recuperacao do rastreamento", s.tracking.lastRecoverySeconds?.let { "%.2f s".format(it) } ?: "nenhuma recuperacao ainda", if (s.tracking.lastRecoverySeconds != null) Validity.VALIDATED else Validity.UNAVAILABLE))
            add(sysLine("CPU do processo (1 nucleo=100%)", s.system.cpuProcessPercent) { "%.0f %%".format(it) })
            add(DiagLine("RAM Java (heap em uso)", "%.1f MB".format(s.system.javaHeapMb), Validity.VALIDATED))
            add(DiagLine("Memoria nativa (heap)", "%.1f MB".format(s.system.nativeHeapMb), Validity.VALIDATED))
            add(sysLine("Estado termico", s.system.thermal) { it })
            add(sysLine("GPU", s.system.gpu) { it })
            add(DiagLine("Backend de inferencia", engine.controls.value.backend.name, Validity.VALIDATED, "pedido; falha de GPU cai para CPU e vai ao log"))
        }
    Table(rows)
    Text("Historico: tempo do pipeline (ms), ultimas ${history.size} amostras", color = Color.White, fontFamily = MONO, fontSize = 11.sp)
    Canvas(Modifier.fillMaxWidth().height(60.dp).background(Color.Black)) {
        if (history.size > 1) {
            val mx = (history.max()).coerceAtLeast(1f)
            for (i in 1 until history.size) {
                drawLine(Color(0xFF69F0AE), Offset((i - 1) * size.width / history.size, size.height * (1 - history[i - 1] / mx)), Offset(i * size.width / history.size, size.height * (1 - history[i] / mx)), 2f)
            }
        }
    }
}

private fun <T> sysLine(
    label: String,
    a: br.com.gavision.afericao.diagnostics.Availability<T>,
    f: (T) -> String,
) =
    when (a) {
        is br.com.gavision.afericao.diagnostics.Availability.Available -> DiagLine(label, f(a.value), Validity.VALIDATED)
        is br.com.gavision.afericao.diagnostics.Availability.Unavailable -> DiagLine(label, "indisponivel", Validity.UNAVAILABLE, a.reason)
    }

@Composable
private fun GazeTab(s: DebugState) {
    val g = s.gaze
    val hp = s.head
    val rows =
        buildList {
            add(DiagLine("AVISO", "olhar = ESTIMATIVA NAO CALIBRADA", Validity.EXPERIMENTAL, "ganhos oculares fixos; sem calibracao ocular validada"))
            add(DiagLine("Yaw da cabeca", hp?.let { "%.1f graus (+ = direita do usuario)".format(it.yawDeg) } ?: "n/d", if (hp != null) Validity.EXPERIMENTAL else Validity.UNAVAILABLE, "sinais da matriz MediaPipe a confirmar"))
            add(DiagLine("Pitch da cabeca", hp?.let { "%.1f graus".format(it.pitchDeg) } ?: "n/d", if (hp != null) Validity.EXPERIMENTAL else Validity.UNAVAILABLE))
            add(DiagLine("Roll da cabeca", hp?.let { "%.1f graus".format(it.rollDeg) } ?: "n/d", if (hp != null) Validity.EXPERIMENTAL else Validity.UNAVAILABLE))
            if (g != null) {
                add(DiagLine("Olhos (dentro da cabeca) yaw/pitch", "%.1f / %.1f graus".format(g.eyeYawDeg, g.eyePitchDeg), Validity.EXPERIMENTAL))
                add(DiagLine("Olhar combinado yaw/pitch", if (g.combinedYawDeg != null) "%.1f / %.1f graus".format(g.combinedYawDeg, g.combinedPitchDeg) else "n/d", Validity.EXPERIMENTAL, "cabeca + olhos"))
                add(DiagLine("Desvio do olhar vs eixo da camera", g.deviationFromCameraDeg?.let { "%.1f graus".format(it) } ?: "n/d", if (g.deviationFromCameraDeg != null) Validity.EXPERIMENTAL else Validity.UNAVAILABLE))
                add(DiagLine("Direcao dos olhos", "H ${dir(g.eyesHorizontal, "esquerda", "direita")} / V ${dir(g.eyesVertical, "baixo", "cima")}", Validity.EXPERIMENTAL, "perspectiva do usuario, independe do espelho"))
                add(DiagLine("Direcao da cabeca", "H ${dir(g.headHorizontal, "esquerda", "direita")} / V ${dir(g.headVertical, "baixo", "cima")}", Validity.EXPERIMENTAL))
                add(DiagLine("Razao da iris H (esq/dir da imagem)", "%.2f / %.2f".format(g.ratioHorizontalImageLeftEye, g.ratioHorizontalImageRightEye), Validity.VALIDATED, "0,5 = centro"))
                add(DiagLine("Razao da iris V", "%.2f / %.2f".format(g.ratioVerticalImageLeftEye, g.ratioVerticalImageRightEye), Validity.VALIDATED))
                add(DiagLine("Abertura (EAR) esq/dir da imagem", "%.3f / %.3f".format(g.openness.earImageLeftEye, g.openness.earImageRightEye), Validity.VALIDATED))
            }
            add(DiagLine("Olhos fechados / piscadas", "${if (s.eyesClosed) "FECHADOS" else "abertos"} / ${s.blinkCount}", Validity.VALIDATED))
            for ((i, p) in s.pupils.withIndex()) {
                add(DiagLine("Pupila $i MediaPipe vs refinada", p.refined?.let { "delta %.2f px (conf %.2f)".format(it.distanceTo(p.mediapipe), p.confidence ?: 0.0) } ?: "refinador sem resultado", if (p.refined != null) Validity.EXPERIMENTAL else Validity.UNAVAILABLE, "vermelho=MediaPipe, branco=refinada, amarelo=estabilizada"))
            }
        }
    Table(rows)
    s.face?.transform?.let { m ->
        Text("Matriz de transformacao facial (4x4, ordem de coluna entregue):", color = Color.White, fontFamily = MONO, fontSize = 11.sp)
        for (r in 0 until 4) Text((0 until 4).joinToString("  ") { c -> "%9.4f".format(m[c * 4 + r]) }, color = Color(0xFF80DEEA), fontFamily = MONO, fontSize = 11.sp)
    }
    val bs = s.face?.blendshapes?.entries?.sortedByDescending { it.value }?.take(6)
    if (!bs.isNullOrEmpty()) {
        Text("Blendshapes (top 6):", color = Color.White, fontFamily = MONO, fontSize = 11.sp)
        for ((k, v) in bs) Text("%-24s %.2f".format(k, v), color = Color(0xFFB39DDB), fontFamily = MONO, fontSize = 11.sp)
    }
}

@Composable
private fun LayersTab(engine: DebugEngine) {
    val cfg by engine.settings.collectAsState()
    for (l in Layer.entries) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(l.label, color = Color.White, fontFamily = MONO, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Switch(checked = l in cfg.layers, onCheckedChange = { engine.toggle(l) })
        }
    }
}

@Composable
private fun ToolsTab(
    engine: DebugEngine,
    s: DebugState?,
) {
    val c by engine.controls.collectAsState()
    val sizes by engine.availableSizes.collectAsState()
    val fps by engine.availableFps.collectAsState()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var msg by remember { mutableStateOf("") }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Button(onClick = { engine.bindCamera() }) { Text("Reiniciar camera", fontSize = 11.sp) }
        Button(onClick = { engine.restartModels() }) { Text("Reiniciar modelos", fontSize = 11.sp) }
        Button(onClick = { engine.resetTracking() }) { Text("Zerar rastreamento/telemetria", fontSize = 11.sp) }
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (b in Backend.entries) FilterChip(selected = c.backend == b, onClick = { engine.update { it.copy(backend = b) } }, label = { Text(b.name, fontSize = 11.sp) })
        for (q in 0..3) FilterChip(selected = c.mountQuarterTurns == q, onClick = { engine.update { it.copy(mountQuarterTurns = q) } }, label = { Text("rot ${q * 90}", fontSize = 11.sp) })
    }
    Text("Resolucao (Camera2 informou):", color = Color.White, fontFamily = MONO, fontSize = 11.sp)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (sz in sizes.filter { it.width <= 1920 }.take(10)) FilterChip(selected = c.targetSize == sz, onClick = { engine.update { it.copy(targetSize = sz) } }, label = { Text(sz.toString(), fontSize = 11.sp) })
    }
    Text("FPS fixo:", color = Color.White, fontFamily = MONO, fontSize = 11.sp)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(selected = c.fps == null, onClick = { engine.update { it.copy(fps = null) } }, label = { Text("auto", fontSize = 11.sp) })
        for (f in fps) FilterChip(selected = c.fps == f, onClick = { engine.update { it.copy(fps = f) } }, label = { Text("$f", fontSize = 11.sp) })
    }
    Button(onClick = {
        if (s != null) {
            val dir = File(ctx.getExternalFilesDir(null), "diagnostics").apply { mkdirs() }
            val stamp = System.currentTimeMillis()
            val lines = s.camera.lines() + s.measurementLines + s.calibrationLines
            val meta = mapOf("app" to "ga-vision-lab 0.1.0", "device" to android.os.Build.MODEL, "android" to android.os.Build.VERSION.RELEASE, "models" to engine.modelInfo.value.joinToString(" | "))
            File(dir, "debug_$stamp.json").writeText(DiagnosticsExporter.json(meta, s.perf, s.tracking, lines))
            File(dir, "debug_$stamp.csv").writeText(DiagnosticsExporter.csv(lines))
            msg = "Exportado (so metricas, sem imagens): ${dir.absolutePath}/debug_$stamp.{json,csv}"
        }
    }) { Text("Exportar metricas JSON+CSV", fontSize = 11.sp) }
    if (msg.isNotEmpty()) Text(msg, color = Color(0xFF69F0AE), fontFamily = MONO, fontSize = 10.sp)
    Text("Nenhuma imagem facial e gravada automaticamente.", color = Color.Gray, fontFamily = MONO, fontSize = 10.sp)
}

@Composable
private fun LogTab(engine: DebugEngine) {
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(1000)
            tick++
        }
    }
    @Suppress("UNUSED_EXPRESSION")
    tick
    val entries = engine.log.entries().takeLast(60).reversed()
    if (entries.isEmpty()) Text("sem registros", color = Color.Gray, fontFamily = MONO)
    for (e in entries) Text(
        "%8.1fs %-5s %s".format(e.atMs / 1000.0, e.level, e.message),
        color =
            if (e.level == "ERROR") {
                Color(0xFFFF8A80)
            } else if (e.level == "WARN") {
                Color(0xFFFFD54F)
            } else {
                Color.LightGray
            },
        fontFamily = MONO,
        fontSize = 10.sp,
    )
}

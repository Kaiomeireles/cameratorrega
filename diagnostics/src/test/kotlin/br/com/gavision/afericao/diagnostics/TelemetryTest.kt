package br.com.gavision.afericao.diagnostics

import br.com.gavision.afericao.core.Vec2
import br.com.gavision.afericao.tracking.FaceObservation
import br.com.gavision.afericao.tracking.Landmark
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TelemetryTest {
    @BeforeTest
    fun fixedLocale() = java.util.Locale.setDefault(java.util.Locale.ROOT) // formatos numericos deterministicos

    @Test
    fun fpsAndDroppedFramesAreMeasuredFromRealTicks() {
        var t = 0L
        val m = PerformanceMonitor(nowNanos = { t })
        repeat(61) {
            m.tick(Counter.CAPTURE)
            t += 16_666_667L // 60 fps
        }
        m.dropFrame()
        val s = m.snapshot()
        assertEquals(60.0, s.fps.getValue(Counter.CAPTURE), 0.5)
        assertEquals(61, s.captured)
        assertEquals(1, s.dropped)
        assertEquals(0.0, s.fps.getValue(Counter.RENDER)) // nunca registrado = 0, nao inventado
    }

    @Test
    fun stageStatsAndDisabledMonitorIsNoOp() {
        val m = PerformanceMonitor()
        listOf(10.0, 20.0, 30.0, 40.0).forEach { m.record(Stage.FACE_INFERENCE, it) }
        val st = assertNotNull(m.snapshot().stages[Stage.FACE_INFERENCE])
        assertEquals(25.0, st.mean, 1e-9)
        assertEquals(40.0, st.last, 1e-9)
        val off = PerformanceMonitor(enabled = false)
        off.record(Stage.FACE_INFERENCE, 5.0)
        off.tick(Counter.CAPTURE)
        assertTrue(off.snapshot().stages.isEmpty() && off.snapshot().captured == 0L)
        assertEquals(7, off.time(Stage.MEASUREMENT) { 7 })
    }

    @Test
    fun trackingLossAndRecoveryTimes() {
        val d = TrackingDiagnostics()
        d.observe(1, 478, 0.0)
        d.observe(0, 0, 1.0)
        assertEquals(1.5, d.status(2.5).currentLossSeconds, 1e-9)
        d.observe(1, 478, 3.0)
        val s = d.status(3.0)
        assertEquals(1, s.losses)
        assertEquals(2.0, s.lastRecoverySeconds!!, 1e-9)
        d.point("p", Vec2(0.0, 0.0))
        d.point("p", Vec2(3.0, 4.0))
        assertEquals(5.0, d.stability("p")!!.lastDeltaPx, 1e-9)
    }

    @Test
    fun settingsDisableEverythingInCommercialBuild() {
        val s = DebugSettings()
        assertTrue(s.isOn(Layer.GRID))
        assertTrue(!s.toggled(Layer.GRID).isOn(Layer.GRID))
        assertTrue(!s.copy(enabled = false).isOn(Layer.FACE_POINTS))
    }

    @Test
    fun measurementDiagnosticsNeverPresentsUncalibratedMmAsValidated() {
        val lm = MutableList(478) { Landmark(0.5, 0.5) }
        lm[468] = Landmark(0.40, 0.4)
        lm[473] = Landmark(0.60, 0.4)
        lm[6] = Landmark(0.5, 0.4)
        lm[469] = Landmark(0.39, 0.4)
        lm[471] = Landmark(0.41, 0.4)
        lm[470] = Landmark(0.4, 0.39)
        lm[472] = Landmark(0.4, 0.41)
        lm[474] = Landmark(0.59, 0.4)
        lm[476] = Landmark(0.61, 0.4)
        lm[475] = Landmark(0.6, 0.39)
        lm[477] = Landmark(0.6, 0.41)
        val lines = MeasurementDiagnostics { null }.lines(FaceObservation(lm, null, emptyMap(), 1000, 1000), null)
        val dp = lines.first { it.label == "DP binocular" }
        assertEquals(Validity.EXPERIMENTAL, dp.validity)
        assertEquals("117.0 mm", dp.value) // 200 px * 11,7 / 20 px
        assertEquals(Validity.UNAVAILABLE, lines.first { it.label == "Erro de reprojecao" }.validity)
        assertNull(null)
    }

    @Test
    fun inspectorFindsNearestLandmarkAndExporterEscapes() {
        val lm = MutableList(478) { Landmark(0.9, 0.9) }
        lm[468] = Landmark(0.4, 0.4)
        val f = FaceObservation(lm, null, emptyMap(), 1000, 1000)
        val hit = assertNotNull(LandmarkInspector.nearest(f, null, Vec2(405.0, 402.0), 20.0))
        assertEquals(468, hit.index)
        assertEquals(LandmarkCategory.IRIS, hit.category)
        assertNull(LandmarkInspector.nearest(f, null, Vec2(0.0, 0.0), 20.0))
        val json =
            DiagnosticsExporter.json(
                mapOf("m" to "a\"b"),
                PerformanceMonitor().snapshot(),
                TrackingDiagnostics().status(0.0),
                listOf(DiagLine("x", "y,\n", Validity.EXPERIMENTAL)),
            )
        assertTrue(json.contains("a\\\"b") && json.contains("y,\\n"))
        assertTrue(DiagnosticsExporter.csv(listOf(DiagLine("x", "y,z", Validity.VALIDATED))).contains("\"y,z\""))
    }
}

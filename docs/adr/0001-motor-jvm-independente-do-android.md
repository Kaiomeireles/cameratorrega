# ADR 0001 — Motor de aferição em módulos JVM puros

**Status:** aceito (2026-12-07)

**Contexto:** o motor precisa ser integrado ao GA Vision sem reescrita e testado sem tablet.

**Decisão:** `core`, `calibration`, `optical`, `tracking`, `measurement` e `testing` são módulos Kotlin/JVM sem dependência
de Android. Camera, UI e app (Android) dependem do motor, nunca o contrário. Entrada do motor = quadros/landmarks
já extraídos; saída = `MeasurementResult` com incerteza e motivos de rejeição.

**Consequências:** testes rápidos em JVM e CI sem emulador; a ponte com Android fica fina. Custo: tipos próprios de
vetor em vez de `android.graphics.PointF`.

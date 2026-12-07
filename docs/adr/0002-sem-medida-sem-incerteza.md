# ADR 0002 — Nenhuma medida sem incerteza e veredito

**Status:** aceito (2026-12-07)

**Decisão:** toda medida é um `MeasurementResult` com incerteza expandida e lista de `RejectionReason`.
A UI só exibe valor como medida quando `validated == true`. Medidas que exigem outro ponto de vista
(`Requirement.PROFILE_VIEW`) são rejeitadas com `VIEW_NOT_AVAILABLE` em captura frontal, nunca estimadas.

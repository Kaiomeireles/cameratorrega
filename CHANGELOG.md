# Changelog
Formato: [Keep a Changelog](https://keepachangelog.com/pt-BR/1.1.0/); versionamento semântico.

## [Não lançado]
### Adicionado
- Estrutura multi-módulo, Detekt, Ktlint e CI (GitHub Actions).
- `calibration`: modelo Brown-Conrady, calibração intrínseca (Zhang + LM), pose de plano, medida com deslocamento de profundidade.
- `optical`: geometria frontal alinhada à armação, convergência, ângulos de perfil.
- `framing`: `ViewTransform`, enquadramento adaptativo, guia de posicionamento.
- `tracking`: One Euro, estabilizador, pose da cabeça, refinador de pupila.
- `measurement`/`testing`: portões, orçamento de incerteza, agregação multi-quadro, cena sintética, estatística de concordância.
- `core`: vetores, álgebra linear, `MeasurementResult`, catálogo de medidas e requisitos.

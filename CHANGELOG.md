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
- `diagnostics`: telemetria de desempenho, estimativa de olhar/piscada, inspetor de landmarks, exportação JSON/CSV, modos de operação.
- `vision`: MediaPipe Tasks Vision 1.3.0 (rosto 478 pts e corpo 33 pts) e métricas OpenCV 4.14.0.
- `app`: Debug Vision (laboratório de diagnóstico em retrato) com sobreposições, painéis, congelar, inspetor e exportação.

- `app`: modo Production, a experiência da torre em retrato (moldura oval, orientações, captura automática por estabilidade, resultados com selo de validade).
- `calibration`/`vision`/`app`: modo Calibration (detecção de tabuleiro, seleção de vistas variadas, cálculo, avaliação honesta e gravação).

### Corrigido
- `AdaptiveFramer`: arredondamento de ponto flutuante gerava limite máximo negativo e derrubava o app.
- Detector de tabuleiro: convenção de pixel do OpenCV (centro) unificada com a do sistema (borda), removendo 0,7 px de erro sistemático.
- Enquadramento adaptativo: o recorte seguia o lado oposto do rosto com o espelho ligado (a caixa do rosto era passada sem espelho).

### Observações
- O MediaPipe 1.3.0 exige minSdk 28; o GA Vision hoje usa 26. Registrado como pendência de integração.
- Android Emulator com a EMEET do Mac como `webcam0`: o emulador precisa ser iniciado de um terminal do usuário (permissão de câmera do macOS).


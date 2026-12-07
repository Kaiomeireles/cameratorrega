# Arquitetura

```
app (Android, lab)  ->  ui  ->  framing (so visualizacao)
app -> measurement  ->  optical, calibration, tracking  ->  core
camera (Android)  ----------------^   (entrega quadros/landmarks ao motor)
testing (JVM): cenas sinteticas e estatistica de validacao  ->  measurement
```
| Módulo | Responsabilidade | Android? |
|---|---|---|
| core | vetores, álgebra, tipos de resultado/rejeição | não |
| calibration | modelo da câmera, distorção, calibração intrínseca, plano de referência | não |
| optical | geometria óptica: DNP, alturas, armação, diâmetro mínimo, ângulos | não |
| tracking | landmarks, pose da cabeça, estabilização temporal | não |
| framing | transformação captura↔tela (isotrópica), enquadramento adaptativo, guia de posicionamento | não |
| measurement | orquestra, portões de qualidade, incerteza, validação de cada medida | não |
| testing | cenas sintéticas, estatística de concordância/repetibilidade | não |
| camera | UVC/Camera2, formatos, controles, reconexão | sim (planejado) |
| ui | overlay Compose ancorado em pontos reais | sim (planejado) |
| app | laboratório independente | sim (planejado) |

Decisões em `docs/adr/`.

## Duas pipelines
- **Captura/aferição:** quadro original → desdistorção → plano de referência → mm. Só usa coordenadas da captura.
- **Visualização:** `ViewTransform` (rotação, espelho, recorte, escala uniforme). Elementos gráficos são desenhados com
  `toScreen(pontoDeCaptura)`; nenhuma medida lê coordenadas de tela (teste `opticalMeasuresAreIdenticalForEveryViewConfiguration`).

## Não implementado (Android)
`camera` (UVC/Camera2), `vision` (adaptadores MediaPipe/OpenCV, detecção de armação, xadrez), `ui` (Compose vertical), `app`.
Dependem de tablet/torre conectados, modelos `.task` e validação em hardware.

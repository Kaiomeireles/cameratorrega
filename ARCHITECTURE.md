# Arquitetura

```
app (Android, lab)  ->  ui  ->  measurement  ->  optical, calibration, tracking  ->  core
camera (Android)  ----------------^   (entrega quadros/landmarks ao motor)
testing (JVM): cenas sinteticas e estatistica de validacao  ->  measurement
```
| Módulo | Responsabilidade | Android? |
|---|---|---|
| core | vetores, álgebra, tipos de resultado/rejeição | não |
| calibration | modelo da câmera, distorção, calibração intrínseca, plano de referência | não |
| optical | geometria óptica: DNP, alturas, armação, diâmetro mínimo, ângulos | não |
| tracking | landmarks, pose da cabeça, estabilização temporal | não |
| measurement | orquestra, portões de qualidade, incerteza, validação de cada medida | não |
| testing | cenas sintéticas, estatística de concordância/repetibilidade | não |
| camera | UVC/Camera2, formatos, controles, reconexão | sim (planejado) |
| ui | overlay Compose ancorado em pontos reais | sim (planejado) |
| app | laboratório independente | sim (planejado) |

Decisões em `docs/adr/`.

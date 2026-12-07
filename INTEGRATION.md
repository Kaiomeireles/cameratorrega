# Integração futura ao GA Vision

O motor são os módulos JVM `core`, `calibration`, `optical`, `tracking`, `framing`, `measurement` — sem Android.
Passos previstos (nenhum executado; GA Vision não foi alterado):
1. Publicar os módulos como AAR/JAR (maven local ou repositório privado) com versão semântica.
2. No GA Vision criar um módulo fino (`:tower`/adaptador) que: (a) obtém quadros da câmera da torre, (b) roda MediaPipe/OpenCV
   (`vision`, a criar) e converte para `FramePixels`/`CaptureConditions`, (c) consome `List<MeasurementResult>`.
3. A UI do GA Vision só renderiza `MeasurementResult`; valores sem `validated` nunca aparecem como medida.
4. Dependências novas no GA Vision: MediaPipe tasks-vision 1.3.0 e OpenCV 4.14.0 (Apache-2.0); modelos `.task` nos assets.
5. Calibração por câmera é um arquivo de dados da torre, não código.
Compatibilidade: Kotlin 2.3.0, JDK 21 (alinhado ao GA Vision, AGP 8.13).

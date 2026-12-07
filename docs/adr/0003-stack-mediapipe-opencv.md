# ADR 0003 — MediaPipe Tasks Vision + OpenCV como infraestrutura; geometria e metrologia próprias

**Status:** aceito (2026-12-07)

**Decisão**
- Reconhecimento anatômico: MediaPipe Tasks Vision **1.3.0** (Apache-2.0): Face Landmarker (478 pontos + matriz de pose)
  e Pose Landmarker (33 pontos). Rodam 100 % no dispositivo; delegate GPU com fallback para CPU escolhido por
  teste de latência no boot (`vision`).
- Processamento de imagem: OpenCV **4.14.0** (Apache-2.0, `org.opencv:opencv`) para refinamento sub-pixel de pupila,
  detecção de armação e xadrez de calibração no Android.
- Camada própria (JVM puro, sem MediaPipe/OpenCV): calibração intrínseca, plano de referência, geometria óptica,
  incerteza e validação. Saídas do MediaPipe são **entradas** com ruído, nunca medidas.

**Não faz parte do motor:** modelos `.task` (face_landmarker, pose_landmarker) — baixados uma vez, versionados fora
do git, empacotados nos assets do app. Licença dos modelos: Apache-2.0 (verificar no card do modelo ao empacotar).

**Consequências:** o motor continua testável em JVM; adaptadores Android (`vision`) convertem MediaPipe/OpenCV para
os tipos de `tracking`/`optical`. Android API mínima e delegate GPU a validar no tablet da torre.

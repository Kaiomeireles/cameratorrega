# Hardware — EMEET SmartCam S600

Dados **medidos** nesta máquina (Mac, AVFoundation + IOKit) em 2026-12-07. Ver `tools/uvc_formats.swift`.

| Item | Valor medido |
|---|---|
| USB | VID 0x328F, PID 0x00E6, classe 0xEF/02/01 (UVC, IAD), **bcdUSB 2.00, enumerou em alta velocidade (480 Mb/s)** |
| Formatos (macOS expõe como YUV após decodificação) | 640x360, 640x480, 800x600, 960x720, 1024x576, 1280x720, 1280x960, 1920x1080, 2560x1440, 3840x2160 |
| Taxas | 30 fps em todos; 60 fps em 640x360, 1024x576, 1280x720, 1920x1080; 4K e 1440p só 30 fps |
| Autofoco | contínuo e bloqueado disponíveis; sem foco por ponto de interesse |
| Exposição | automática contínua e bloqueada; **exposição manual (custom) não exposta pelo macOS** |
| Balanço de branco | **não controlável** pelo macOS (nem auto contínuo, nem travado) |

## Implicações
- USB 2.0: 4K/1440p/1080p só cabem comprimidos (MJPEG); há latência de decodificação e artefatos de compressão.
  Estratégia: rastrear em 720p/1080p e capturar a medição final em 2560x1440 ou 4K, parado.
- Sem controle de WB/exposição manual no macOS **não significa** ausência no Android: precisa ser auditado no tablet
  (Camera2 `CONTROL_AWB_LOCK_AVAILABLE`, `SENSOR_INFO`). **Pendente — tablet não estava conectado.**

## Ainda não medido (exige hardware/alvo físico)
- Campo de visão real, parâmetros intrínsecos e distorção da lente (exigem calibração com alvo xadrez).
- Latência de captura ponta a ponta e comportamento em USB do tablet.
- Controles UVC (Processing Unit/Camera Terminal) expostos ao Android — o macOS não lista os descritores.

## Modelos MediaPipe (baixados em 2026-12-07 com autorizacao; `./tools/fetch_models.sh`, ignorados pelo git)
| Arquivo | Bytes | SHA-256 |
|---|---|---|
| face_landmarker.task | 3758596 | 64184e229b263107bc2b804c6625db1341ff2bb731874b0bcc2fe6544e0bc9ff |
| pose_landmarker_full.task | 9398198 | 5134a3aad27a58b93da0088d431f366da362b44e3ccfbe3462b3827a839011b1 |
Licenca dos modelos: conferir o model card oficial antes de distribuir comercialmente (pendente).

## Desempenho medido no Mac (2026-12-07, `tools/lab/bench.swift`, 4 s por resolucao, presets de sessao)
| Resolucao recebida | fps real | intervalo | desvio | maximo |
|---|---|---|---|---|
| 1280x720 | 59,1 | 16,9 ms | 0,3 ms | 17,0 ms |
| 1920x1080 | 59,1 | 16,9 ms | 0,3 ms | 17,1 ms |
| 3840x2160 | 30,0 | 33,3 ms | 0,5 ms | 34,1 ms |
Intervalos entre quadros sao estaveis (sem perdas). **Nao** mede a latencia vidro-a-tela nem o tempo de decodificacao MJPEG.
Observacao: no macOS o formato so muda via preset de sessao; `activeFormat` isolado e ignorado (a primeira versao do
benchmark deu 59 fps em todas as resolucoes por causa disso e foi descartada).

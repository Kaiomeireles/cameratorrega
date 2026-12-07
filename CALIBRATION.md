# Metodologia de calibração

## Camadas
1. **Intrínseca** (`IntrinsicCalibrator`): fx, fy, cx, cy, k1, k2 por alvo plano. ≥ 3 vistas (recomendado 15–25) com
   inclinações variadas (±25–45°), cobrindo cantos e bordas. Fecho de Zhang + refinamento conjunto Levenberg-Marquardt
   (`BundleRefiner`). Entrega RMS de reprojeção; > 0,6 px bloqueia medidas.
   - **Uma calibração por resolução e modo.** Mudar de 1080p para 4K exige recalibrar (ou `scaledTo`, só se não houver crop;
     validar). Autofoco altera a focal efetiva (focus breathing): **calibrar com foco travado** quando o hardware permitir
     (autofoco bloqueado existe, ver HARDWARE.md) e medir a variação com o foco ativo.
   - Dependência do alvo: **cantos do xadrez/ChArUco precisam ser detectados no Android com OpenCV** (`vision`, pendente).
     O calibrador recebe cantos já detectados.
2. **Plano de referência** (`PlanePose`): pose do gabarito em cada captura. Gabarito proposto: cartão rígido de
   dimensões certificadas (ou ChArUco impresso em substrato estável) **fixado no plano da armação** (clipe frontal),
   dando escala e inclinação por quadro. Isso elimina suposição de distância e absorve movimento lateral da câmera.
3. **Profundidade pupila–armação** (`pupilPlaneOffsetMm`): não observável numa imagem frontal única. Opções
   (decisão na validação): (a) valor por paciente medido com vista lateral; (b) média anatômica com incerteza (σ ≈ 1,5 mm)
   — aceita para pré-triagem, não para laudo; (c) segunda vista estéreo por deslocamento lateral conhecido.
4. **Fixação**: paciente olha a lente da câmera a D conhecido → correção de convergência (MEASUREMENTS.md §4).

## Procedimento de bancada (pendente, requer o gabarito físico)
1. Fixar a câmera na torre na posição final; foco travado; resolução de captura final.
2. Capturar 20 vistas do alvo; calibrar; registrar RMS e fx/fy/cx/cy no arquivo de calibração versionado por série da câmera.
3. Validar com **alvo independente** (régua de calibração/paquímetro): medir distâncias conhecidas no plano a 3 distâncias;
   erro deve ser ≤ 1/3 da tolerância. Registrar em `docs/validation/`.
4. Refazer após qualquer impacto, troca de câmera/resolução, ou a cada N meses (definir em campo).

## O que a calibração NÃO resolve
Reflexos nas lentes, erro de localização da pupila, rotação 3D da cabeça (mitigada por portão de yaw), profundidade da pupila.

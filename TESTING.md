# Testes e validação

## Camada 1 — automatizados (JVM, `./gradlew build`)
| Módulo | O que prova | O que NÃO prova |
|---|---|---|
| calibration | recupera fx/fy/cx/cy/k1 de cenas sintéticas (±1 %); medida em plano é exata; erro de escala sem correção de profundidade | precisão com a câmera real |
| optical | fórmulas conferem com cálculo manual; independem do roll | — |
| framing | ida-e-volta captura↔tela exata em 320 combinações (resoluções, rotação, espelho, recorte); escala isotrópica; **medidas idênticas após qualquer transformação de vista**; enquadramento suave e limitado | aparência da UI |
| tracking | One Euro reduz jitter > 50 % sem atraso relevante; pose da cabeça; refinador de pupila sub-pixel com brilho | desempenho com olhos/reflexos reais |
| measurement/testing | portões, rejeição de medidas de perfil, cobertura ≥ 95 % da incerteza declarada sob ruído, yaw e erro de profundidade da pupila | calibração dos limites de `QualityPolicy` |

Resultado em 2026-12-07 (JDK 21): 34 testes, 0 falhas; ktlint e detekt limpos. **Verde em CI não significa validado.**

## Camada 2 — validação física (OBRIGATÓRIA, nada feito ainda)
Protocolo mínimo por medida (DP, DNP, alturas, A, B, DBL, ED):
1. Amostra: ≥ 30 voluntários (variar formato de rosto, tons de pele, íris claras/escuras) × ≥ 5 armações
   (metal, acetato, nylon/sem aro, cores escuras, lentes com antirreflexo e reflexos).
2. Referência: pupilômetro profissional calibrado + paquímetro/gabarito para a armação; mesmo operador, mesma sessão.
3. Condições: 3 iluminâncias (baixa, normal, forte lateral), 3 distâncias (450/500/600 mm), inclinações de cabeça
   (±3°, ±6°, ±10°), movimentação lateral da câmera (±2 cm), perda e recuperação de rastreamento.
4. Repetibilidade: 5 capturas por sujeito; `AgreementStatistics.repeatabilitySd` e coeficiente 2,77·Sw.
5. Concordância: `AgreementStatistics.compare` (viés, limites de concordância 95 %, % dentro da tolerância).
6. Critério de aceite proposto: 95 % dentro de ±1,0 mm (DP/alturas), ±0,5 mm (ponte), sem viés sistemático > 0,3 mm.
   Resultados fora disso viram limitações documentadas ou mudam `QualityPolicy`.
7. Registrar tudo em `docs/validation/AAAA-MM-DD-<sessao>.md`. Dados biométricos brutos **não** vão ao git (LGPD).

## Camada 3 — estabilidade
Soak de 8 h com desconexão USB simulada a cada 30 min; monitorar memória e latência (módulo `camera`, pendente).

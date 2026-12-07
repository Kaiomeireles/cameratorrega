# Medidas ópticas — fundamentos e fórmulas

Implementação: `optical` (geometria), `measurement` (pixels→mm, incerteza, veredito). Todas as distâncias são
calculadas em **mm num plano de pose conhecida**; nenhuma conversão usa proporções faciais médias.

## 1. Pixel → mm
1. Remove distorção: `x_n = undistort(pixel)` (Brown-Conrady, k1, k2, p1, p2).
2. Raio `r = (x_n, y_n, 1)`. Plano de referência com pose `(R, t)`, normal `n = R[:,2]`.
3. Plano deslocado `d` mm ao longo de `n` (para pontos fora do plano do alvo): `s = n·(t + d n) / n·r`, `P = s r`.
4. Coordenadas no plano: `X = (P − t − d n)·R[:,0]`, `Y = (P − t − d n)·R[:,1]`.

Sem o passo 3, pontos a Δ mm do plano têm erro de escala ≈ Δ/Z. Para pupilas a ~12 mm atrás da armação e Z = 500 mm,
são 2,4 % ≈ 1,5 mm na DP (teste `ignoringDepthOffsetCausesTheExpectedScaleError`). **A profundidade pupila–armação é a
maior fonte de erro sistemático de uma câmera monocular** e precisa ser medida ou calibrada (ver CALIBRATION.md).

## 2. Referencial alinhado à armação
Pontos são girados por `−roll` (roll = inclinação da armação no plano). Medidas independem da inclinação da cabeça no plano.

## 3. Medidas frontais (`FrontalOptics`)
- Boxing (ISO 8624) de cada lente: mínimo/máximo do contorno. `A` = largura, `B` = altura, `DBL` = vão entre boxings.
- Linha média = ponto médio entre bordas internas dos boxings.
- DP binocular = `x_pupilaE − x_pupilaD`; DNP direita = `linhaMédia − x_pupila(direita do paciente)`; esquerda análoga.
- Altura da pupila = `boxing.bottom − y_pupila` (altura de montagem sobre a linha inferior do boxing).
- Largura da armação = `boxR.right − boxL.left`; altura = máx(B).
- ED = `2·max |contorno − centro do boxing|`. Diagonal maior (ED) exige contorno real, não retângulo.
- Descentração = `(centro do boxing − linha média) − DNP`; **positivo = pupila mais perto do nariz**.
- Diâmetro mínimo do bloco = `ED + 2·|descentração| + folga` (folga padrão 2 mm, configurável).
- Assimetria = |DNP_D − DNP_E| e |altura_D − altura_E|.

## 4. DP e distância de fixação (`Convergence`)
Paciente olhando a câmera a distância finita converge: cada pupila se desloca ≈ `r·sin θ` (r ≈ 10 mm, θ = atan((DP/2)/(D + 10))).
`DP_longe = DP_medida + 2·r·sin θ`. A 500 mm: **+1,2 mm** — maior que a tolerância; sem a correção a DP "de longe" está errada.
r é média anatômica (σ ≈ 1,5 mm), entra na incerteza.

## 5. Medidas que exigem vista lateral/superior (`ProfileOptics`)
Uma câmera frontal **não mede** estas; o motor as rejeita com `VIEW_NOT_AVAILABLE` (nunca estima):
- Ângulo pantoscópico: `atan2(−Δx, Δy)` entre topo e base da lente no perfil.
- Distância vértice: Δx entre ápice da córnea e face posterior da lente, na mesma altura.
- Ângulo de curvatura: ângulo da corda nasal→temporal na vista superior.
Método viável: segundo ponto de vista (espelho a 45° ou câmera lateral) com escala própria no plano sagital. **Não implementado/validado.**

## 6. Incerteza (`UncertaintyModel`)
`U = k·sqrt(u_loc² + u_calib² + u_escala² + u_prof² + u_yaw² + u_conv²)`, k = 2.
- `u_loc = √(jitter² + σ_det²)·(Z/fx)·√2`; `u_calib = RMS_reproj·Z/fx`;
- `u_escala = v·σ_rel`; `u_prof = v·σ_offset/Z`; `u_yaw = v·(1 − cos yaw)`; `u_conv` do §4.
Medida é rejeitada se `U >` tolerância do tipo (`MeasurementKind.toleranceMm`) ou se algum portão falhar.

## 7. Portões (`QualityGate`, limites em `QualityPolicy` — **premissas**, a substituir pela validação física)
yaw ≤ 5°, pitch ≤ 6°, roll ≤ 8°, profundidade 400–700 mm, ≤ 0,25 mm/px, jitter ≤ 0,8 px, confiança ≥ 0,5,
RMS de calibração ≤ 0,6 px, referência visível.

## Referências
Zhang, Z. (2000) IEEE TPAMI 22(11); Brown (1966) Decentering distortion; ISO 8624; ISO 13666; Casiez et al. (2012) CHI;
Timm & Barth (2011) VISAPP; Bland & Altman (1986) Lancet; JCGM 100:2008 (GUM).

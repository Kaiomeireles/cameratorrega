package br.com.gavision.afericao.calibration

import br.com.gavision.afericao.core.Vec2

/**
 * Tabuleiro de xadrez impresso. [cols] x [rows] sao CANTOS INTERNOS (nao quadrados); [squareMm] e o lado de um
 * quadrado MEDIDO no papel impresso. Um erro de 1% aqui vira 1% de erro em todas as medidas em mm.
 */
data class BoardSpec(val cols: Int = 9, val rows: Int = 6, val squareMm: Double = 25.0) {
    init {
        require(cols > 2 && rows > 2) { "tabuleiro precisa de pelo menos 3x3 cantos internos" }
        require(cols != rows) { "tabuleiro quadrado tem ambiguidade de 90 graus; use cols != rows" }
        require(squareMm > 0) { "lado do quadrado deve ser positivo" }
    }

    val cornerCount: Int get() = cols * rows

    /** Cantos no plano do alvo (mm), na ordem linha a linha, a mesma devolvida pelo detector. */
    fun targetPoints(): List<Vec2> =
        (0 until rows).flatMap {
                j ->
            (0 until cols).map { i -> Vec2(i * squareMm, j * squareMm) }
        }
}

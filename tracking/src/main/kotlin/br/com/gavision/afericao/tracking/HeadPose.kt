package br.com.gavision.afericao.tracking

import kotlin.math.asin
import kotlin.math.atan2

/** Angulos da cabeca em graus. yaw = giro lateral, pitch = cabecear (cima/baixo), roll = inclinar o pescoco. */
data class HeadPose(val yawDeg: Double, val pitchDeg: Double, val rollDeg: Double) {
    companion object {
        /**
         * Extrai de uma matriz de rotacao 3x3 (linha-principal) assumindo R = Rz(roll) * Ry(yaw) * Rx(pitch).
         * Remover escala/posicao da matriz 4x4 do MediaPipe antes (bloco 3x3 normalizado por coluna).
         * PENDENTE: confirmar convencao de sinais dos eixos do MediaPipe com captura real.
         */
        fun fromRotation(r: DoubleArray): HeadPose {
            require(r.size == MATRIX_ELEMENTS) { "matriz 3x3 esperada" }
            val yaw = asin((-r[IDX_20]).coerceIn(-1.0, 1.0))
            val pitch = atan2(r[IDX_21], r[IDX_22])
            val roll = atan2(r[IDX_10], r[0])
            return HeadPose(Math.toDegrees(yaw), Math.toDegrees(pitch), Math.toDegrees(roll))
        }

        private const val MATRIX_ELEMENTS = 9
        private const val IDX_10 = 3
        private const val IDX_20 = 6
        private const val IDX_21 = 7
        private const val IDX_22 = 8
    }
}

package br.com.gavision.afericao.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class LinearAlgebraTest {
    @Test
    fun solvesSquareSystem() {
        val x = LinearAlgebra.solve(arrayOf(doubleArrayOf(2.0, 1.0), doubleArrayOf(1.0, 3.0)), doubleArrayOf(5.0, 10.0))
        assertNotNull(x)
        assertEquals(1.0, x[0], 1e-9)
        assertEquals(3.0, x[1], 1e-9)
    }

    @Test
    fun singularReturnsNull() {
        val singular = arrayOf(doubleArrayOf(1.0, 2.0), doubleArrayOf(2.0, 4.0))
        assertNull(LinearAlgebra.solve(singular, doubleArrayOf(1.0, 2.0)))
    }
}

package com.spengesturefix

import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeSweepTest {
    @Test
    fun classicFanOpensClockwiseFromItsLeftHinge() {
        // Air Command theme fan: covers 180° -> 360° -> 45° (through the top).
        // Inclusive degree bins: 46 (0..45) + 180 (180..359) = 226 bins.
        val covered = BooleanArray(360)
        for (deg in 0..45) covered[deg] = true
        for (deg in 180..359) covered[deg] = true
        val (start, span) = ThemeSweep.range(covered)
        assertEquals(180f, start)
        assertEquals(226f, span)
    }

    @Test
    fun fullDiscSweepsAWholeTurn() {
        val covered = BooleanArray(360) { true }
        val (start, span) = ThemeSweep.range(covered)
        assertEquals(90f, start)
        assertEquals(360f, span)
    }

    @Test
    fun emptyArtworkFallsBackToFullTurn() {
        val (start, span) = ThemeSweep.range(BooleanArray(360))
        assertEquals(90f, start)
        assertEquals(360f, span)
    }
}

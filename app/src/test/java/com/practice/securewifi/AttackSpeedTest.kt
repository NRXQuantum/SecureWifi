package com.practice.securewifi

import com.practice.securewifi.check.model.AttackSpeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AttackSpeedTest {

    @Test
    fun defaultIsNormal() {
        assertEquals(AttackSpeed.NORMAL, AttackSpeed.fromName(null))
        assertEquals(3000L, AttackSpeed.NORMAL.timeoutMs)
        assertEquals(20, AttackSpeed.NORMAL.estimatedPerMinute)
    }

    @Test
    fun storedValueIsRestored() {
        assertEquals(AttackSpeed.SLOW, AttackSpeed.fromName("SLOW"))
        assertEquals(AttackSpeed.FAST, AttackSpeed.fromName("FAST"))
        assertEquals(AttackSpeed.MAXIMUM, AttackSpeed.fromName("MAXIMUM"))
    }

    @Test
    fun unknownValueFallsBackToNormal() {
        assertEquals(AttackSpeed.NORMAL, AttackSpeed.fromName("SOMETHING_ELSE"))
    }

    @Test
    fun fasterSpeedMeansShorterTimeout() {
        assertTrue(AttackSpeed.MAXIMUM.timeoutMs < AttackSpeed.FAST.timeoutMs)
        assertTrue(AttackSpeed.FAST.timeoutMs < AttackSpeed.NORMAL.timeoutMs)
        assertTrue(AttackSpeed.NORMAL.timeoutMs < AttackSpeed.SLOW.timeoutMs)
    }

    @Test
    fun customSpeedUsesEnteredPasswordsPerMinute() {
        val custom = AttackSpeed.custom(12)
        assertTrue(custom.isCustom)
        assertFalse(AttackSpeed.NORMAL.isCustom)
        assertEquals(12, custom.estimatedPerMinute)
        assertEquals(5000L, custom.timeoutMs)
        assertEquals(250L, custom.pollIntervalMs)
    }

    @Test
    fun customSpeedIsClampedToSupportedRange() {
        assertEquals(AttackSpeed.MIN_PER_MINUTE, AttackSpeed.custom(0).perMinute)
        assertEquals(AttackSpeed.MAX_PER_MINUTE, AttackSpeed.custom(9999).perMinute)
    }

    @Test
    fun customSpeedHasNoPresetLabel() {
        assertEquals(null, AttackSpeed.custom(25).labelRes)
    }
}

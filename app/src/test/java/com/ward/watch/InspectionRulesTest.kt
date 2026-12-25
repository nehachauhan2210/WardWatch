package com.ward.watch

import com.ward.watch.utils.CheckInRule
import com.ward.watch.utils.ConflictRule
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InspectionRulesTest {

    @Test
    fun `check-in is allowed exactly at both limits`() {
        assertTrue(CheckInRule.evaluate(30.0, 20f).allowed)
    }

    @Test
    fun `too far away says how far`() {
        val result = CheckInRule.evaluate(30.4, 5f)
        assertFalse(result.allowed)
        assertTrue(result.message.contains("31 m away"))
    }

    @Test
    fun `weak GPS is refused even when standing at the point`() {
        val result = CheckInRule.evaluate(2.0, 20.5f)
        assertFalse(result.allowed)
        assertTrue(result.message.contains("too weak"))
    }

    @Test
    fun `conflict only when the server moved on`() {
        assertFalse(ConflictRule.isConflict(baseVersion = 1, currentServerVersion = 1))
        assertTrue(ConflictRule.isConflict(baseVersion = 1, currentServerVersion = 2))
    }
}

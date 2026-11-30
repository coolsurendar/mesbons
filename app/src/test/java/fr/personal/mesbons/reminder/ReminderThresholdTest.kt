package fr.personal.mesbons.reminder

import org.junit.Assert.assertEquals
import org.junit.Test

class ReminderThresholdTest {
    @Test
    fun `maps days left to the reminder threshold reached`() {
        assertEquals(null, reminderThresholdFor(45))
        assertEquals(30, reminderThresholdFor(30))
        assertEquals(30, reminderThresholdFor(21))
        assertEquals(7, reminderThresholdFor(7))
        assertEquals(7, reminderThresholdFor(3))
        assertEquals(1, reminderThresholdFor(1))
        assertEquals(0, reminderThresholdFor(0))
        assertEquals(null, reminderThresholdFor(-1))
    }

    @Test
    fun `receipt thresholds for warranty and returns`() {
        assertEquals(null, reminderThresholdFor(31, WARRANTY_THRESHOLDS))
        assertEquals(30, reminderThresholdFor(20, WARRANTY_THRESHOLDS))
        assertEquals(7, reminderThresholdFor(2, WARRANTY_THRESHOLDS))
        assertEquals(null, reminderThresholdFor(10, RETURN_THRESHOLDS))
        assertEquals(3, reminderThresholdFor(3, RETURN_THRESHOLDS))
        assertEquals(0, reminderThresholdFor(0, RETURN_THRESHOLDS))
        assertEquals(null, reminderThresholdFor(-1, RETURN_THRESHOLDS))
    }
}

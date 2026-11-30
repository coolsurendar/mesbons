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
}

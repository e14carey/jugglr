package com.jugglr.app.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class SpokenTest {
    private val now = ZonedDateTime.of(2026, 10, 24, 10, 30, 0, 0, ZoneId.of("UTC"))

    private fun minutes(s: String) = Spoken.duration(Spoken.tokens(s))
    private fun at(s: String) = Spoken.whenOf(Spoken.tokens(s), now)

    @Test fun numbers() {
        assertEquals(25 to 2, Spoken.number(listOf("twenty", "five"), 0))
        assertEquals(120 to 3, Spoken.number(listOf("one", "hundred", "twenty"), 0))
        assertEquals(7 to 1, Spoken.number(listOf("7"), 0))
        assertNull(Spoken.number(listOf("banana"), 0))
    }

    @Test fun durations() {
        assertEquals(20, minutes("twenty minutes"))
        assertEquals(60, minutes("an hour"))
        assertEquals(30, minutes("half an hour"))
        assertEquals(90, minutes("an hour and a half"))
        assertEquals(90, minutes("one and a half hours"))
        assertEquals(75, minutes("one hour and fifteen minutes"))
        assertEquals(45, minutes("45 min"))
        assertEquals(15, minutes("a quarter of an hour"))
        assertNull(minutes("twenty"))
        assertNull(minutes("the laundry"))
    }

    @Test fun trailingDuration() {
        val (title, mins) = Spoken.trailingDuration(Spoken.tokens("walk the dog for thirty minutes"))
        assertEquals(listOf("walk", "the", "dog"), title)
        assertEquals(30, mins)
        assertEquals(null, Spoken.trailingDuration(Spoken.tokens("shop for groceries")).second)
    }

    @Test fun times() {
        assertEquals(now.withHour(17).withMinute(0), at("at five"))
        assertEquals(now.withHour(17).withMinute(30), at("at five thirty pm"))
        assertEquals(now.plusDays(1).withHour(9).withMinute(0), at("tomorrow"))
        assertEquals(now.plusDays(1).withHour(7).withMinute(5), at("tomorrow at seven oh five am"))
        assertEquals(now.withHour(12).withMinute(0), at("at noon"))
        assertEquals(now.withHour(20).withMinute(0), at("tonight"))
        assertEquals(now.plusMinutes(20), at("in twenty minutes"))
        assertEquals(now.withHour(14).withMinute(15), at("at 2:15pm"))
        // 9 am has passed today, so "at nine" means 9 pm.
        assertEquals(now.withHour(21).withMinute(0), at("at nine"))
        assertNull(at("five"))
        assertNull(at("the dentist"))
    }

    @Test fun weekdays() {
        val friday = at("on friday at ten am")!!
        assertEquals(30, friday.dayOfMonth)
        assertEquals(10, friday.hour)
        assertEquals(31, at("next saturday")!!.dayOfMonth)
    }
}

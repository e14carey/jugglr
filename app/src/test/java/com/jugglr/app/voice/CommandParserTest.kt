package com.jugglr.app.voice

import com.jugglr.app.data.Mode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class CommandParserTest {
    // Saturday 2026-10-24, 10:30.
    private val now = ZonedDateTime.of(2026, 10, 24, 10, 30, 0, 0, ZoneId.of("UTC"))
    private val parser = CommandParser { now }

    private fun parse(text: String) = parser.parse(text)

    @Test fun addsByModePrefix() {
        assertEquals(Command.Add("Make breakfast", Mode.NOW), parse("now make breakfast"))
        assertEquals(Command.Add("Make breakfast", Mode.NOW), parse("Now: make breakfast"))
        assertEquals(Command.Add("Learn piano", Mode.SOMEDAY), parse("someday learn piano"))
        assertEquals(Command.Add("Learn piano", Mode.SOMEDAY), parse("some day learn piano"))
        assertEquals(Command.Add("The plumber's quote", Mode.WAITING), parse("waiting on the plumber's quote"))
        assertEquals(Command.Add("Call bob", Mode.INBOX), parse("inbox call bob"))
    }

    @Test fun modePrefixWinsOverCommandWords() {
        assertEquals(Command.Add("Start the laundry", Mode.NOW), parse("now start the laundry"))
    }

    @Test fun addWithDuration() {
        assertEquals(Command.Add("Make breakfast", Mode.NOW, 20), parse("now make breakfast for twenty minutes"))
        assertEquals(Command.Add("Taxes", Mode.SOMEDAY, 90), parse("someday taxes for an hour and a half"))
        assertEquals(Command.Add("Call bob", Mode.INBOX, 15), parse("add call bob for 15 minutes"))
    }

    @Test fun addToNamedMode() {
        assertEquals(Command.Add("Fix the fence", Mode.SOMEDAY), parse("add fix the fence to someday"))
        assertEquals(Command.Add("Tax refund", Mode.WAITING), parse("add tax refund to waiting"))
        assertEquals(Command.Add("Fix fence", Mode.INBOX), parse("add fix fence to inbox"))
    }

    @Test fun plainAddGoesToInbox() {
        assertEquals(Command.Add("Water plants", Mode.INBOX), parse("add water plants"))
    }

    @Test fun moves() {
        assertEquals(Command.Move("breakfast", Mode.WAITING), parse("move breakfast task to waiting"))
        assertEquals(Command.Move("breakfast", Mode.WAITING), parse("Move the breakfast task to Waiting"))
        assertEquals(Command.Move("taxes", Mode.NOW), parse("move taxes to now"))
        assertEquals(Command.Move("taxes", Mode.SOMEDAY), parse("put taxes in someday"))
        assertEquals(Command.Move("taxes", Mode.WAITING), parse("move taxes to waiting on"))
        assertEquals(Command.Move("taxes", Mode.DONE), parse("move taxes to done"))
        assertEquals(Command.Move("taxes", Mode.INBOX), parse("move taxes to inbox"))
    }

    @Test fun reorders() {
        assertEquals(Command.Reorder("laundry", true), parse("move laundry to the top"))
        assertEquals(Command.Reorder("laundry", false), parse("move laundry to the bottom of the list"))
    }

    @Test fun timers() {
        assertEquals(Command.StartTimer("breakfast"), parse("start breakfast"))
        assertEquals(Command.StartTimer("breakfast"), parse("start timer for breakfast"))
        assertEquals(Command.StartTimer(null), parse("start timer"))
        assertEquals(Command.PauseTimer(null), parse("stop"))
        assertEquals(Command.PauseTimer(null), parse("pause the timer"))
        assertEquals(Command.PauseTimer("laundry"), parse("pause laundry"))
    }

    @Test fun completes() {
        assertEquals(Command.Complete("breakfast"), parse("done breakfast"))
        assertEquals(Command.Complete("breakfast"), parse("finish the breakfast task"))
        assertEquals(Command.Complete("breakfast"), parse("mark breakfast as done"))
        assertEquals(Command.Complete("laundry"), parse("complete laundry"))
    }

    @Test fun deletes() {
        assertEquals(Command.Delete("laundry"), parse("delete laundry"))
        assertEquals(Command.Delete("laundry"), parse("remove the laundry task"))
    }

    @Test fun setsLimits() {
        assertEquals(Command.SetLimit("laundry", 40), parse("set laundry to forty minutes"))
        assertEquals(Command.SetLimit("taxes", 120), parse("taxes takes two hours"))
        assertEquals(Command.SetLimit("dishes", 30), parse("dishes for half an hour"))
    }

    @Test fun reminders() {
        val c = parse("remind me about the dentist at three pm tomorrow")
        assertEquals(Command.SetDue("dentist", now.plusDays(1).withHour(15).withMinute(0), true), c)
        val d = parse("remind me to call mom at five")
        assertEquals(Command.SetDue("call mom", now.withHour(17).withMinute(0), true), d)
    }

    @Test fun calendarEvents() {
        assertEquals(
            Command.AddEvent("Dentist", now.plusDays(1).withHour(15).withMinute(0)),
            parse("calendar dentist at three pm tomorrow"),
        )
        assertEquals(
            Command.AddEvent("Haircut", now.withHour(16).withMinute(0)),
            parse("schedule haircut at four pm"),
        )
        assertEquals(Command.Add("Book flights", Mode.CALENDAR), parse("calendar book flights"))
        assertEquals(Command.Add("Party", Mode.CALENDAR), parse("add party to calendar"))
        assertEquals(Command.Move("dentist", Mode.CALENDAR), parse("move dentist to calendar"))
        assertEquals(Command.Move("dentist", Mode.CALENDAR), parse("put the dentist in the calendar"))
    }

    @Test fun alarms() {
        assertEquals(
            Command.SetAlarm("laundry", now.plusDays(1).withHour(7).withMinute(0)),
            parse("set an alarm for the laundry at seven am tomorrow"),
        )
        assertEquals(Command.SetAlarm("dentist", now.withHour(15).withMinute(0)), parse("alarm for dentist at three pm"))
        assertEquals(Command.SetAlarm("gym", now.plusDays(1).withHour(6).withMinute(0)), parse("wake me up for gym at six am tomorrow"))
        assertEquals(Command.ClearAlarm("laundry"), parse("cancel the alarm for laundry"))
        assertEquals(Command.ClearAlarm("gym"), parse("turn off alarm for gym"))
        assertEquals(Command.ClearAlarm("laundry"), parse("stop the alarm for laundry"))
    }

    @Test fun dueDates() {
        // Next Monday after Saturday the 24th is the 26th; no time means 9am.
        val c = parse("rent due monday") as Command.SetDue
        assertEquals("rent", c.target)
        assertEquals(26, c.at.dayOfMonth)
        assertEquals(9, c.at.hour)
        assertEquals(false, c.remind)
    }

    @Test fun export() {
        assertEquals(Command.Export, parse("export"))
        assertEquals(Command.Export, parse("email my lists"))
    }

    @Test fun unknown() {
        assertTrue(parse("banana") is Command.Unknown)
        assertTrue(parse("") is Command.Unknown)
    }
}

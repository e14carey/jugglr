package com.jugglr.app.voice

import com.jugglr.app.data.Mode
import com.jugglr.app.data.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskMatcherTest {
    private var nextId = 1L
    private fun task(title: String, mode: Mode = Mode.NOW) = Task(id = nextId++, title = title, mode = mode)

    private val breakfast = task("Make breakfast")
    private val dishes = task("Wash the dishes")
    private val plumber = task("Plumber's quote", Mode.WAITING)
    private val callMom = task("Call mom")
    private val callDentist = task("Call dentist")
    private val all = listOf(breakfast, dishes, plumber, callMom, callDentist)

    private fun single(query: String, tasks: List<Task> = all) =
        (TaskMatcher.resolve(query, tasks) as TaskMatcher.Result.Single).task

    @Test fun matchesPartialTitles() {
        assertEquals(breakfast, single("breakfast"))
        assertEquals(dishes, single("dishes"))
        assertEquals(dishes, single("dish"))
        assertEquals(plumber, single("plumber"))
        assertEquals(callMom, single("call mom"))
    }

    @Test fun toleratesMishearing() {
        assertEquals(breakfast, single("brekfast"))
        assertEquals(callDentist, single("dentist"))
    }

    @Test fun ambiguousWhenTied() {
        val result = TaskMatcher.resolve("call", all)
        assertTrue(result is TaskMatcher.Result.Ambiguous)
        assertEquals(setOf(callMom, callDentist), (result as TaskMatcher.Result.Ambiguous).candidates.toSet())
    }

    @Test fun noneWhenUnrelated() {
        assertEquals(TaskMatcher.Result.None, TaskMatcher.resolve("taxes", all))
    }

    @Test fun prefersActiveOverDone() {
        val doneCopy = task("Make breakfast", Mode.DONE)
        assertEquals(breakfast, single("breakfast", listOf(doneCopy, breakfast)))
    }
}

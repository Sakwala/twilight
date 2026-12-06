package dev.sakwala.twilight.home

import dev.sakwala.twilight.home.PassthroughInputs.Input
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PassthroughInputsTest {
    private fun ids(l: List<Input>) = PassthroughInputs.choose(l).map { it.id }

    @Test fun nothingReportedGivesNoTiles() {
        assertEquals(emptyList<String>(), ids(emptyList()))
    }

    @Test fun hdmiFirstThenTheRestEachByLabel() {
        val l = listOf(
            Input("av", "AV", hdmi = false),
            Input("h2", "HDMI 2", hdmi = true),
            Input("comp", "Component", hdmi = false),
            Input("h1", "HDMI 1", hdmi = true),
        )
        assertEquals(listOf("h1", "h2", "av", "comp"), ids(l))
    }

    @Test fun numbersSortByValue() {
        val l = listOf(Input("h10", "HDMI 10", true), Input("h2", "HDMI 2", true), Input("h1", "hdmi 1", true))
        assertEquals(listOf("h1", "h2", "h10"), ids(l))
    }

    @Test fun leavesOutNonPassthroughHiddenAndBlankIds() {
        val l = listOf(
            Input("tuner", "TV", hdmi = false, passthrough = false),
            Input("h3", "HDMI 3", hdmi = true, hidden = true),
            Input("", "HDMI 4", hdmi = true),
            Input("h1", "HDMI 1", hdmi = true),
        )
        assertEquals(listOf("h1"), ids(l))
    }

    @Test fun deviceBehindAListedSocketIsLeftOut() {
        val l = listOf(
            Input("h1", "HDMI 1", hdmi = true),
            Input("cec4", "Blu-ray player", hdmi = true, parentId = "h1"),
            Input("cec5", "Console", hdmi = true, parentId = "missing"),
        )
        assertEquals(listOf("cec5", "h1"), ids(l))
    }

    @Test fun repeatsOfAnIdOrALabelAreDropped() {
        val l = listOf(
            Input("h1", "HDMI 1", hdmi = true),
            Input("h1", "HDMI one", hdmi = true),
            Input("h1b", " hdmi 1 ", hdmi = true),
            Input("h2", "HDMI 2", hdmi = true),
        )
        assertEquals(listOf("h1", "h2"), ids(l))
        assertEquals("HDMI 1", PassthroughInputs.choose(l).first().label)
    }

    @Test fun unlabelledInputsAreKeptAndGoLast() {
        val l = listOf(Input("x", "", hdmi = true), Input("y", " ", hdmi = true), Input("h1", "HDMI 1", hdmi = true))
        assertEquals(listOf("h1", "x", "y"), ids(l))
    }

    @Test fun naturalOrder() {
        assertTrue(PassthroughInputs.natural("HDMI 2", "HDMI 10") < 0)
        assertTrue(PassthroughInputs.natural("av", "AV") == 0)
        assertTrue(PassthroughInputs.natural("HDMI", "HDMI 1") < 0)
    }
}

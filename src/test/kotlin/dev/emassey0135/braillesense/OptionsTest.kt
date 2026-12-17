package dev.emassey0135.braillesense

import android.os.Handler
import android.os.Looper
import dev.emassey0135.braillesense.braille.GlobalOption
import dev.emassey0135.braillesense.braille.OptionValues
import dev.emassey0135.braillesense.edit.Clipboard
import dev.emassey0135.braillesense.input.Key
import dev.emassey0135.braillesense.output.BrailleDisplay
import dev.emassey0135.braillesense.output.Output
import dev.emassey0135.braillesense.reading.DeviceReading
import dev.emassey0135.braillesense.ui.Action
import dev.emassey0135.braillesense.ui.BrailleSenseUi
import dev.emassey0135.braillesense.ui.Item
import dev.emassey0135.braillesense.ui.Messages
import dev.emassey0135.braillesense.ui.Readings
import dev.emassey0135.braillesense.ui.options
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OptionsTest {
    private val said = mutableListOf<String>()
    private var cellsShown = 0

    private val out = object : Output {
        override fun say(text: String) { said += text }
        override fun silence() {}
        override fun cells(cells: ByteArray, cursor: Int) { cellsShown++ }
        override val width: Int = 40
    }

    private val clipboard = object : Clipboard {
        override fun text(): String? = null
        override fun set(text: String?) {}
    }

    private val read = Readings { line ->
        DeviceReading(listOf(line.label, line.speech).filter { it.isNotEmpty() }.joinToString(": "), emptyList(), line.text, emptyList())
    }

    private val ui = BrailleSenseUi(BrailleDisplay(out, Plain), Plain, clipboard, read, speechDelay = 0)

    private val last: String get() = said.last()

    @Test fun storedValuesAreReadAndWhatCannotBeIsTheDefault() {
        val values = OptionValues.of(
            mapOf(
                "BrailleCode" to "0",
                "VoiceControlInformation" to "0",
                // The device's own code reads -1 as "the default".
                "ControlInformation" to "-1",
                "KeyboardEcho" to "9",
                "IndexReporting" to "yes",
                "MessageDisplayTime" to "0",
            ),
        )
        assertEquals(0, values[GlobalOption.BRAILLE_CODE])
        assertEquals(0, values[GlobalOption.VOICE_ROLE])
        assertEquals(2, values[GlobalOption.BRAILLE_ROLE])
        assertEquals("out of range", 1, values[GlobalOption.KEYBOARD_ECHO])
        assertEquals("not a number", 1, values[GlobalOption.INDEX_REPORTING])
        assertEquals("Ignore is a value of its own", 0, values[GlobalOption.MESSAGE_TIME])
        assertEquals("missing", 2, values[GlobalOption.GRADE])
    }

    @Test fun valuesGoBackAndForthAsRows() {
        val values = OptionValues.DEFAULTS.with(GlobalOption.VOICE_ROLE, 0).with(GlobalOption.BRAILLE_CODE, 8)
        assertEquals(values, OptionValues.of(values.rows))
        assertEquals(GlobalOption.entries.size, values.rows.size)
        assertEquals("a value it cannot hold is its default", 2, values.with(GlobalOption.VOICE_ROLE, 7)[GlobalOption.VOICE_ROLE])
    }

    @Test fun aMessageTimeOfIgnoreLeavesTheCellsAlone() {
        val messages = Messages(BrailleDisplay(out, Plain), { 0L }, under = { null }, handler = Handler(Looper.getMainLooper()))
        messages.show("Saved")
        assertFalse(messages.up)
        assertEquals(0, cellsShown)
    }

    @Test fun theFormGivesTheValuesHeldAtOk() {
        ui.list("Things", { listOf(Item("a", "Apple")) })
        var saved: OptionValues? = null
        ui.options(OptionValues.DEFAULTS, brailleAfter = true, fromDevice = false) { saved = it }
        assertTrue("said as a dialog", said.any { it.startsWith("Global options dialog") })
        assertTrue("first the device's first: $last", last.endsWith("Eight dot mode: off"))
        // Eight dot mode, View/Input grade, Braille Code, Message display time, Braille Control
        // information, Keyboard echo, then Voice Control information.
        repeat(6) { ui.press(Key.Tab) }
        assertEquals("Voice Control information: After", last)
        ui.press(Key.Space)
        assertEquals("round to off", "Voice Control information: off", last)
        ui.press(Key.Enter)
        val values = saved!!
        assertEquals(0, values[GlobalOption.VOICE_ROLE])
        assertEquals("the rest as they were", OptionValues.DEFAULTS.with(GlobalOption.VOICE_ROLE, 0), values)
    }

    @Test fun afterIsOfferedOnTheCellsOnlyWhereTheModelOffersIt() {
        ui.list("Things", { listOf(Item("a", "Apple")) })
        var saved: OptionValues? = null
        ui.options(OptionValues.DEFAULTS, brailleAfter = false, fromDevice = false) { saved = it }
        repeat(4) { ui.press(Key.Tab) }
        assertEquals("the stored After read as Before", "Braille Control information: Before", last)
        ui.press(Key.Space)
        assertEquals("Braille Control information: off", last)
        ui.press(Key.Space)
        assertEquals("only two", "Braille Control information: Before", last)
        ui.press(Key.Enter)
        assertEquals(1, saved!![GlobalOption.BRAILLE_ROLE])
    }

    @Test fun theStockBoxesEchoesAreShownAsTheListHasThem() {
        ui.list("Things", { listOf(Item("a", "Apple")) })
        ui.options(OptionValues.DEFAULTS.with(GlobalOption.KEYBOARD_ECHO, 5), brailleAfter = true, fromDevice = false) {}
        repeat(5) { ui.press(Key.Tab) }
        assertEquals("Keyboard echo: On with characters", last)
    }

    @Test fun aBrailleCodeWithNoTablesIsKeptAndCancelSavesNothing() {
        ui.list("Things", { listOf(Item("a", "Apple")) })
        var saved: OptionValues? = OptionValues.DEFAULTS
        // Thai: the device has it, the SDK no table for it.
        ui.options(OptionValues.DEFAULTS.with(GlobalOption.BRAILLE_CODE, 31), brailleAfter = true, fromDevice = false) { saved = it }
        repeat(2) { ui.press(Key.Tab) }
        assertEquals("Braille Code: Thai", last)
        ui.press(Key.Escape)
        assertEquals("Escape saves nothing", OptionValues.DEFAULTS, saved)
        ui.options(OptionValues.DEFAULTS.with(GlobalOption.BRAILLE_CODE, 31), brailleAfter = true, fromDevice = false) { saved = it }
        ui.press(Key.Enter)
        assertEquals(31, saved!![GlobalOption.BRAILLE_CODE])
    }

    @Test fun whileTheDevicesOwnAreReadTheFormSaysSoFirst() {
        ui.list("Things", { listOf(Item("a", "Apple")) })
        var saved: OptionValues? = null
        ui.options(OptionValues.DEFAULTS, brailleAfter = true, fromDevice = true) { saved = it }
        assertTrue(last.contains("Read from the device's Global Options"))
        ui.press(Key.Tab)
        assertEquals("Eight dot mode: off", last)
        assertNull(saved)
    }
    /** O, dots 1-3-5, as a cell's bits. */
    private val o = 0b10101

    @Test fun enterOrSpaceWithALetterRunsTheScreensMenuItemOfIt() {
        var opened = 0
        ui.list("Things", { listOf(Item("a", "Apple")) }, actions = { listOf(Action("Options", 'o', asks = true) { opened++ }) })
        ui.press(Key.EnterDots(o))
        ui.press(Key.SpaceDots(o))
        assertEquals(2, opened)
    }

    @Test fun spaceOOpensTheOptionsOnceAndWithoutAHookIsTheAppsKey() {
        val unhandled = mutableListOf<Key>()
        ui.onUnhandled = { unhandled += it }
        ui.list("Things", { listOf(Item("a", "Apple")) })
        ui.press(Key.Options)
        assertEquals(listOf<Key>(Key.Options), unhandled)
        ui.onOptions = { ui.options(OptionValues.DEFAULTS, brailleAfter = true, fromDevice = false) {} }
        ui.press(Key.Options)
        assertTrue(last.contains("Global options dialog"))
        val open = ui.screens.size
        ui.press(Key.Options)
        assertEquals("not opened again over itself", open, ui.screens.size)
        ui.press(Key.Escape)
        ui.press(Key.Options)
        assertEquals("open again once closed", open, ui.screens.size)
    }
}

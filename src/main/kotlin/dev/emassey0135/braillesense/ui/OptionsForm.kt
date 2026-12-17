package dev.emassey0135.braillesense.ui

import dev.emassey0135.braillesense.braille.BrailleSettings
import dev.emassey0135.braillesense.braille.BrailleTables
import dev.emassey0135.braillesense.braille.GlobalOption
import dev.emassey0135.braillesense.braille.OptionValues

/**
 * The words of the options form ([options]): the device's own names for its Global Options and
 * their values, in its English. An app passes its own for another language.
 */
public data class OptionWords(
    /** The form's title. */
    public val title: String = "Global options",
    /** Shown first while the device's own Global Options are read, and these are not in force. */
    public val fromDevice: String = "Read from the device's Global Options. What is set here is used only while they cannot be read.",
    /** Eight dot mode. */
    public val eightDot: String = "Eight dot mode",
    /** View/Input grade. */
    public val grade: String = "View/Input grade",
    /** The grades, 0 to 2. */
    public val grades: List<String> = listOf("Computer Braille", "Uncontracted Braille", "Contracted Braille"),
    /** Braille Code. */
    public val brailleCode: String = "Braille Code",
    /**
     * The braille codes, by the value the device stores, in the order its list has them. Only
     * those `BrailleTables` has tables for are offered, and the one in force.
     */
    public val brailleCodes: List<Pair<Int, String>> = listOf(
        0 to "US", 1 to "UEB", 2 to "Spanish", 3 to "Spanish (Liblouis)", 4 to "French", 5 to "French (pre-unified)",
        6 to "German", 7 to "Italian", 8 to "UK", 10 to "Denmark", 11 to "Denmark (1993)", 12 to "Swedish", 13 to "Polish",
        14 to "Portuguese", 15 to "Brazilian Portuguese", 34 to "Dutch", 16 to "Dutch (Classic)", 17 to "Belgium",
        18 to "Irish", 19 to "Hebrew", 20 to "Russia", 21 to "Croatia", 22 to "Turkey", 23 to "Greece",
        27 to "Greek polytonic", 24 to "Afrikaans", 25 to "Ethiopia", 26 to "Cantonese", 28 to "Lithuanian", 29 to "Hindi",
        30 to "Taiwan", 31 to "Thai", 32 to "Norway", 33 to "Ukrainian", 35 to "Swahili", 36 to "Czech", 37 to "Mongolian",
        38 to "Slovak", 39 to "Romania", 9 to "Arabic", 40 to "Finnish",
    ),
    /** Message display time. */
    public val messageTime: String = "Message display time",
    /** The message times, 0 (Ignore) to 10 seconds. */
    public val messageTimes: List<String> = listOf("Ignore") + (1..10).map { "$it sec" },
    /** Braille Control information. */
    public val brailleRole: String = "Braille Control information",
    /** Voice Control information. */
    public val voiceRole: String = "Voice Control information",
    /** Where a role goes: off, before and after. */
    public val places: List<String> = listOf("off", "Before", "After"),
    /** Keyboard echo. */
    public val keyboardEcho: String = "Keyboard echo",
    /** The echoes, 0 to 3. */
    public val echoes: List<String> = listOf("off", "On with characters and words", "On with characters", "On with words"),
    /** Index Reporting. */
    public val indexReporting: String = "Index Reporting",
    /** Hot key information. */
    public val hotKeys: String = "Hot key information",
    /** Its values, 0 to 3. */
    public val hotKeyValues: List<String> = listOf("off", "Letters", "Dot patterns", "Braille Only"),
    /** Announce shortcut keys. */
    public val shortcutKeys: String = "Announce shortcut keys",
    /** Its values, 0 to 2. */
    public val shortcutValues: List<String> = listOf("off", "On", "Braille Only"),
    /** Automatically Open Menus with Shortcut. */
    public val opensOnLetter: String = "Automatically Open Menus with Shortcut",
    /** Double Tap to route the cursor. */
    public val doubleTapRoutes: String = "Double Tap to route the cursor",
    /** Off and on, 0 and 1. */
    public val offOn: List<String> = listOf("off", "On"),
)

/**
 * The app's own copy of the Global Options the SDK follows, as a form of combo boxes in the order
 * of the device's own Global Options, then OK and Cancel. At OK they are kept and followed at once
 * ([BrailleSettings.save]), then [saved] is called. On firmware that lets apps read the device's
 * Global Options those stay in force, and the form says so first; on 1.5 and later, which refuse
 * them, these are what the app reads by. [BrailleSenseUi.on] opens it with Space-O
 * ([BrailleSenseUi.onOptions]); give the person a way to it from the app's own menu too.
 */
public fun BrailleSenseUi.options(settings: BrailleSettings, words: OptionWords = OptionWords(), saved: () -> Unit = {}): Unit =
    options(settings.values, settings.brailleAfterOffered, settings.fromDevice, words) { values ->
        settings.save(values)
        saved()
    }

/**
 * The options form over [values] as they stand: [brailleAfter] where the model offers After for
 * Braille Control information, [fromDevice] where the device's own are in force. [save] gets the
 * values held at OK.
 */
public fun BrailleSenseUi.options(
    values: OptionValues,
    brailleAfter: Boolean,
    fromDevice: Boolean,
    words: OptionWords = OptionWords(),
    save: (OptionValues) -> Unit,
) {
    // Already open (Space-O in the form itself): it stays the one.
    if (optionsScreen?.let { it in screens } == true) return
    val fields = optionFields(words, brailleAfter, values)
    val shown = fields.map { field ->
        val at = field.choices.indexOfFirst { it.first == field.shown(values[field.option]) }.coerceAtLeast(0)
        Field.Choice(field.option.name, field.label, field.choices.map { it.second }, at)
    }
    val note = if (fromDevice) listOf(Field.Text(NOTE, words.fromDevice)) else emptyList()
    form(words.title, note + shown) { held ->
        if (held == null) return@form
        save(fields.fold(values) { set, field -> set.with(field.option, field.choices[held.choice(field.option.name)].first) })
    }
    optionsScreen = top
}

/** One option as the form offers it: its [choices] as the value stored and the word for it. */
private class OptionField(val option: GlobalOption, val label: String, val choices: List<Pair<Int, String>>) {
    /** The choice a stored [value] is shown as: the stock box's echoes 4 and 5 are 1 and 2, and After where it is not offered is Before. */
    fun shown(value: Int): Int = when {
        option == GlobalOption.KEYBOARD_ECHO && value == 4 -> 1
        option == GlobalOption.KEYBOARD_ECHO && value == 5 -> 2
        option == GlobalOption.BRAILLE_ROLE && value == 2 && choices.size < 3 -> 1
        else -> value
    }
}

private fun List<String>.valued(): List<Pair<Int, String>> = mapIndexed { value, word -> value to word }

/** The options in the order of the device's Global Options: braille, voice, general, then gestures. */
private fun optionFields(words: OptionWords, brailleAfter: Boolean, values: OptionValues): List<OptionField> {
    val code = values[GlobalOption.BRAILLE_CODE]
    val named = words.brailleCodes.filter { (value, _) -> BrailleTables.has(value) || value == code }
    // A code the list does not name is kept as it is, never changed by the form unasked.
    val codes = if (named.any { it.first == code }) named else named + (code to code.toString())
    return listOf(
        OptionField(GlobalOption.EIGHT_DOT, words.eightDot, words.offOn.valued()),
        OptionField(GlobalOption.GRADE, words.grade, words.grades.valued()),
        OptionField(GlobalOption.BRAILLE_CODE, words.brailleCode, codes),
        OptionField(GlobalOption.MESSAGE_TIME, words.messageTime, words.messageTimes.valued()),
        OptionField(GlobalOption.BRAILLE_ROLE, words.brailleRole, words.places.take(if (brailleAfter) 3 else 2).valued()),
        OptionField(GlobalOption.KEYBOARD_ECHO, words.keyboardEcho, words.echoes.valued()),
        OptionField(GlobalOption.VOICE_ROLE, words.voiceRole, words.places.valued()),
        OptionField(GlobalOption.INDEX_REPORTING, words.indexReporting, words.offOn.valued()),
        OptionField(GlobalOption.HOT_KEYS, words.hotKeys, words.hotKeyValues.valued()),
        OptionField(GlobalOption.SHORTCUT_KEYS, words.shortcutKeys, words.shortcutValues.valued()),
        OptionField(GlobalOption.OPENS_ON_LETTER, words.opensOnLetter, words.offOn.valued()),
        OptionField(GlobalOption.DOUBLE_TAP_ROUTES, words.doubleTapRoutes, words.offOn.valued()),
    )
}

private const val NOTE = "note"

package dev.emassey0135.braillesense.braille

import android.content.Context
import android.net.Uri
import dev.emassey0135.braillesense.BrailleSenseModel
import dev.emassey0135.braillesense.reading.BrailleSigns
import dev.emassey0135.braillesense.reading.LineSettings
import dev.emassey0135.braillesense.reading.RolePlace

/** Where [model]'s settings provider keeps Global Options: the BrailleSense 6's under HIMS's older name. */
internal fun settingsUri(model: String?): String =
    if (BrailleSenseModel.isSix(model)) "content://com.jawon.han.settings/han_settings"
    else "content://com.selvashc.settingsprovider/braille_settings"

/**
 * The person's Global Options that the SDK follows ([GlobalOption]), read when the app comes to the
 * front and as they change: typing and the cells follow the braille table they set, and how a line
 * reads follows Control Information, Hot Key Information, Announce Shortcut Keys and Index Reporting.
 *
 * They are read from the first of [sources] that answers: the device's settings provider by default,
 * which firmware 1.5 and later refuse to an app not signed by HIMS. Each time one answers, its values
 * are kept as the app's [own] copy; when none does, that copy is read instead, which the person sets
 * in the app's options form (`BrailleSenseUi.options`) and which starts at the device's defaults.
 */
public class BrailleSettings(
    context: Context,
    /** Where the person's Global Options are read, first to last; another app's helper may come after the device. */
    private val sources: List<OptionSource> = listOf(DeviceOptions(context)),
    /** The app's own copy, read when no source answers. */
    public val own: OwnOptions = OwnOptions(context),
) {
    /** The values in force, as the device stores them. */
    @Volatile public var values: OptionValues = OptionValues.DEFAULTS
        private set

    /**
     * Whether [values] are the device's own Global Options, read from one of the sources; false when
     * none answered and the app's own copy is in force, which the person changes in the app.
     */
    @Volatile public var fromDevice: Boolean = false
        private set

    /**
     * The app's own copy was [save]d: read the settings again and follow them. By default they are
     * only read again; a session follows them as it does a change in Global Options.
     */
    public var onSaved: () -> Unit = { refresh() }

    /** The liblouis tables of the person's braille code and grade, as `BrailleTables.tables` names them. */
    @Volatile public var tables: String = BrailleTables.tables(BrailleTables.UEB, 2, false)
        private set

    /** Whether the person types and reads eight-dot braille. */
    @Volatile public var eightDot: Boolean = false
        private set

    /** How long a message stays on the cells: the device's Message Display Time; 0 is Ignore, not shown on the cells at all. */
    @Volatile public var messageMillis: Long = 3_000L
        private set

    /** What the person's settings say a line carries. */
    @Volatile public var lines: LineSettings = lineSettings(2, 2, 1, 1, 1, false)
        private set

    /** Keyboard Echo: what is said as a line is typed. */
    @Volatile public var echo: Echo = Echo.of(1)
        private set

    /** Double-Tap to Route Cursor, in Gesture Options: whether a double tap on a cell routes to it. */
    @Volatile public var doubleTapRoutes: Boolean = false
        private set

    /** Automatically Open Menus with Shortcut: whether a letter opens an item or only goes to it. */
    @Volatile public var opensOnLetter: Boolean = true
        private set

    /**
     * Whether the cells can carry a role after the text. Only models sold for France, Italy,
     * Denmark and Japan offer it; on the rest the setting is Off or Before, and the value it
     * starts at, 2, is Before: the device's own controls read it so.
     */
    public val brailleAfterOffered: Boolean by lazy {
        val lang = runCatching { java.io.File("/mnt/selvas").list()?.firstOrNull { it.endsWith(".lang") } }.getOrNull().orEmpty()
        listOf("fr", "it", "da", "ja").any { lang.startsWith(it) }
    }

    /** The device's signs in the person's braille code. */
    @Volatile public var signs: BrailleSigns = BrailleTables.signs(BrailleTables.UEB, 2)
        private set

    /**
     * Reads the settings again, from the first source that answers, else from the app's own copy;
     * one that answers is kept as that copy.
     */
    public fun refresh() {
        val read = sources.firstNotNullOfOrNull { source -> runCatching { source.read() }.getOrNull() }
        if (read != null) {
            val device = OptionValues.of(read)
            runCatching { own.write(device) }
            fromDevice = true
            follow(device)
        } else {
            fromDevice = false
            follow(OptionValues.of(runCatching { own.read() }.getOrDefault(emptyMap())))
        }
    }

    /**
     * Keeps [values] as the app's own copy, which is in force wherever the device's Global Options
     * cannot be read, and follows them ([onSaved]). Where they can be, they stay in force.
     */
    public fun save(values: OptionValues) {
        own.write(values)
        onSaved()
    }

    private fun follow(options: OptionValues) {
        values = options
        val code = options[GlobalOption.BRAILLE_CODE]
        val grade = options[GlobalOption.GRADE]
        val eight = options[GlobalOption.EIGHT_DOT] == 1
        eightDot = eight
        messageMillis = options[GlobalOption.MESSAGE_TIME] * 1_000L
        tables = BrailleTables.tables(code, grade, eight)
        signs = BrailleTables.signs(code, grade)
        lines = lineSettings(
            options[GlobalOption.BRAILLE_ROLE],
            options[GlobalOption.VOICE_ROLE],
            options[GlobalOption.SHORTCUT_KEYS],
            options[GlobalOption.HOT_KEYS],
            options[GlobalOption.INDEX_REPORTING],
            brailleAfterOffered,
        )
        opensOnLetter = options[GlobalOption.OPENS_ON_LETTER] != 0
        echo = Echo.of(options[GlobalOption.KEYBOARD_ECHO], if (eight) 0 else grade)
        doubleTapRoutes = options[GlobalOption.DOUBLE_TAP_ROUTES] != 0
    }

    /** Where the settings live. */
    public companion object {
        /** The device's settings provider: Global Options, one row of name and value each. */
        public val URI: Uri = Uri.parse(settingsUri(android.os.Build.MODEL))
    }
}

/**
 * Keyboard Echo: 0 off, 1 characters and words, 2 characters, 3 words; the device's own edit box
 * also takes 4 as 1 and 5 as 2. [grade] is the braille typed: 0 computer, 1 uncontracted, 2
 * contracted, which is how a cell by itself is said.
 */
public data class Echo(public val characters: Boolean, public val words: Boolean, public val space: Boolean, public val grade: Int = 2) {
    /** Reading the stored setting. */
    public companion object {
        /** The echo of a stored Keyboard Echo [setting], for the braille [grade] typed. */
        public fun of(setting: Int, grade: Int = 2): Echo = Echo(
            characters = setting in setOf(1, 2, 4, 5),
            words = setting in setOf(1, 3, 4),
            space = setting != 0,
            grade = grade,
        )
    }
}

private fun place(setting: Int, afterOffered: Boolean = true) = when {
    setting == 0 -> RolePlace.OFF
    setting == 1 || !afterOffered -> RolePlace.BEFORE
    else -> RolePlace.AFTER
}

/**
 * Control Information: 0 off, 1 before, 2 after. Announce Shortcut Keys: 0 off, 1 on, 2 the cells
 * alone. Hot Key Information: 0 off, 1 letters, 2 dot patterns, 3 the cells alone.
 */
private fun lineSettings(braille: Int, voice: Int, shortcut: Int, hotKey: Int, index: Int, brailleAfter: Boolean) = LineSettings(
    voiceRole = place(voice),
    brailleRole = place(braille, brailleAfter),
    voiceLetter = shortcut == 1,
    brailleLetter = shortcut != 0,
    voiceHotKey = hotKey == 1 || hotKey == 2,
    voiceHotKeyDots = hotKey == 2,
    brailleHotKey = hotKey != 0,
    index = index == 1,
)

/** The device's braille codes, as liblouis tables. */
public object BrailleTables {
    /** The device's US braille code (EBAE), `BrailleCode` 0. */
    public const val US: Int = 0
    /** Unified English Braille, `BrailleCode` 1. */
    public const val UEB: Int = 1
    private val BY_GRADE: Map<Int, List<String>> = mapOf(
        // Each code's tables: grade 0 (computer), grade 1 and grade 2. A code the device has and
        // no table here falls to UEB at the same grade: better than nothing, and the person can
        // choose a table we have.
        US to listOf("en-us-comp8.ctb", "en-us-g1.ctb", "en-us-g2.ctb"),
        UEB to listOf("en-us-comp8.ctb", "en-ueb-g1.ctb", "en-ueb-g2.ctb"),
        2 to listOf("es.tbl", "es-g1.ctb", "es-g2.ctb"), // Spanish
        3 to listOf("es.tbl", "es-g1.ctb", "es-g2.ctb"), // Spanish (liblouis)
        4 to listOf("fr-bfu-comp8.utb", "fr-bfu-comp6.utb", "fr-bfu-g2.ctb"), // French unified
        5 to listOf("fr-bfu-comp8.utb", "fr-bfu-comp6.utb", "fr-bfu-g2.ctb"), // French
        6 to listOf("de-de-comp8.ctb", "de-g1.ctb", "de-g2.ctb"), // German
        7 to listOf("it-it-comp8.utb", "it-it-comp6.utb", "it-it-comp6.utb"), // Italian
        8 to listOf("en-gb-comp8.ctb", "en-gb-g1.utb", "en-GB-g2.ctb"), // UK
        9 to listOf("ar-ar-comp8.utb", "ar-ar-g1.utb", "ar-ar-g2.ctb"), // Arabic
        10 to listOf("da-dk-g08.ctb", "da-dk-g16.ctb", "da-dk-g26.ctb"), // Danish
        11 to listOf("da-dk-g08_1993.ctb", "da-dk-g16_1993.ctb", "da-dk-g26_1993.ctb"), // Danish 1993
        12 to listOf("sv-g0.utb", "sv-g1.ctb", "sv-g2.ctb"), // Swedish
        13 to listOf("pl-pl-comp8.ctb", "pl-pl-comp8.ctb", "pl-pl-comp8.ctb"), // Polish
        14 to listOf("pt-pt-comp8.ctb", "pt-pt-g1.utb", "pt-pt-g2.ctb"), // Portuguese
        15 to listOf("pt-pt-comp8.ctb", "pt-pt-g1.utb", "pt-pt-g2.ctb"), // Brazilian
        16 to listOf("nl-comp8.utb", "nl-NL-g0.utb", "nl-NL-g0.utb"), // Dutch (Classic)
        34 to listOf("nl-comp8.utb", "nl-NL-g0.utb", "nl-NL-g0.utb"), // Dutch
        17 to listOf("nl-comp8.utb", "nl-NL-g0.utb", "nl-NL-g0.utb"), // Belgian
        18 to listOf("ga-g1.utb", "ga-g1.utb", "ga-g2.ctb"), // Irish
        19 to listOf("he-IL-comp8.utb", "he-IL.utb", "he-IL.utb"), // Hebrew
        20 to listOf("ru-comp8.utb", "ru-ru-g1.ctb", "ru-ru-g1.ctb"), // Russian
        21 to listOf("hr-comp8.utb", "hr-g1.ctb", "hr-g1.ctb"), // Croatian
        22 to listOf("tr-g1.ctb", "tr-g1.ctb", "tr-g2.ctb"), // Turkish
        23 to listOf("el.ctb", "el.ctb", "el.ctb"), // Greek
        28 to listOf("lt-8dot.utb", "lt-6dot.utb", "lt-6dot.utb"), // Lithuanian
        32 to listOf("no-no-comp8.ctb", "no-no-g1.ctb", "no-no-g2.ctb"), // Norwegian
        33 to listOf("uk-comp.utb", "uk.utb", "uk.utb"), // Ukrainian
        36 to listOf("cs-comp8.utb", "cs-g1.ctb", "cs-g1.ctb"), // Czech
        38 to listOf("sk-sk.utb", "sk-sk-g1.utb", "sk-sk-g1.utb"), // Slovak
        39 to listOf("ro-g0.utb", "ro.ctb", "ro.ctb"), // Romanian
    )

    /** The brackets of a shortcut letter and the signs of a dialog and a submenu, as Braille ASCII. */
    public fun signs(code: Int, grade: Int): BrailleSigns {
        val (open, close) = when {
            grade == 0 -> "(" to ")"
            code == UEB -> "\"<" to "\">"
            code == US -> "7" to "7"
            else -> "(" to ")"
        }
        return BrailleSigns(open, close, dialog = "\"\"\"", pullDown = " 3o")
    }

    /** Whether there are tables here for braille code [code]; one without falls to UEB. */
    public fun has(code: Int): Boolean = code in BY_GRADE

    /** The table list for braille code [code] at [grade] (0 computer, 1, 2); computer braille in eight-dot mode. */
    public fun tables(code: Int, grade: Int, eightDot: Boolean): String {
        val set = BY_GRADE[code] ?: BY_GRADE.getValue(UEB)
        val at = if (eightDot) 0 else grade.coerceIn(0, 2)
        return set[at]
    }
}

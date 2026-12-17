package dev.emassey0135.braillesense.braille

import android.content.Context
import android.util.Log

/**
 * One of the Global Options the SDK follows: its [key] in the device's settings provider, the
 * value the device starts at, and the values it can hold, as the device stores them.
 */
public enum class GlobalOption(
    /** Its name in the settings provider. */
    public val key: String,
    /** The value the device starts at, used where none can be read. */
    public val default: Int,
    /** The values it can hold; anything else is read as [default]. */
    public val values: IntRange,
) {
    /** Braille Code: 0 US, 1 UEB, and the rest as `BrailleTables` has them. */
    BRAILLE_CODE("BrailleCode", BrailleTables.UEB, 0..40),

    /** View/Input grade: 0 computer, 1 uncontracted, 2 contracted braille. */
    GRADE("ViewInputGrade", 2, 0..2),

    /** Eight dot mode: 0 off, 1 on. */
    EIGHT_DOT("EightDotMode", 0, 0..1),

    /** Message display time, in seconds: 0 is Ignore, a message not shown on the cells at all. */
    MESSAGE_TIME("MessageDisplayTime", 3, 0..10),

    /** Braille Control information: 0 off, 1 before, 2 after. */
    BRAILLE_ROLE("ControlInformation", 2, 0..2),

    /** Voice Control information: 0 off, 1 before, 2 after. */
    VOICE_ROLE("VoiceControlInformation", 2, 0..2),

    /** Keyboard echo: 0 off, 1 characters and words, 2 characters, 3 words; the stock box also takes 4 as 1 and 5 as 2. */
    KEYBOARD_ECHO("KeyboardEcho", 1, 0..5),

    /** Index Reporting: 0 off, 1 on. */
    INDEX_REPORTING("IndexReporting", 1, 0..1),

    /** Hot key information: 0 off, 1 letters, 2 dot patterns, 3 braille only. */
    HOT_KEYS("HotKeyInformation", 1, 0..3),

    /** Announce shortcut keys: 0 off, 1 on, 2 braille only. */
    SHORTCUT_KEYS("AnnounceShortcutKeys", 1, 0..2),

    /** Automatically Open Menus with Shortcut: 0 a letter only goes to its item, 1 it opens or runs it. */
    OPENS_ON_LETTER("SupportShortCut", 1, 0..1),

    /** Double Tap to route the cursor, in the gesture options: 0 off, 1 on. */
    DOUBLE_TAP_ROUTES("GestureDoubleTapCursor", 0, 0..1),
}

/** A value for each [GlobalOption], as the device stores them. */
public class OptionValues private constructor(private val values: Map<GlobalOption, Int>) {
    /** The value of [option]. */
    public operator fun get(option: GlobalOption): Int = values[option] ?: option.default

    /** These values with [option] set to [value], or to its default where [value] is not one it can hold. */
    public fun with(option: GlobalOption, value: Int): OptionValues =
        OptionValues(values + (option to (if (value in option.values) value else option.default)))

    /** The values as rows of name and value, as the device's settings provider holds them. */
    public val rows: Map<String, String> get() = GlobalOption.entries.associate { it.key to get(it).toString() }

    override fun equals(other: Any?): Boolean = other is OptionValues && GlobalOption.entries.all { get(it) == other[it] }

    override fun hashCode(): Int = GlobalOption.entries.map(::get).hashCode()

    override fun toString(): String = GlobalOption.entries.joinToString(prefix = "OptionValues(", postfix = ")") { "${it.key}=${get(it)}" }

    /** Reading values. */
    public companion object {
        /** Every option at the value the device starts at. */
        public val DEFAULTS: OptionValues = OptionValues(emptyMap())

        /**
         * The values in [rows] of name and value, as the settings provider or a copy of it holds
         * them. What is missing, is not a number, is -1 (which the device's own code reads as "the
         * default") or is not a value the option can hold is the option's default.
         */
        public fun of(rows: Map<String, String>): OptionValues = OptionValues(
            GlobalOption.entries.mapNotNull { option ->
                rows[option.key]?.trim()?.toIntOrNull()?.takeIf { it in option.values }?.let { option to it }
            }.toMap(),
        )
    }
}

/** Somewhere the person's Global Options can be read. */
public fun interface OptionSource {
    /** The options as rows of name and value, or null where they cannot be read here. */
    public fun read(): Map<String, String>?
}

/**
 * The device's settings provider itself, `content://com.selvashc.settingsprovider/braille_settings`.
 * Firmware before 1.5 lets any app read it. From 1.5 it answers only apps signed with HIMS's own
 * key (and the system and the shell): any other app is refused with a `SecurityException`, which is
 * read here as null and logged once.
 */
public class DeviceOptions(private val context: Context) : OptionSource {
    /** Whether the device refused the last read: firmware 1.5 or later. */
    @Volatile public var refused: Boolean = false
        private set

    private var logged = false

    override fun read(): Map<String, String>? = try {
        context.contentResolver.query(BrailleSettings.URI, null, null, null, null)?.use { rows ->
            val name = rows.getColumnIndexOrThrow("name")
            val value = rows.getColumnIndexOrThrow("value")
            buildMap { while (rows.moveToNext()) rows.getString(name)?.let { put(it, rows.getString(value).orEmpty()) } }
        }.also { refused = false }
    } catch (e: SecurityException) {
        refused = true
        if (!logged) {
            logged = true
            Log.w(TAG, "The device refused its Global Options (firmware 1.5 or later); using the app's own copy: ${e.message}")
        }
        null
    } catch (e: RuntimeException) {
        Log.w(TAG, "The device's Global Options could not be read", e)
        null
    }

    private companion object {
        const val TAG = "BrailleSenseOptions"
    }
}

/**
 * The app's own copy of the Global Options the SDK follows: what it reads by when nothing else can
 * be read, and what the person sets in the app's options form. It is kept in device-protected
 * storage, so a service that runs before the first unlock can read it too.
 */
public class OwnOptions(context: Context) : OptionSource {
    private val prefs = context.createDeviceProtectedStorageContext().getSharedPreferences(NAME, Context.MODE_PRIVATE)

    override fun read(): Map<String, String> =
        GlobalOption.entries.mapNotNull { option -> prefs.getString(option.key, null)?.let { option.key to it } }.toMap()

    /** Keeps [values] as the app's own copy. */
    public fun write(values: OptionValues) {
        val held = read()
        if (held.size == GlobalOption.entries.size && OptionValues.of(held) == values) return
        val edit = prefs.edit()
        values.rows.forEach { (name, value) -> edit.putString(name, value) }
        edit.apply()
    }

    private companion object {
        const val NAME = "dev.emassey0135.braillesense.options"
    }
}

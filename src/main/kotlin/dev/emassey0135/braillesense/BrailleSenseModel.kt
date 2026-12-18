package dev.emassey0135.braillesense

import android.os.Build

/**
 * Which BrailleSense the app runs on, where the models differ. The BrailleSense 6 (the full-size H632B and the Mini
 * H620B, Android 12) keeps HIMS's older names for its own apps, `com.jawon.han.*`, where the BrailleSense 7 (Android
 * 15) has `com.selvashc.*`: its settings provider, its File Manager and its system UI. The braille keyboard and the
 * cell and speech output are the same services on both, under the same names.
 */
public object BrailleSenseModel {
    /** Whether [model], a device's `Build.MODEL`, is a BrailleSense 6: H632B, or the Mini, H620B. */
    public fun isSix(model: String?): Boolean = model?.startsWith("H6") == true

    /** Whether this device is a BrailleSense 6. */
    public val six: Boolean get() = isSix(Build.MODEL)
}

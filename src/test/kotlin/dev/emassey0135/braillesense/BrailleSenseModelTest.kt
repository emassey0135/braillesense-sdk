package dev.emassey0135.braillesense

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BrailleSenseModelTest {
    @Test fun theFullSizeSixAndTheMiniAreSixes() {
        assertTrue(BrailleSenseModel.isSix("H632B"))
        assertTrue(BrailleSenseModel.isSix("H620B"))
    }

    @Test fun theSevenAndAnythingElseAreNot() {
        for (model in listOf("H732B", "Pixel 8", "", null)) assertFalse(BrailleSenseModel.isSix(model))
    }
}

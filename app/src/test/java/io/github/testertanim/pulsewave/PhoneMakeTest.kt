package io.github.testertanim.pulsewave

import io.github.testertanim.pulsewave.ui.settings.PhoneMake
import io.github.testertanim.pulsewave.ui.settings.phoneMake
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneMakeTest {

    @Test
    fun brandsThatShareStepsAreRecognisedByAnyName() {
        assertEquals(PhoneMake.Xiaomi, phoneMake("Xiaomi"))
        assertEquals(PhoneMake.Xiaomi, phoneMake("POCO"))
        assertEquals(PhoneMake.Samsung, phoneMake("samsung"))
        assertEquals(PhoneMake.Huawei, phoneMake("HONOR"))
        assertEquals(PhoneMake.Oppo, phoneMake("realme"))
        assertEquals(PhoneMake.Vivo, phoneMake("vivo"))
    }

    @Test
    fun anyOtherMakeGetsTheGeneralSteps() {
        assertEquals(PhoneMake.Other, phoneMake("Google"))
        assertEquals(PhoneMake.Other, phoneMake(""))
    }
}

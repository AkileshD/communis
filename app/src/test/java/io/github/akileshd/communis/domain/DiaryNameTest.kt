package io.github.akileshd.communis.domain

import io.github.akileshd.communis.domain.model.DiaryName
import io.github.akileshd.communis.domain.model.DiaryName.Validation
import org.junit.Assert.assertEquals
import org.junit.Test

class DiaryNameTest {
    @Test fun namesAreTrimmedAndKeyedIgnoringCase() {
        assertEquals(Validation.Valid("Movies", "movies"), DiaryName.validate("  Movies "))
        assertEquals(DiaryName.keyOf("GAMES"), DiaryName.keyOf("games"))
        assertEquals(Validation.Blank, DiaryName.validate("   "))
    }

    @Test fun thirtyCodePointsNotThirtyChars() {
        val thirty = "🎬".repeat(30)
        assertEquals(60, thirty.length)
        assertEquals(Validation.Valid(thirty, thirty), DiaryName.validate(thirty))
        assertEquals(Validation.TooLong, DiaryName.validate("a".repeat(31)))
    }

    @Test fun composedAndDecomposedNamesAreTheSame() {
        val decomposed = "Café"
        val v = DiaryName.validate(decomposed) as Validation.Valid
        assertEquals("Café", v.name)
        assertEquals(DiaryName.keyOf("CAFÉ"), v.key)
    }

    @Test fun othersIsTheAppsOwnButAnOlderDiaryKeepsIt() {
        assertEquals(true, DiaryName.isReserved(DiaryName.keyOf(" OTHERS ")))
        assertEquals(false, DiaryName.isReserved("other"))
        assertEquals(false, DiaryName.isReserved("others", currentKey = "others"))
    }
}

package io.github.akileshd.communis.domain.model

import io.github.akileshd.communis.domain.model.FolderName.Validation
import org.junit.Assert.assertEquals
import org.junit.Test

class FolderNameTest {
    @Test fun trimsAndKeysLowercase() =
        assertEquals(Validation.Valid("Films", "films"), FolderName.validate("  Films \n"))

    @Test fun blank() {
        assertEquals(Validation.Blank, FolderName.validate(""))
        assertEquals(Validation.Blank, FolderName.validate(" \t "))
    }

    @Test fun lengthLimitCountsCharacters() {
        assertEquals("x".repeat(50), (FolderName.validate("x".repeat(50)) as Validation.Valid).name)
        assertEquals(Validation.TooLong, FolderName.validate("x".repeat(51)))
        // 50 emoji are 100 UTF-16 units but 50 characters.
        val emoji = "🎬".repeat(50)
        assertEquals(emoji, (FolderName.validate(emoji) as Validation.Valid).name)
    }

    @Test fun composedAndDecomposedAccentsAreTheSameName() {
        val composed = FolderName.validate("Été") as Validation.Valid
        val decomposed = FolderName.validate("Été") as Validation.Valid
        assertEquals(composed, decomposed)
        assertEquals("été", composed.key)
    }

    @Test fun caseIgnoredInKey() = assertEquals(
        (FolderName.validate("ANIME") as Validation.Valid).key,
        (FolderName.validate("anime") as Validation.Valid).key,
    )
}

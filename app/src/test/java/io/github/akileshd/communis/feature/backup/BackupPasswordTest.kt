package io.github.akileshd.communis.feature.backup

import io.github.akileshd.communis.feature.backup.domain.BackupPassword
import io.github.akileshd.communis.feature.backup.domain.BackupPassword.Problem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackupPasswordTest {
    @Test fun tenCharactersThatMatchAreEnough() = assertNull(BackupPassword.check("abcdefghij", "abcdefghij"))

    @Test fun shorterIsRefusedFirst() = assertEquals(Problem.TooShort, BackupPassword.check("abcdefghi", "different"))

    @Test fun theyMustMatchExactly() {
        assertEquals(Problem.Mismatch, BackupPassword.check("abcdefghij", "abcdefghiJ"))
        assertEquals(Problem.Mismatch, BackupPassword.check("abcdefghij", "abcdefghijk"))
        assertEquals(Problem.Mismatch, BackupPassword.check("abcdefghij", ""))
    }

    @Test fun spacesAndAnyCharactersCount() = assertNull(BackupPassword.check("  ünïcødé 🙂 ", "  ünïcødé 🙂 "))
}

package io.github.akileshd.communis.feature.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import io.github.akileshd.communis.feature.editor.ui.FieldSync
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Typing faster than the ViewModel answers must not lose letters (DECISIONS.md #163). */
class FieldSyncTest {
    private fun v(text: String, cursor: Int = text.length) = TextFieldValue(text, TextRange(cursor))

    @Test fun lateEchoesNeverOverwriteWhatWasTypedSince() {
        val sync = FieldSync(v(""))
        listOf("t", "th", "the").forEach { assertTrue(sync.fieldChanged(v(it))) }
        // The answers come back late, and one of them was skipped.
        assertFalse(sync.valueArrived(v("t")))
        assertTrue(sync.fieldChanged(v("the ")))
        assertFalse(sync.valueArrived(v("the")))
        assertFalse(sync.valueArrived(v("the ")))
    }

    @Test fun changesFromOutsideAreTakenOver() {
        val sync = FieldSync(v(""))
        assertTrue("a loaded draft", sync.valueArrived(v("draft")))
        assertFalse("the field now shows it", sync.fieldChanged(v("draft")))
        sync.fieldChanged(v("draft x"))
        assertTrue("bold, while an echo is still on its way", sync.valueArrived(v("draft **x**", 9)))
        assertFalse(sync.fieldChanged(v("draft **x**", 9)))
        assertTrue("only the cursor moved", sync.valueArrived(v("draft **x**", 0)))
        assertFalse(sync.valueArrived(v("draft **x**", 0)))
    }

    @Test fun typingAndDeletingBeforeTheAnswerStillReachesTheViewModel() {
        val sync = FieldSync(v("a"))
        assertTrue(sync.fieldChanged(v("ab")))
        // Back to what the ViewModel last showed: it must still hear about it.
        assertTrue(sync.fieldChanged(v("a")))
        assertFalse(sync.valueArrived(v("ab")))
        assertFalse(sync.valueArrived(v("a")))
    }

    @Test fun aSlowViewModelIsSimulatedEndToEnd() {
        // The field types; every answer arrives three keystrokes late.
        val sync = FieldSync(v(""))
        var field = v("")
        val answers = ArrayDeque<TextFieldValue>()
        val text = "the quick brown fox jumps over the lazy dog"
        text.forEach { c ->
            field = v(field.text + c)
            if (sync.fieldChanged(field)) answers.addLast(field)
            if (answers.size > 3) answers.removeFirst().let { if (sync.valueArrived(it)) field = it }
        }
        while (answers.isNotEmpty()) answers.removeFirst().let { if (sync.valueArrived(it)) field = it }
        assertEquals(text, field.text)
    }
}

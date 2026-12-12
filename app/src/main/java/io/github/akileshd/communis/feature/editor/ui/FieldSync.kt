package io.github.akileshd.communis.feature.editor.ui

import androidx.compose.ui.text.input.TextFieldValue

/**
 * Keeps a text field and the ViewModel's copy of it in step without losing keystrokes (DECISIONS.md
 * #163). The field is ahead while typing: by the time a value comes back, more may have been
 * typed. A value the field itself sent is therefore only an echo and is ignored; anything else (a
 * loaded draft, a formatting button, an inserted picture) is a real change from outside.
 */
internal class FieldSync(initial: TextFieldValue) {
    /** What both sides last agreed on, or will once the echoes are back. */
    private var latest: TextFieldValue = initial

    /** Sent to the ViewModel and not seen again yet, oldest first. */
    private val sent = ArrayDeque<TextFieldValue>()

    /** The field now holds [value]: true if the ViewModel must be told. */
    fun fieldChanged(value: TextFieldValue): Boolean {
        if (value == latest) return false
        latest = value
        sent.addLast(value)
        // Values in between may never come back (state is conflated), and refused ones never do.
        if (sent.size > MAX_SENT) sent.removeFirst()
        return true
    }

    /** The ViewModel's value is now [value]: true if the field must take it over. */
    fun valueArrived(value: TextFieldValue): Boolean {
        val echo = sent.lastIndexOf(value)
        if (echo >= 0) {
            repeat(echo + 1) { sent.removeFirst() }
            return false
        }
        if (value == latest) return false
        sent.clear()
        latest = value
        return true
    }

    private companion object {
        const val MAX_SENT = 256
    }
}

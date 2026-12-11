package io.github.akileshd.communis.feature.voice.domain

/** What a tap on the mic does (DECISIONS.md #122). Pure, unit-tested. */
enum class MicAction {
    /** Voice notes are off in Settings: no mic is shown and the app never asks. */
    Hidden,

    /** Permission granted: open the recording sheet. */
    Record,

    /** First tap ever: show the system prompt once. */
    Ask,

    /** Asked before and not granted: one calm line with "Open settings"; never prompt again by itself. */
    ShowDenied,
}

object MicAccess {
    fun onTap(enabled: Boolean, granted: Boolean, askedBefore: Boolean): MicAction = when {
        !enabled -> MicAction.Hidden
        granted -> MicAction.Record
        !askedBefore -> MicAction.Ask
        else -> MicAction.ShowDenied
    }

    fun afterPrompt(granted: Boolean): MicAction = if (granted) MicAction.Record else MicAction.ShowDenied

    /** Turning Voice notes off gives the permission back (API 33+, takes effect when the process ends). */
    fun shouldRevoke(enabledBefore: Boolean, enabledAfter: Boolean, sdkInt: Int): Boolean =
        enabledBefore && !enabledAfter && sdkInt >= REVOKE_MIN_SDK

    const val REVOKE_MIN_SDK = 33
}

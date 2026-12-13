package io.github.akileshd.communis.core.designsystem.component

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import io.github.akileshd.communis.R
import io.github.akileshd.communis.core.designsystem.CommunisTheme
import io.github.akileshd.communis.core.designsystem.icon.CommunisIcons
import io.github.akileshd.communis.domain.details.FixedStamp
import io.github.akileshd.communis.domain.details.Stamp

/** The fixed stamps' words in the app's language (the index keeps the English word, #176 b). */
@StringRes
fun FixedStamp.labelRes(): Int = when (this) {
    FixedStamp.MOVED -> R.string.stamp_moved
    FixedStamp.LAUGHED -> R.string.stamp_laughed
    FixedStamp.CRIED -> R.string.stamp_cried
    FixedStamp.COMFORTING -> R.string.stamp_comforting
    FixedStamp.UNSETTLING -> R.string.stamp_unsettling
    FixedStamp.BEAUTIFUL -> R.string.stamp_beautiful
    FixedStamp.SLOW_BURN -> R.string.stamp_slow_burn
    FixedStamp.STAYED -> R.string.stamp_stayed
}

/** What a stamp says on screen. */
@Composable
fun stampWord(stamp: Stamp): String = when (stamp) {
    is Stamp.Fixed -> stringResource(stamp.stamp.labelRes())
    is Stamp.Custom -> stamp.word
}

/**
 * One stamp (DESIGN.md → Stamp, #166): an outlined label, the word in capitals at 11 sp with +8%
 * tracking (small caps stand-in, #176 d); fixed stamps carry the Stamp icon. Tappable when
 * [onClick] is set (then a 48 dp target); [selected] draws it in Marigold. TalkBack reads
 * "Stamp: Cried" plus [state] ("selected") when given.
 */
@Composable
fun StampChip(
    stamp: Stamp,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    state: String? = null,
    onClickLabel: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val palette = CommunisTheme.palette
    val sizes = CommunisTheme.sizes
    val spacing = CommunisTheme.spacing
    val word = stampWord(stamp)
    val label = stringResource(R.string.stamp_label, word)
    val content = if (selected) palette.accentText else palette.muted
    val locale = LocalConfiguration.current.locales[0]
    val inner: @Composable () -> Unit = {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .heightIn(min = sizes.stampHeight)
                .padding(horizontal = spacing.xs),
        ) {
            if (stamp is Stamp.Fixed) {
                Icon(CommunisIcons.Stamp, contentDescription = null, modifier = Modifier.size(sizes.stampIcon))
                Spacer(Modifier.width(spacing.xxs))
            }
            Text(word.uppercase(locale), style = CommunisTheme.type.stamp)
        }
    }
    val described = Modifier.semantics(mergeDescendants = true) {
        contentDescription = label
        state?.let { stateDescription = it }
    }
    if (onClick == null) {
        Surface(
            shape = CommunisTheme.shapes.small,
            color = palette.background,
            contentColor = content,
            border = BorderStroke(sizes.hairline, palette.chipStroke),
            modifier = modifier.then(described),
            content = inner,
        )
    } else {
        // A clickable Surface keeps a 48 dp touch target (minimumInteractiveComponentSize).
        Surface(
            onClick = onClick,
            shape = CommunisTheme.shapes.small,
            color = palette.background,
            contentColor = content,
            border = BorderStroke(sizes.hairline, if (selected) palette.accentText else palette.chipStroke),
            modifier = modifier
                .then(described)
                .semantics {
                    role = Role.Button
                    onClickLabel?.let { onClick(label = it) { onClick(); true } }
                },
            content = inner,
        )
    }
}

/** A read-only row of stamps that wraps (entry view, #166). */
@Composable
fun StampRow(stamps: List<Stamp>, modifier: Modifier = Modifier) {
    val spacing = CommunisTheme.spacing
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(spacing.xs),
        verticalArrangement = Arrangement.spacedBy(spacing.xs),
    ) {
        stamps.forEach { StampChip(it) }
    }
}

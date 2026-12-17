package io.github.akileshd.communis.feature.entry

import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.SavedStateHandle
import io.github.akileshd.communis.core.designsystem.CommunisColors
import io.github.akileshd.communis.core.designsystem.color.ColorMath
import io.github.akileshd.communis.core.designsystem.cover.CoverUi
import io.github.akileshd.communis.domain.model.EntryContent
import io.github.akileshd.communis.domain.model.ImageRef
import io.github.akileshd.communis.domain.model.ImageSource
import io.github.akileshd.communis.domain.model.ImageLayout
import io.github.akileshd.communis.domain.model.ImageToken
import io.github.akileshd.communis.domain.text.BodyTokens
import io.github.akileshd.communis.feature.entry.ui.EntryUiState
import io.github.akileshd.communis.feature.entry.ui.EntryViewModel
import io.github.akileshd.communis.testing.FakeEntryRepository
import io.github.akileshd.communis.testing.FakeImageRefRepository
import io.github.akileshd.communis.testing.FakeImageStore
import io.github.akileshd.communis.testing.T0
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EntryViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val entries = FakeEntryRepository()
    private val refs = FakeImageRefRepository()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    private fun vm(id: String) = EntryViewModel(SavedStateHandle(mapOf(EntryViewModel.ARG_ENTRY_ID to id)), entries, refs, FakeImageStore(refs), io.github.akileshd.communis.testing.FakeDiaryRepository(entries), java.time.Clock.fixed(T0, java.time.ZoneOffset.UTC), java.time.ZoneOffset.UTC)

    @Test fun imageEntryGetsRatioHighlightWordsAndADarkField() = runTest(dispatcher) {
        val imageId = "00000000-0000-4000-8000-000000000001"
        refs.refs[imageId] = ImageRef(imageId, ImageSource.DEVICE, 1600, 900, "image/jpeg", 1, T0)
        val sky = 0xFF9CC3E0.toInt()
        val e = entries.create(
            EntryContent(
                "Frieren, episode 10",
                "What gets me is the quiet.\n\n> Time isn't the enemy in this show.",
                LocalDate.of(2026, 12, 8),
                coverImageId = imageId,
                accentColor = sky,
            ),
        )
        val vm = vm(e.id)
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        val s = vm.uiState.value as EntryUiState.Ready
        assertTrue(s.cover is CoverUi.Image)
        assertEquals(16f / 9f, s.coverAspect ?: 0f, 0.001f)
        assertEquals("Time isn't the enemy in this show.", s.highlight)
        assertEquals(13, s.wordCount)
        val ink = CommunisColors.FieldInk.toArgb()
        assertTrue(ColorMath.contrast(ink, s.field.color.toArgb()) >= 7.0)
        assertTrue(ColorMath.contrast(s.field.label.toArgb(), s.field.color.toArgb()) >= 4.5)
    }

    @Test fun inlineImagesAreResolvedAndUnknownIdsLeftOut() = runTest(dispatcher) {
        val known = "00000000-0000-4000-8000-000000000002"
        val unknown = "00000000-0000-4000-8000-000000000009"
        refs.refs[known] = ImageRef(known, ImageSource.CAMERA, 600, 900, "image/jpeg", 1, T0)
        val body = "Text\n" + BodyTokens.imageToken(ImageToken(known, ImageLayout.Scrap, "the bench")) + "\n" + BodyTokens.imageToken(ImageToken(unknown))
        val e = entries.create(EntryContent("Walk", body, LocalDate.of(2026, 12, 6)))
        val vm = vm(e.id)
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        val s = vm.uiState.value as EntryUiState.Ready
        assertEquals(setOf(known), s.images.keys)
        assertEquals(600f / 900f, s.images.getValue(known).aspect, 0.001f)
        assertEquals(3, s.blocks.size)
    }

    @Test fun openingALetterOnItsDayMarksItReadAndBeforeItOnlySaysWhenItOpens() = runTest(dispatcher) {
        val day = LocalDate.of(2026, 12, 8)
        val arrived = entries.create(EntryContent("Now", "b", day, opensOn = day))
        val waiting = entries.create(EntryContent("Later", "b", day, opensOn = day.plusDays(1)))
        listOf(arrived, waiting).forEach { e ->
            val vm = vm(e.id)
            backgroundScope.launch { vm.uiState.collect {} }
            advanceUntilIdle()
            assertEquals(if (e === waiting) day.plusDays(1) else null, (vm.uiState.value as EntryUiState.Ready).opensOn)
        }
        assertTrue(entries.getEntry(arrived.id)?.letterReadAt != null)
        assertNull(entries.getEntry(waiting.id)?.letterReadAt)
    }

    @Test fun defaultCoverUsesPaletteDeepAndNoHighlight() = runTest(dispatcher) {
        val e = entries.create(EntryContent("Perfect Days", "No quotes here.", LocalDate.of(2026, 12, 6)))
        val vm = vm(e.id)
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        val s = vm.uiState.value as EntryUiState.Ready
        val cover = s.cover as CoverUi.Default
        assertNull(s.coverAspect)
        assertNull(s.highlight)
        val deep = cover.palette.deep.toArgb()
        assertEquals(ColorMath.fieldColor(deep, CommunisColors.FieldInk.toArgb()), s.field.color.toArgb())
    }

    @Test fun togglePinFlipsPinned() = runTest(dispatcher) {
        val e = entries.create(EntryContent("Aftersun", "body", LocalDate.of(2026, 12, 1)))
        val vm = vm(e.id)
        backgroundScope.launch { vm.uiState.collect {} }
        advanceUntilIdle()
        assertFalse((vm.uiState.value as EntryUiState.Ready).pinned)
        vm.togglePin()
        advanceUntilIdle()
        assertTrue((vm.uiState.value as EntryUiState.Ready).pinned)
        vm.togglePin()
        advanceUntilIdle()
        assertFalse((vm.uiState.value as EntryUiState.Ready).pinned)
    }
}

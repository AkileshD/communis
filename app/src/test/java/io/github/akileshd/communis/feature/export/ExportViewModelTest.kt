package io.github.akileshd.communis.feature.export

import io.github.akileshd.communis.feature.export.data.PdfWriter
import io.github.akileshd.communis.feature.export.domain.PdfContent
import io.github.akileshd.communis.feature.export.ui.ExportState
import io.github.akileshd.communis.feature.export.ui.ExportViewModel
import io.github.akileshd.communis.feature.export.ui.PickedFile
import io.github.akileshd.communis.testing.FakeAudioRepository
import io.github.akileshd.communis.testing.FakeEntryRepository
import io.github.akileshd.communis.testing.FakeImageRefRepository
import io.github.akileshd.communis.testing.entryOn
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExportViewModelTest {
    private val entries = FakeEntryRepository().apply { put(entryOn("e", LocalDate.of(2026, 12, 12), "T")) }
    private val file = object : PickedFile {
        val out = ByteArrayOutputStream()
        val opened = mutableListOf<String>()
        val deleted = mutableListOf<String>()
        var failOpen = false
        override fun open(uri: String): OutputStream = if (failOpen) throw IOException("gone") else out.also { opened += uri }
        override fun delete(uri: String) {
            deleted += uri
        }
    }
    private var failWrite = false
    private val writer = object : PdfWriter {
        override suspend fun write(content: PdfContent, out: OutputStream) {
            out.write(1)
            if (failWrite) throw IOException("disk full")
        }
    }

    private fun TestScope.vm() = ExportViewModel(entries, FakeImageRefRepository(), FakeAudioRepository(), writer, file, backgroundScope)

    @Test fun nothingIsWrittenUntilAFileWasPicked() = runTest {
        val vm = vm()
        assertEquals(ExportState.Hidden, vm.state.value)
        vm.ask()
        assertEquals(ExportState.Asking, vm.state.value)
        vm.dismiss()
        advanceUntilIdle()
        assertEquals(ExportState.Hidden, vm.state.value)
        assertTrue(file.opened.isEmpty())
    }

    @Test fun savesToThePickedFile() = runTest {
        val vm = vm()
        vm.ask()
        vm.save("e", "content://docs/1")
        assertEquals(ExportState.Saving, vm.state.value)
        vm.dismiss()
        assertEquals("can't be dismissed half-way", ExportState.Saving, vm.state.value)
        testScheduler.runCurrent()
        assertEquals(ExportState.Saved, vm.state.value)
        assertEquals(listOf("content://docs/1"), file.opened)
        assertTrue(file.deleted.isEmpty())
    }

    @Test fun aFailureSaysSoAndLeavesNoHalfFile() = runTest {
        val vm = vm()
        failWrite = true
        vm.save("e", "content://docs/1")
        testScheduler.runCurrent()
        assertEquals(ExportState.Failed, vm.state.value)
        assertEquals(listOf("content://docs/1"), file.deleted)
        failWrite = false
        file.failOpen = true
        vm.save("e", "content://docs/2")
        testScheduler.runCurrent()
        assertEquals(ExportState.Failed, vm.state.value)
        file.failOpen = false
        vm.save("missing", "content://docs/3")
        testScheduler.runCurrent()
        assertEquals(ExportState.Failed, vm.state.value)
        assertEquals(3, file.deleted.size)
    }
}

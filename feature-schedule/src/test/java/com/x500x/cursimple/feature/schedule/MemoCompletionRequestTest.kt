package com.x500x.cursimple.feature.schedule

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.x500x.cursimple.core.kernel.model.MemoNote
import com.x500x.cursimple.core.kernel.model.MemoPriority
import org.junit.Assert.*
import org.junit.Test

class MemoCompletionRequestTest {
    private val note = MemoNote("note", title = "实验报告", body = "说明\n- [ ] 上传报告\n- [ ] 检查附件")

    @Test fun requestingCompletionLeavesTheNoteAndChecklistUntouched() {
        val request = MemoCompletionRequest.from(note, 1)!!
        assertEquals("上传报告", request.label)
        assertFalse(note.completed)
        assertEquals("说明\n- [ ] 上传报告\n- [ ] 检查附件", note.body)
    }

    @Test fun confirmedChecklistChangePreservesNewMetadataAndOtherCompletedItems() {
        val request = MemoCompletionRequest.from(note, 1)!!
        val latest = note.copy(priority = MemoPriority.High, pinned = true,
            body = "说明\n- [ ] 上传报告\n- [x] 检查附件")
        assertEquals(latest.copy(body = "说明\n- [x] 上传报告\n- [x] 检查附件"), request.applyTo(latest))
    }

    @Test fun editedRemovedOrAlreadyCompletedTargetsCannotBeCompletedAgain() {
        val request = MemoCompletionRequest.from(note, 1)!!
        assertNull(request.applyTo(note.copy(body = "说明\n- [ ] 另一项\n- [ ] 检查附件")))
        assertNull(request.applyTo(note.copy(id = "different")))
        assertNull(request.applyTo(note.copy(completed = true)))
        val completed = request.applyTo(note)!!
        assertNull(request.applyTo(completed))
    }

    @Test fun wholeNoteConfirmationKeepsItsChecklistAndRejectsTitleChanges() {
        val request = MemoCompletionRequest.from(note)!!
        val completed = note.copy(completed = true)
        assertEquals(completed, request.applyTo(note))
        assertNull(request.applyTo(note.copy(title = "已修改的标题")))
        val reopen = MemoCompletionRequest.from(completed)!!
        assertTrue(reopen.wasCompleted)
        assertEquals(note, reopen.applyTo(completed))
        assertNull(reopen.applyTo(note))
    }

    @Test fun reopeningOneChecklistItemKeepsOtherItemsAndRequiresTheCapturedState() {
        val checked = note.copy(body = "说明\n- [x] 上传报告\n- [x] 检查附件")
        val reopen = MemoCompletionRequest.from(checked, 1)!!
        assertTrue(reopen.wasCompleted)
        val reopened = checked.copy(body = "说明\n- [ ] 上传报告\n- [x] 检查附件")
        assertEquals(reopened, reopen.applyTo(checked))
        assertNull(reopen.applyTo(reopened))
    }

    @Test fun invalidLinesAndChecklistItemsInCompletedNotesDoNotCreateRequests() {
        assertNull(MemoCompletionRequest.from(note, 0))
        assertNull(MemoCompletionRequest.from(note, -1))
        assertNull(MemoCompletionRequest.from(note, 99))
        assertNull(MemoCompletionRequest.from(note.copy(completed = true), 1))
    }

    @Test fun editorConfirmationIsIdempotentAndRemainsUndoable() {
        val state = MemoBlockEditorState(note.body, clock = { 0L })
        val target = state.lines[1]
        assertFalse(state.canUndo)
        state.confirmCheckToggle(target)
        assertTrue(state.lines[1].checked)
        assertFalse(state.lines[2].checked)
        state.confirmCheckToggle(target)
        val checked = state.lines[1]
        state.confirmCheckToggle(checked)
        assertFalse(state.lines[1].checked)
        state.confirmCheckToggle(checked)
        state.undo()
        assertTrue(state.lines[1].checked)
        state.undo()
        assertEquals(note.body, state.body)
    }

    @Test fun editorConfirmationRejectsEditedAndRemovedLines() {
        val state = MemoBlockEditorState(note.body, clock = { 0L })
        val target = state.lines[1]
        state.onFieldChange(target.id, TextFieldValue("\u200B已修改", TextRange(4)))
        state.confirmCheckToggle(target)
        assertFalse(state.lines[1].checked)
        state.removeBlock(target.id)
        val body = state.body
        state.confirmCheckToggle(target)
        assertEquals(body, state.body)
    }
}

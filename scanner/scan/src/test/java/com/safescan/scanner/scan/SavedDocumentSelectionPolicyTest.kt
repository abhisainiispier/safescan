package com.safescan.scanner.scan

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedDocumentSelectionPolicyTest {
    @Test
    fun reusesSelectionWhenEverySavedUriIsReadable() {
        val saved = setOf("content://provider/file/1", "content://provider/file/2")

        assertTrue(SavedDocumentSelectionPolicy.canReuse(saved, saved))
        assertTrue(
            SavedDocumentSelectionPolicy.canReuse(
                saved,
                saved + "content://provider/file/3"
            )
        )
    }

    @Test
    fun rejectsSelectionWhenAnySavedUriIsNoLongerReadable() {
        val saved = setOf("content://provider/file/1", "content://provider/file/2")
        val readable = setOf("content://provider/file/1")

        assertFalse(SavedDocumentSelectionPolicy.canReuse(saved, readable))
    }

    @Test
    fun rejectsEmptySavedSelection() {
        assertFalse(SavedDocumentSelectionPolicy.canReuse(emptySet(), emptySet()))
    }

    @Test
    fun rejectsBlankSavedUriEvenWhenBlankValueAppearsReadable() {
        assertFalse(
            SavedDocumentSelectionPolicy.canReuse(
                setOf("content://provider/file/1", " "),
                setOf("content://provider/file/1", " ")
            )
        )
    }
}

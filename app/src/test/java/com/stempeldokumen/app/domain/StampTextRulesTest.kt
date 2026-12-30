package com.stempeldokumen.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StampTextRulesTest {

    @Test
    fun `all allowed characters pass through untouched`() {
        val allowed = "A-Z a-z 0-9 .,&'()/-+:\""
        assertEquals(allowed, StampTextRules.filterInput(allowed))
        for (ch in allowed) assertTrue("expected allowed: $ch", StampTextRules.isAllowed(ch))
    }

    @Test
    fun `forbidden characters are filtered per character including pasted input`() {
        val raw = "A\uD83D\uDE00B\nC\tD\u2013E\u2014F\u2019G@H#I;J_K=L%M!N?O*P[Q]R\u00A0S"
        assertEquals("ABCDEFGHIJKLMNOPQRS", StampTextRules.filterInput(raw))
    }

    @Test
    fun `emoji is not counted and cannot occupy field space`() {
        val raw = "a".repeat(50) + "\uD83D\uDE00".repeat(10) + "b".repeat(20)
        val filtered = StampTextRules.filterInput(raw)
        assertEquals("a".repeat(50) + "b".repeat(10), filtered)
        assertEquals(60, filtered.length)
    }

    @Test
    fun `60 characters accepted and 61st rejected`() {
        assertEquals(60, StampTextRules.filterInput("a".repeat(60)).length)
        val sixtyOne = StampTextRules.filterInput("a".repeat(61))
        assertEquals(60, sixtyOne.length)
        assertEquals("a".repeat(60), sixtyOne)
    }

    @Test
    fun `characters after the 60th valid one are dropped`() {
        val raw = "a".repeat(59) + "b" + "c".repeat(10)
        assertEquals("a".repeat(59) + "b", StampTextRules.filterInput(raw))
    }

    @Test
    fun `case is preserved`() {
        assertEquals("Untuk Keperluan PT Bank Contoh", StampTextRules.filterInput("Untuk Keperluan PT Bank Contoh"))
    }

    @Test
    fun `canonicalize trims and collapses whitespace runs`() {
        assertEquals("hello world", StampTextRules.canonicalize("  hello   world  "))
        assertEquals("hello world", StampTextRules.canonicalize("\thello\t\tworld\n"))
        assertEquals("", StampTextRules.canonicalize(""))
        assertEquals("", StampTextRules.canonicalize("     "))
        assertEquals("a b c", StampTextRules.canonicalize("a  b   c"))
        assertEquals("a, b. (c)", StampTextRules.canonicalize(" a,  b.   (c) "))
    }

    @Test
    fun `toFields canonicalizes both fields and keeps punctuation`() {
        val fields = StampTextRules.toFields("  Persyaratan   pembukaan rekening ", "\tPT Bank Contoh\n")
        assertEquals(StampFields("Persyaratan pembukaan rekening", "PT Bank Contoh"), fields)
        assertTrue(fields.isValid)
    }

    @Test
    fun `spaces only and empty values are invalid`() {
        assertFalse(StampTextRules.toFields("   ", "PT Bank Contoh").isValid)
        assertFalse(StampTextRules.toFields("Keperluan", "\t \n").isValid)
        assertFalse(StampFields.EMPTY.isValid)
        assertFalse(StampTextRules.isValidCanonical(""))
        assertFalse(StampTextRules.isValidCanonical("   "))
    }

    @Test
    fun `isValidCanonical enforces charset, length and canonical form`() {
        assertTrue(StampTextRules.isValidCanonical("W".repeat(60)))
        assertFalse(StampTextRules.isValidCanonical("W".repeat(61)))
        assertFalse(StampTextRules.isValidCanonical(" leading"))
        assertFalse(StampTextRules.isValidCanonical("trailing "))
        assertFalse(StampTextRules.isValidCanonical("double  space"))
        assertFalse(StampTextRules.isValidCanonical("emoji \uD83D\uDE00"))
        assertFalse(StampTextRules.isValidCanonical("en\u2013dash"))
        assertFalse(StampTextRules.isValidCanonical("tab\there"))

        val regex = Regex("^[A-Za-z0-9 .,&'()/+\\-:\"]+$")
        val samples = listOf(
            "Persyaratan pembukaan rekening",
            "PT Bank Contoh",
            "he said \"hi\", (a+b)/c & d's - e: f",
            "a@b",
            "nilai: 100%",
            "tilde~",
        )
        for (sample in samples) {
            assertEquals("regex mismatch for $sample", regex.matches(sample), StampTextRules.isValidCanonical(sample))
        }
    }

    @Test
    fun `mixed punctuation survives filtering and canonicalization`() {
        val raw = "  he said \"hi\", (a+b)/c & d's - e: f  "
        val fields = StampTextRules.toFields(raw, "PT. Contoh & Rekan (Cabang)")
        assertEquals("he said \"hi\", (a+b)/c & d's - e: f", fields.purpose)
        assertEquals("PT. Contoh & Rekan (Cabang)", fields.recipient)
        assertTrue(fields.isValid)
    }
}

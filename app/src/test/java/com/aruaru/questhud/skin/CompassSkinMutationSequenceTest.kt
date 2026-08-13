package com.aruaru.questhud.skin

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CompassSkinMutationSequenceTest {
    @Test
    fun `reset intent makes an unfinished import stale`() {
        val mutations = CompassSkinMutationSequence()
        val import = mutations.begin()

        val reset = mutations.begin()

        assertFalse(mutations.isLatest(import))
        assertTrue(mutations.isLatest(reset))
    }

    @Test
    fun `new import makes both an unfinished import and reset stale`() {
        val mutations = CompassSkinMutationSequence()
        val firstImport = mutations.begin()
        val reset = mutations.begin()

        val replacementImport = mutations.begin()

        assertFalse(mutations.isLatest(firstImport))
        assertFalse(mutations.isLatest(reset))
        assertTrue(mutations.isLatest(replacementImport))
    }
}

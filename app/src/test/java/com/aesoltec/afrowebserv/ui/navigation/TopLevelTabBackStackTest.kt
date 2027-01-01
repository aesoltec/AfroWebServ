package com.aesoltec.afrowebserv.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TopLevelTabBackStackTest {

    @Test
    fun `back from Plus visited after Outils returns to Outils then Home`() {
        val stack = TopLevelTabBackStack()
        assertEquals(TopLevelTabKey.HOME, stack.current)
        assertFalse(stack.canGoBack)

        stack.visit(TopLevelTabKey.OUTILS)
        assertEquals(listOf(TopLevelTabKey.HOME, TopLevelTabKey.OUTILS), stack.snapshot())
        assertTrue(stack.canGoBack)

        stack.visit(TopLevelTabKey.PLUS)
        assertEquals(
            listOf(TopLevelTabKey.HOME, TopLevelTabKey.OUTILS, TopLevelTabKey.PLUS),
            stack.snapshot()
        )

        assertEquals(TopLevelTabKey.OUTILS, stack.pop())
        assertEquals(TopLevelTabKey.HOME, stack.pop())
        assertNull(stack.pop())
        assertFalse(stack.canGoBack)
    }

    @Test
    fun `revisiting a previous tab deduplicates stack and preserves exact previous tab`() {
        val stack = TopLevelTabBackStack()
        stack.visit(TopLevelTabKey.OUTILS)
        stack.visit(TopLevelTabKey.PLUS)
        stack.visit(TopLevelTabKey.OUTILS)

        assertEquals(
            listOf(TopLevelTabKey.HOME, TopLevelTabKey.PLUS, TopLevelTabKey.OUTILS),
            stack.snapshot()
        )
        assertEquals(TopLevelTabKey.PLUS, stack.pop())
        assertEquals(TopLevelTabKey.HOME, stack.pop())
    }

    @Test
    fun `visiting Home explicitly resets stack to root anchor`() {
        val stack = TopLevelTabBackStack()
        stack.visit(TopLevelTabKey.OUTILS)
        stack.visit(TopLevelTabKey.PLUS)
        stack.visit(TopLevelTabKey.HOME)

        assertEquals(listOf(TopLevelTabKey.HOME), stack.snapshot())
        assertFalse(stack.canGoBack)
        assertNull(stack.pop())
    }
}

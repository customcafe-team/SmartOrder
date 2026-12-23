package com.cafeorder.app

import com.cafeorder.app.model.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CheckoutOptionsTest {
    private val bakery = MenuItem("bread", "bakery", "소금빵", 3500, storeId = "a")
    private val coffee = MenuItem("coffee", "coffee", "아메리카노", 4000, storeId = "b")
    private val a = Branch("a", "A", "A address")
    private val b = Branch("b", "B", "B address")
    private fun line(menu: MenuItem) = ConfiguredCartItem(menu, defaultMenuOptions(menu), 1)

    @Test fun forkOptionsAreDistinctAndFree() {
        val noFork = line(bakery)
        val fork = noFork.copy(options = noFork.options.copy(fork = true))
        assertEquals(false, noFork.options.fork)
        assertEquals("포크 불필요", noFork.options.label)
        assertEquals("포크 필요", fork.options.label)
        assertNotEquals(noFork.key, fork.key)
        assertEquals(noFork.lineTotal, fork.lineTotal)
        assertEquals(listOf(noFork, fork), decodeCart(encodeCart(listOf(noFork, fork)), listOf(bakery)))
        assertFalse(validMenuOptions(coffee, defaultMenuOptions(coffee).copy(fork = true)))
        assertNull(defaultMenuOptions(coffee).fork)
        assertTrue(supportsFork(bakery.copy(categoryId = "dessert")))
    }

    @Test fun oldCartDataRemainsReadable() {
        val decoded = decodeCart("bread:2:-:-:0,coffee:1:ICE:LARGE:3", listOf(bakery, coffee))
        assertEquals(2, decoded.size)
        assertEquals(false, decoded[0].options.fork)
        assertEquals(2, decoded[0].quantity)
        assertEquals(1500, decoded[1].options.extraPrice)
        assertNull(decoded[1].options.fork)
        assertEquals(false, decodeCart("bread:1", listOf(bakery)).single().options.fork)
        assertTrue(decodeCart("coffee:1:ICE:LARGE:4", listOf(coffee)).isEmpty())
    }

    @Test fun personalCheckoutUsesSelectedStore() {
        assertEquals(b, resolveCheckoutBranch(listOf(line(bakery)), listOf(a, b), b))
        assertEquals(a, resolveCheckoutBranch(listOf(line(bakery), line(coffee)), listOf(a, b), a))
        assertNull(resolveCheckoutBranch(emptyList(), listOf(a, b), a))
        assertEquals(b, resolveCheckoutBranch(listOf(line(bakery)), listOf(b), b))
        assertNull(resolveCheckoutBranch(listOf(line(bakery)), listOf(b), a))
        assertEquals(b, resolveCheckoutBranch(listOf(line(coffee.copy(storeId = null))), listOf(a, b), b))
    }
}

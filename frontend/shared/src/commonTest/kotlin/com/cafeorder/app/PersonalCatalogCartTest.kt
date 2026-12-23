package com.cafeorder.app

import com.cafeorder.app.model.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PersonalCatalogCartTest {
    private val coffeeA = MenuItem("coffee-a", "coffee", "아메리카노", 4000,
        storeId = "a", catalogId = "coffee")
    private val coffeeB = coffeeA.copy(id = "coffee-b", storeId = "b", stockQuantity = 2)
    private val special = coffeeA.copy(id = "special-a", name = "시즌 커피",
        catalogId = "special", exclusiveStoreId = "a")
    private fun row(menu: MenuItem, id: String = "line", count: Int = 1) =
        ServerCartItem(id, "me", menu.id, defaultMenuOptions(menu).toCartJson(), count,
            menu.price, "2026-12-23T00:00:00Z")

    @Test fun commonMenuProjectsToCurrentStoreButPreservesMutationIdentity() {
        val saved = row(coffeeA, count = 2)
        val catalog = listOf(coffeeA, coffeeB)
        val line = resolvePersonalServerCart(listOf(saved), catalog, "b").single()
        assertEquals("line", line.serverId)
        assertEquals("coffee-a", line.sourceMenuId)
        assertEquals("coffee-b", line.menu.id)
        assertNull(line.cartStoreBlock)
        assertTrue(line.menu.canSupply(2))
        assertFalse(line.menu.canSupply(3))
        assertEquals(8000, line.lineTotal)
        val restored = projectPersonalCartLine(line, catalog, "a")
        assertEquals("coffee-a", restored.menu.id)
        assertEquals(line.key, restored.key)
    }

    @Test fun rowsWithSameCatalogAndOptionsResolveToSameTargetVariant() {
        val lines = resolvePersonalServerCart(listOf(row(coffeeA, "a"), row(coffeeB, "b")),
            listOf(coffeeA, coffeeB), "b")
        assertEquals(1, lines.map { it.variantKey }.distinct().size)
        assertEquals(2, lines.map { it.key }.distinct().size)
        // Keep server row identity for safe decrement/delete of legacy rows.
        assertEquals(setOf("coffee-a", "coffee-b"), lines.map { it.sourceMenuId }.toSet())
    }

    @Test fun storeExclusiveMenuIsKeptButBlockedAtOtherStore() {
        val catalog = listOf(special, coffeeB)
        val line = resolvePersonalServerCart(listOf(row(special)), catalog, "b").single()
        assertEquals(CartStoreBlock.EXCLUSIVE_OTHER_STORE, line.cartStoreBlock)
        assertEquals("special-a", line.menu.id)
        assertTrue(line.serverDataValid)
        assertNull(projectPersonalCartLine(line, catalog, "a").cartStoreBlock)
    }

    @Test fun noMatchingCatalogAndDuplicateMappingsFailClosed() {
        val sameNameDifferentCatalog = coffeeB.copy(catalogId = "different")
        val missing = resolvePersonalServerCart(listOf(row(coffeeA)),
            listOf(coffeeA, sameNameDifferentCatalog), "b").single()
        assertEquals(CartStoreBlock.NOT_SOLD_AT_STORE, missing.cartStoreBlock)
        val ambiguous = resolvePersonalServerCart(listOf(row(coffeeA)),
            listOf(coffeeA, coffeeB, coffeeB.copy(id = "duplicate")), "b").single()
        assertEquals(CartStoreBlock.INVALID_MAPPING, ambiguous.cartStoreBlock)
        assertEquals(CartStoreBlock.NO_STORE, projectPersonalCartLine(missing, listOf(coffeeA), null).cartStoreBlock)
    }

    @Test fun localStorageKeepsReferenceWhenProjected() {
        val item = ConfiguredCartItem(coffeeA, defaultMenuOptions(coffeeA), 1)
        val projected = projectPersonalCartLine(item, listOf(coffeeA, coffeeB), "b")
        assertEquals(item.key, projected.key)
        assertEquals(item, decodeCart(encodeCart(listOf(projected)), listOf(coffeeA, coffeeB)).single())
    }
}

package com.cafeorder.app

import com.cafeorder.app.model.*
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ServerCartTest {
    private val coffee = MenuItem("coffee-a", "coffee", "아메리카노", 4000, storeId = "a")
    private val bread = MenuItem("bread-a", "bakery", "소금빵", 3500, storeId = "a")
    private val example = Json.parseToJsonElement("""{"size":"LARGE","extraShot":true,"temperature":"ICE","vanillaSyrup":false}""")
    private fun row(id: String, menu: MenuItem, options: MenuOptions, quantity: Int = 1) =
        ServerCartItem(id, "account-a", menu.id, options.toCartJson(), quantity,
            menu.price + options.extraPrice, "2026-12-18T01:00:00Z")

    @Test fun verifiedDrinkJsonRoundTrips() {
        val options = MenuOptions(DrinkTemperature.ICE, DrinkSize.LARGE, extraShot = true)
        assertEquals(options, decodeServerCartOptions(coffee, example))
        assertEquals(example, options.toCartJson())
        assertEquals(1000, options.extraPrice)
    }

    @Test fun forkIsPreservedAndDoesNotAffectPrice() {
        val options = defaultMenuOptions(bread).copy(fork = true)
        assertEquals(options, decodeServerCartOptions(bread, options.toCartJson()))
        assertEquals(defaultMenuOptions(bread), decodeServerCartOptions(bread, Json.parseToJsonElement("{}")))
        assertEquals(3500, resolveServerCart(listOf(row("a", bread, options)), listOf(bread)).single().lineTotal)
    }

    @Test fun allRowIdsRemainDistinctEvenForConcurrentDuplicates() {
        val options = defaultMenuOptions(coffee)
        val lines = resolveServerCart(listOf(
            row("a", coffee, options),
            row("b", coffee, options),
            row("c", coffee, options.copy(extraShot = true)),
        ), listOf(coffee))
        assertEquals(listOf("a", "b", "c"), lines.map { it.serverId })
        assertEquals(3, lines.map { it.key }.distinct().size)
        assertEquals(lines[0].variantKey, lines[1].variantKey)
        assertNotEquals(lines[0].variantKey, lines[2].variantKey)
    }

    @Test fun missingMenusAndInvalidOptionsRemainRemovableButNotOrderable() {
        val valid = row("a", coffee, defaultMenuOptions(coffee))
        val wrongOptions = valid.copy(id = "b", selectedOptions = Json.parseToJsonElement("""{"size":"UNKNOWN","temperature":"ICE"}"""))
        val wrongQty = valid.copy(id = "c", quantity = 0)
        val missing = valid.copy(id = "d", menuId = "missing")
        val lines = resolveServerCart(listOf(valid, wrongOptions, wrongQty, missing), listOf(coffee))
        assertTrue(lines.first().serverDataValid)
        assertTrue(lines.drop(1).all { !it.serverDataValid })
        assertEquals(listOf("a", "b", "c", "d"), lines.map { it.serverId })
        assertNull(decodeServerCartOptions(coffee, Json.parseToJsonElement("""{"size":"LARGE","temperature":"ICE","extraShot":"true"}""")))
    }

    @Test fun priceAndAvailabilityFollowCurrentCatalog() {
        val saved = row("a", coffee, defaultMenuOptions(coffee), 2)
        val latest = coffee.copy(price = 4500, saleStatus = MenuSaleStatus.SOLD_OUT, isAvailable = false)
        val line = resolveServerCart(listOf(saved), listOf(latest)).single()
        assertEquals("a", line.serverId)
        assertEquals(9000, line.lineTotal)
        assertFalse(line.menu.canSupply(1))
    }
}

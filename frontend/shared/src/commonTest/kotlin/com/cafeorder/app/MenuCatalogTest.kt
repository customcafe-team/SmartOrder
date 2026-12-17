package com.cafeorder.app

import com.cafeorder.app.data.MenuCatalogDto
import com.cafeorder.app.data.MenuDto
import com.cafeorder.app.model.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MenuCatalogTest {
    private val common = MenuCatalogDto("catalog-bread", "bakery", "소금빵", 3500,
        "버터 풍미", "menu_shio_pan", true)
    private fun row(id: String = "menu-hl-saltbread", store: String = "store-hallym",
                    status: String = "AVAILABLE", stock: Int? = 2,
                    catalog: MenuCatalogDto? = common) =
        MenuDto(id, store, common.id, status, stock, catalog)

    @Test fun preservesStoreMenuIdAndUsesCommonFields() {
        val menu = row().toModel()
        assertEquals("menu-hl-saltbread", menu.id)
        assertEquals("catalog-bread", menu.catalogId)
        assertEquals("store-hallym", menu.storeId)
        assertEquals("소금빵", menu.name)
        assertEquals(3500, menu.price)
        assertEquals("bakery", menu.categoryId)
        assertEquals("menu_shio_pan", menu.imageUrl)
        assertTrue(menu.canSupply(2))
        assertFalse(menu.canSupply(3))
        val other = row("menu-cc-saltbread", "store-chuncheon", stock = 6).toModel()
        assertEquals(menu.catalogId, other.catalogId)
        assertTrue(other.canSupply(6))
        assertFalse(menu.id == other.id)
    }

    @Test fun statusAndStockControlVisibilityAndOrdering() {
        val sold = row(status = "SOLD_OUT", stock = 5).toModel()
        assertTrue(sold.visibleInCatalog)
        assertFalse(sold.canSupply(1))
        assertEquals("품절", sold.availabilityLabel)
        val empty = row(stock = 0).toModel()
        assertTrue(empty.visibleInCatalog)
        assertFalse(empty.canSupply(1))
        assertEquals("품절", empty.availabilityLabel)
        val stopped = row(status = "STOPPED").toModel()
        assertFalse(stopped.visibleInCatalog)
        assertFalse(stopped.canSupply(1))
        val inactive = row(catalog = common.copy(isActive = false)).toModel()
        assertFalse(inactive.visibleInCatalog)
        assertFalse(inactive.canSupply(1))
        assertTrue(row(stock = null).toModel().canSupply(1))
        assertFalse(row(stock = -1).toModel().canSupply(1))
        assertFalse(row(status = "UNRECOGNIZED").toModel().canSupply(1))
    }

    @Test fun optionalStockLimitsOnlyRegisteredMenus() {
        val unlimited = row(stock = null).toModel()
        assertTrue(unlimited.canSupply(99))
        assertEquals(null, unlimited.remainingStockLabel)
        val tracked = row(stock = 10).toModel()
        assertTrue(tracked.canSupply(10))
        assertFalse(tracked.canSupply(11))
        assertEquals("남은 수량 10개", tracked.remainingStockLabel)
        for (status in listOf("SOLD_OUT", "STOPPED", "UNRECOGNIZED")) {
            val blocked = row(status = status, stock = null).toModel()
            assertFalse(blocked.canSupply(1))
            assertEquals(null, blocked.remainingStockLabel)
            assertEquals(null, row(status = status, stock = 10).toModel().remainingStockLabel)
        }
        assertEquals(null, row(stock = 0).toModel().remainingStockLabel)
        assertEquals(null, row(stock = -1).toModel().remainingStockLabel)
        assertFalse(row(stock = null, catalog = common.copy(isActive = false)).toModel().canSupply(1))
    }

    @Test fun missingCatalogIsAnErrorRatherThanInventedData() {
        assertFails { row(catalog = null).toModel() }
        assertFails { row(catalog = common.copy(id = "wrong")).toModel() }
    }

    @Test fun savedCartUsesBranchIdAndKeepsUnavailableItemsRemovable() {
        val menu = row().toModel()
        val original = ConfiguredCartItem(menu, defaultMenuOptions(menu).copy(fork = true), 2)
        val updated = row(status = "STOPPED", catalog = common.copy(price = 4000)).toModel()
        val restored = decodeCart(encodeCart(listOf(original)), listOf(updated)).single()
        assertEquals(original.key, restored.key)
        assertEquals(8000, restored.lineTotal)
        assertEquals(true, restored.options.fork)
        assertFalse(restored.menu.canSupply(1))
    }
}

package com.cafeorder.app

import com.cafeorder.app.model.*
import kotlin.test.*

class SeasonalRecommendationsTest {
    private fun menu(id: String, cat: String, store: String = "store-a") =
        MenuItem(id, cat, id, 4500, storeId = store)

    @Test fun recommendationsAreRealSellableRowsInCurrentStoreOnly() {
        val latte = menu("latte", "latte")
        val ade = menu("ade", "ade")
        val pastry = menu("bread", "bakery")
        val candidates = listOf(latte, ade, pastry, menu("coffee", "coffee"),
            menu("other", "latte", "store-b"),
            menu("exclusive", "latte").copy(exclusiveStoreId = "store-b"),
            menu("sold", "ade").copy(saleStatus = MenuSaleStatus.SOLD_OUT),
            menu("empty", "bakery").copy(stockQuantity = 0),
            menu("stopped", "latte").copy(saleStatus = MenuSaleStatus.STOPPED),
            menu("hidden", "latte").copy(catalogActive = false),
            menu("unknown", "latte").copy(saleStatus = MenuSaleStatus.UNKNOWN))
        assertEquals(listOf(latte, ade, pastry), seasonalRecommendations(candidates, "store-a", "seasonal_1"))
        assertEquals(listOf(ade, pastry), seasonalRecommendations(candidates, "store-a", "seasonal_3"))
        assertTrue(seasonalRecommendations(candidates, null, "seasonal_1").isEmpty())
        assertTrue(seasonalRecommendations(candidates, "store-a", "seasonal_2").isEmpty())
        assertTrue(seasonalRecommendations(candidates, "store-c", "seasonal_1").isEmpty())
    }

    @Test fun storeMenuIdentityAndPriceAreNotFabricatedOrMerged() {
        val a = menu("a", "latte").copy(name = "말차 라떼", price = 5200, catalogId = "common-latte")
        val b = a.copy(id = "b", storeId = "store-b", price = 6000)
        val recommendations = seasonalRecommendations(listOf(a, b, a), "store-a", "seasonal_1")
        assertEquals(listOf(a), recommendations)
        assertEquals(5200, recommendations.single().price)
    }
}

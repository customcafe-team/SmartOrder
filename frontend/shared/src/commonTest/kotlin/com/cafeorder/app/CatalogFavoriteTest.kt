package com.cafeorder.app

import com.cafeorder.app.model.MenuItem
import com.cafeorder.app.model.favoriteCatalogKey
import com.cafeorder.app.repository.FavoriteSnapshot
import com.cafeorder.app.repository.FavoriteTarget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.assertFalse

class CatalogFavoriteTest {
    @Test fun sameCatalogAcrossBranchesUsesOneFavoriteKey() {
        val a = MenuItem("menu-a", "coffee", "아메리카노", 4000, storeId = "store-a", catalogId = "catalog-coffee")
        val b = a.copy(id = "menu-b", storeId = "store-b")
        assertEquals(a.favoriteCatalogKey, b.favoriteCatalogKey)
        assertEquals(1, listOf(a, b).distinctBy { it.favoriteCatalogKey }.size)
        assertFalse(a.favoriteCatalogKey == a.copy(catalogId = "different-recipe").favoriteCatalogKey)
        val snapshot = FavoriteSnapshot(setOf(a.favoriteCatalogKey), setOf("store-b"))
        assertTrue(snapshot.contains(FavoriteTarget.MENU, b.favoriteCatalogKey))
        assertFalse(snapshot.contains(FavoriteTarget.MENU, b.id))
        assertTrue(snapshot.contains(FavoriteTarget.STORE, "store-b"))
    }

    @Test fun localDemoWithoutCatalogKeepsExistingMenuId() {
        assertEquals("m1", MenuItem("m1", "coffee", "커피", 4000).favoriteCatalogKey)
    }
}

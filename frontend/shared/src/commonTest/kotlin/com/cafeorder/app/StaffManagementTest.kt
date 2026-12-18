package com.cafeorder.app

import com.cafeorder.app.model.MenuSaleStatus
import com.cafeorder.app.model.MenuItem
import com.cafeorder.app.model.filterStaffMenus
import com.cafeorder.app.model.StaffMenuChange
import com.cafeorder.app.model.staffMenuChange
import com.cafeorder.app.model.nextStaffOrderStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StaffManagementTest {
    @Test fun untrackedMenuHasNullStock() {
        assertEquals(StaffMenuChange(MenuSaleStatus.AVAILABLE, null), staffMenuChange(MenuSaleStatus.AVAILABLE, false, "10"))
    }
    @Test fun trackedMenuHasPositiveStock() {
        assertEquals(StaffMenuChange(MenuSaleStatus.AVAILABLE, 10), staffMenuChange(MenuSaleStatus.AVAILABLE, true, " 10 "))
    }
    @Test fun zeroStockBecomesSoldOut() {
        assertEquals(StaffMenuChange(MenuSaleStatus.SOLD_OUT, 0), staffMenuChange(MenuSaleStatus.AVAILABLE, true, "0"))
    }
    @Test fun clearingStockDoesNotAutomaticallyResumeSales() {
        assertEquals(StaffMenuChange(MenuSaleStatus.SOLD_OUT, null), staffMenuChange(MenuSaleStatus.SOLD_OUT, false, "0"))
    }
    @Test fun stoppedMenuRemainsStopped() {
        assertEquals(StaffMenuChange(MenuSaleStatus.STOPPED, 0), staffMenuChange(MenuSaleStatus.STOPPED, true, "0"))
    }
    @Test fun positiveStockDoesNotAutomaticallyResumeSales() {
        assertEquals(StaffMenuChange(MenuSaleStatus.SOLD_OUT, 8), staffMenuChange(MenuSaleStatus.SOLD_OUT, true, "8"))
    }
    @Test fun rejectsNegativeStock() { assertNull(staffMenuChange(MenuSaleStatus.AVAILABLE, true, "-1")) }
    @Test fun rejectsBlankStock() { assertNull(staffMenuChange(MenuSaleStatus.AVAILABLE, true, "")) }
    @Test fun rejectsFractionalStock() { assertNull(staffMenuChange(MenuSaleStatus.AVAILABLE, true, "1.2")) }
    @Test fun rejectsOverflowStock() { assertNull(staffMenuChange(MenuSaleStatus.AVAILABLE, true, "2147483648")) }
    @Test fun rejectsUnknownStatus() { assertNull(staffMenuChange(MenuSaleStatus.UNKNOWN, false, "")) }
    @Test fun confirmedPaidOrderCanBeReceived() { assertEquals("RECEIVED", nextStaffOrderStatus("CONFIRMED", "PAID")) }
    @Test fun receivedPaidOrderCanBeReady() { assertEquals("READY", nextStaffOrderStatus("RECEIVED", "PAID")) }
    @Test fun readyOrderHasNoFurtherAction() { assertNull(nextStaffOrderStatus("READY", "PAID")) }
    @Test fun unpaidOrderCannotAdvance() { assertNull(nextStaffOrderStatus("CONFIRMED", "PENDING")) }
    @Test fun unknownOrderStatusCannotAdvance() { assertNull(nextStaffOrderStatus("UNKNOWN", "PAID")) }
    @Test fun staffFiltersCombineCategoryAndSaleStatus() {
        val coffee = MenuItem("coffee", "coffee", "커피", 4000)
        val soldOut = MenuItem("sold", "coffee", "품절 커피", 4000, saleStatus = MenuSaleStatus.SOLD_OUT)
        val stopped = MenuItem("stopped", "coffee", "판매 중지 커피", 4000, saleStatus = MenuSaleStatus.STOPPED, stockQuantity = 0)
        val zeroStock = MenuItem("zero", "coffee", "재고 없음", 4000, stockQuantity = 0)
        val bakery = MenuItem("bread", "bakery", "빵", 3500, saleStatus = MenuSaleStatus.SOLD_OUT)
        val menus = listOf(coffee, soldOut, stopped, zeroStock, bakery)
        assertEquals(menus, filterStaffMenus(menus, "all", null))
        assertEquals(listOf(soldOut, zeroStock), filterStaffMenus(menus, "coffee", MenuSaleStatus.SOLD_OUT))
        assertEquals(listOf(stopped), filterStaffMenus(menus, "all", MenuSaleStatus.STOPPED))
        assertEquals(listOf(bakery), filterStaffMenus(menus, "bakery", null))
        assertEquals(listOf(coffee), filterStaffMenus(menus, "coffee", MenuSaleStatus.AVAILABLE))
    }
}

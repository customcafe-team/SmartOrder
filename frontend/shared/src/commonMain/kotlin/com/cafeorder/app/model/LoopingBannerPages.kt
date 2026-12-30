package com.cafeorder.app.model

/** The visible carousel has a small fixed set of banners, repeated over a finite
 * virtual range. Recenter on an identical banner only near the range boundaries.
 */
internal class LoopingBannerPages(private val bannerCount: Int) {
    init { require(bannerCount > 0) }

    val pageCount: Int = bannerCount * 1001
    val initialPage: Int = bannerCount * 500

    fun bannerIndex(page: Int): Int = page % bannerCount

    fun recenterTarget(page: Int): Int? =
        if (page < bannerCount || page >= pageCount - bannerCount)
            initialPage + bannerIndex(page)
        else null
}

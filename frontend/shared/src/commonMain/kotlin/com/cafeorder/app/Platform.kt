package com.cafeorder.app

interface Platform {
    val name: String
    val supportsEdgeSwipeBack: Boolean get() = false
}

expect fun getPlatform(): Platform

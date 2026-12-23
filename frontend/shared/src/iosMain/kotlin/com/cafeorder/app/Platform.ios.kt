package com.cafeorder.app

import platform.UIKit.UIDevice

class IOSPlatform: Platform {
    override val supportsEdgeSwipeBack: Boolean = true
    override val name: String = UIDevice.currentDevice.systemName() + " " + UIDevice.currentDevice.systemVersion
}

actual fun getPlatform(): Platform = IOSPlatform()

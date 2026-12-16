package com.cafeorder.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import org.jetbrains.compose.resources.painterResource
import com.cafeorder.app.shared.generated.resources.*

/** Shared, bundled brand assets; no network or platform-specific image loader. */
enum class HaruAsset {
    INTERIOR, CART_EMPTY, PROFILE, LOGO, GROUP, STOREFRONT, SEASONAL, COFFEE_CAKE
}

@Composable
fun HaruImage(
    asset: HaruAsset,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    contentScale: ContentScale = ContentScale.Crop,
    alignment: Alignment = Alignment.Center,
) {
    val resource = when (asset) {
        HaruAsset.INTERIOR -> Res.drawable.haru_interior
        HaruAsset.CART_EMPTY -> Res.drawable.haru_cart_empty
        HaruAsset.PROFILE -> Res.drawable.haru_profile
        HaruAsset.LOGO -> Res.drawable.haru_logo
        HaruAsset.GROUP -> Res.drawable.haru_group
        HaruAsset.STOREFRONT -> Res.drawable.haru_storefront
        HaruAsset.SEASONAL -> Res.drawable.haru_seasonal
        HaruAsset.COFFEE_CAKE -> Res.drawable.haru_coffee_cake
    }
    Image(
        painter = painterResource(resource),
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = contentScale,
        alignment = alignment,
    )
}

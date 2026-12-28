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
    INTERIOR, CART_EMPTY, PROFILE, LOGO, GROUP, STOREFRONT,
    SEASONAL_1, SEASONAL_2, SEASONAL_3, SEASONAL_1_DETAIL, SEASONAL_2_DETAIL, SEASONAL_3_DETAIL, COFFEE_CAKE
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
        HaruAsset.LOGO -> Res.drawable.siso_splash_logo
        HaruAsset.GROUP -> Res.drawable.haru_group
        HaruAsset.STOREFRONT -> Res.drawable.haru_storefront
        HaruAsset.SEASONAL_1 -> Res.drawable.haru_seasonal1
        HaruAsset.SEASONAL_2 -> Res.drawable.haru_seasonal2
        HaruAsset.SEASONAL_3 -> Res.drawable.haru_seasonal3
        HaruAsset.SEASONAL_1_DETAIL -> Res.drawable.haru_seasonal1_detail
        HaruAsset.SEASONAL_2_DETAIL -> Res.drawable.haru_seasonal2_detail
        HaruAsset.SEASONAL_3_DETAIL -> Res.drawable.haru_seasonal3_detail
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


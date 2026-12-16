package com.cafeorder.app.model

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.cafeorder.app.shared.generated.resources.Res
import com.cafeorder.app.shared.generated.resources.menu_campus_americano
import com.cafeorder.app.shared.generated.resources.menu_classic_americano
import com.cafeorder.app.shared.generated.resources.menu_condensed_milk_latte
import com.cafeorder.app.shared.generated.resources.menu_grapefruit_honey_ade
import com.cafeorder.app.shared.generated.resources.menu_green_grape_ade
import com.cafeorder.app.shared.generated.resources.menu_matcha_cream_latte
import com.cafeorder.app.shared.generated.resources.menu_plain_croissant_berry
import com.cafeorder.app.shared.generated.resources.menu_shio_pan
import com.cafeorder.app.shared.generated.resources.menu_signature_americano
import com.cafeorder.app.shared.generated.resources.menu_smoky_coldbrew
import com.cafeorder.app.shared.generated.resources.menu_vanilla_bean_latte
import org.jetbrains.compose.resources.DrawableResource

@Composable
fun rememberMenuDrawable(imageUrl: String?): DrawableResource? {
    return remember(imageUrl) {
        when (imageUrl?.trim()) {
            "menu_campus_americano" -> Res.drawable.menu_campus_americano
            "menu_classic_americano" -> Res.drawable.menu_classic_americano
            "menu_condensed_milk_latte" -> Res.drawable.menu_condensed_milk_latte
            "menu_grapefruit_honey_ade" -> Res.drawable.menu_grapefruit_honey_ade
            "menu_green_grape_ade" -> Res.drawable.menu_green_grape_ade
            "menu_matcha_cream_latte" -> Res.drawable.menu_matcha_cream_latte
            "menu_plain_croissant_berry" -> Res.drawable.menu_plain_croissant_berry
            "menu_shio_pan" -> Res.drawable.menu_shio_pan
            "menu_signature_americano" -> Res.drawable.menu_signature_americano
            "menu_smoky_coldbrew" -> Res.drawable.menu_smoky_coldbrew
            "menu_vanilla_bean_latte" -> Res.drawable.menu_vanilla_bean_latte
            else -> null // 기본 아메리카노 대신 null 반환 → Canvas 임시 일러스트로 폴백
        }
    }
}
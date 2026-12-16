package com.cafeorder.app.data

import com.cafeorder.app.model.MenuItem
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

object SupabaseConfig {
    const val SUPABASE_URL = "https://vrnhqepctmbstbkufzdn.supabase.co"
    // Project Settings > API > anon public 키로 교체
    const val SUPABASE_ANON_KEY = "sb_publishable_nTpus3u138JO2XE3EJZcRA_Wp-lZ5PC"
}

@Serializable
data class MenuDto(
    val id: String,
    @SerialName("store_id") val storeId: String? = null,
    @SerialName("category_id") val categoryId: String,
    val name: String,
    val price: Int,
    val description: String? = "",
    @SerialName("image_url") val imageUrl: String? = null,
) {
    fun toModel(): MenuItem = MenuItem(
        id = id,
        categoryId = categoryId,
        name = name,
        price = price,
        description = description.orEmpty(),
        imageUrl = imageUrl,
    )
}

class MenuRepository {
    private val client = HttpClient {
        install(ContentNegotiation) {
            json(Json {
                ignoreUnknownKeys = true
                isLenient = true
            })
        }
    }

    /** 전체 메뉴 조회 (지점별 필터링 시 storeId 전달 가능) */
    suspend fun fetchMenus(storeId: String? = null): List<MenuItem> {
        val rows: List<MenuDto> = client.get("${SupabaseConfig.SUPABASE_URL}/rest/v1/menus") {
            header("apikey", SupabaseConfig.SUPABASE_ANON_KEY)
            header("Authorization", "Bearer ${SupabaseConfig.SUPABASE_ANON_KEY}")
            parameter("select", "*")
            if (!storeId.isNullOrBlank()) {
                parameter("store_id", "eq.$storeId")
            }
        }.body()

        return rows.map { it.toModel() }
    }
}
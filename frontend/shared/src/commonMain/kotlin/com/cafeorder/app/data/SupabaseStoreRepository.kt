package com.cafeorder.app.data

import com.cafeorder.app.model.Branch
import com.cafeorder.app.model.GeoPoint
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class StoreDto(
    val id: String,
    val name: String,
    val address: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    @SerialName("is_open") val isOpen: Boolean,
    @SerialName("image_url") val imageUrl: String? = null,
) {
    fun toModel(): Branch = Branch(
        id = id,
        name = name,
        address = address,
        location = if (latitude != null && longitude != null &&
            latitude in -90.0..90.0 && longitude in -180.0..180.0) GeoPoint(latitude, longitude) else null,
        isOpen = isOpen,
        imageUrl = imageUrl,
    )
}

class SupabaseStoreRepository(private val client: SupabaseClient) {
    suspend fun fetchStores(): List<Branch> = client.from("stores")
        .select(columns = Columns.list("id", "name", "address", "latitude", "longitude", "is_open", "image_url"))
        .decodeList<StoreDto>().map { it.toModel() }.sortedBy { it.id }
}

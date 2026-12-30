package com.cafeorder.app.data.remote

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.functions.Functions
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.realtime.Realtime
import io.github.jan.supabase.storage.Storage

/** Create once per app instance when the real authentication layer is wired. */
fun createCafeSupabaseClient(projectUrl: String, publishableKey: String): SupabaseClient {
    require(projectUrl.startsWith("https://") && projectUrl.isNotBlank()) {
        "A valid HTTPS Supabase project URL is required."
    }
    require(publishableKey.startsWith("sb_publishable_") && publishableKey.length > "sb_publishable_".length) {
        "Use the client publishable key, never a server secret."
    }
    return createSupabaseClient(
        supabaseUrl = projectUrl.trimEnd('/'),
        supabaseKey = publishableKey,
    ) {
        install(Auth) {
            autoLoadFromStorage = true
            autoSaveToStorage = true
            alwaysAutoRefresh = true
        }
        install(Postgrest)
        install(Functions)
        install(Realtime)
        install(Storage)
    }
}

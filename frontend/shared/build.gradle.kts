import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
}


// Only public client configuration is read from the git-ignored local.properties.
val cafeLocalProperties = Properties().apply {
    rootProject.file("local.properties").takeIf { it.isFile }?.reader()?.use { load(it) }
}
val cafeUrl = cafeLocalProperties.getProperty("cafe.supabase.url", "").trim()
val cafeKey = cafeLocalProperties.getProperty("cafe.supabase.publishableKey", "").trim()
require(cafeUrl.isEmpty() || Regex("https://[A-Za-z0-9.-]+(?::[0-9]+)?/?").matches(cafeUrl)) {
    "Invalid cafe.supabase.url in local.properties"
}
require(cafeKey.isEmpty() || Regex("sb_publishable_[A-Za-z0-9_-]+").matches(cafeKey)) {
    "Use only a Supabase publishable key in local.properties"
}
// Opt-in for the development RPC only. Never enable in a distributed production build.
val testOrdersEnabled = cafeLocalProperties.getProperty("cafe.testOrders.enabled", "false").trim() == "true"
// This first integration is sandbox-only, with a public payment-widget client key.
val tossClientKey = cafeLocalProperties.getProperty("cafe.toss.clientKey", "").trim()
require(tossClientKey.isEmpty() || Regex("test_gck_[A-Za-z0-9_-]+").matches(tossClientKey)) {
    "Use only a Toss Payments test widget client key (test_gck_...) in local.properties"
}
val tossPaymentsEnabled = cafeLocalProperties.getProperty("cafe.toss.enabled", "false").trim() == "true"
require(!tossPaymentsEnabled || (!testOrdersEnabled && tossClientKey.isNotEmpty())) {
    "Toss sandbox payments require cafe.testOrders.enabled=false and a matching test widget client key"
}
val cafeConfigDir = layout.buildDirectory.dir("generated/cafeSupabaseConfig")
val generateCafeSupabaseConfig = tasks.register("generateCafeSupabaseConfig") {
    inputs.property("projectUrl", cafeUrl)
    inputs.property("publishableKey", cafeKey)
    inputs.property("testOrdersEnabled", testOrdersEnabled)
    inputs.property("tossClientKey", tossClientKey)
    inputs.property("tossPaymentsEnabled", tossPaymentsEnabled)
    outputs.dir(cafeConfigDir)
    doLast {
        val output = outputs.files.singleFile.resolve("com/cafeorder/app/data/remote/CafeSupabaseConfig.kt")
        output.parentFile.mkdirs()
        output.writeText("""
            package com.cafeorder.app.data.remote
            internal object CafeSupabaseConfig {
                const val projectUrl = "${inputs.properties["projectUrl"]}"
                const val publishableKey = "${inputs.properties["publishableKey"]}"
                const val testOrdersEnabled = ${inputs.properties["testOrdersEnabled"]}
                const val tossClientKey = "${inputs.properties["tossClientKey"]}"
                const val tossPaymentsEnabled = ${inputs.properties["tossPaymentsEnabled"]}
            }
        """.trimIndent() + "\n")
    }
}

kotlin {
    listOf(
        iosArm64(),
        iosSimulatorArm64()
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "Shared"
            isStatic = true
        }
    }
    android {
        namespace = "com.cafeorder.app.shared"
        compileSdk {
            version = release(libs.versions.android.compileSdk.get().toInt()) {
                minorApiLevel = libs.versions.android.compileSdkMinor.get().toInt()
            }
        }
        minSdk = libs.versions.android.minSdk.get().toInt()
        compilerOptions {
            jvmTarget = JvmTarget.JVM_11
        }
        androidResources {
            enable = true
        }
        withHostTest {
            isIncludeAndroidResources = true
        }
        withDeviceTestBuilder {
            sourceSetTreeName = "test"
        }.configure {
            instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        }
    }
    sourceSets {
        commonMain { kotlin.srcDir(generateCafeSupabaseConfig) }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(libs.ktor.client.okhttp)
            implementation(libs.compose.uiToolingPreview)
            implementation(libs.compose.uiTooling)
        }
        commonMain.dependencies {
            implementation(libs.coil.compose)
            implementation(libs.coil.network.ktor3)
            implementation(libs.supabase.auth)
            implementation(libs.supabase.postgrest)
            implementation(libs.supabase.functions)
            implementation(libs.supabase.realtime)
            implementation(libs.supabase.storage)
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.animation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)
            implementation(libs.compose.components.resources)
            implementation(libs.compose.uiToolingPreview)
            implementation(libs.androidx.lifecycle.viewmodelCompose)
            implementation(libs.androidx.lifecycle.runtimeCompose)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
        getByName("androidDeviceTest").dependencies {
            implementation(libs.androidx.testRunner)
        }
    }
}

compose.resources {
    publicResClass = true
    packageOfResClass = "com.cafeorder.app.shared.generated.resources"
    generateResClass = always
}

dependencies {
    androidRuntimeClasspath(libs.compose.uiTooling)
}

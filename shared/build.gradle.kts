import java.util.Properties

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val machineProperties = Properties().apply {
    rootProject.file("local.properties").takeIf { it.isFile }?.inputStream()?.use { load(it) }
}
val pangguiSecret = providers.environmentVariable("PANGGUI_API_SECRET")
    .orElse(machineProperties.getProperty("panggui.apiSecret", "")).get()
val hui798Gateway = providers.environmentVariable("HUI798_API_GATEWAY")
    .orElse(machineProperties.getProperty("hui798.apiGateway", "https://i.ilife798.com/api/v1")).get()
val hui798Salt = providers.environmentVariable("HUI798_SIGN_SALT")
    .orElse(machineProperties.getProperty("hui798.signSalt", "")).get()
val versionProperties = Properties().apply {
    rootProject.file("ci-version.properties").inputStream().use { load(it) }
}
val generatedVersion = Properties().apply {
    providers.environmentVariable("APP_BUILD_VERSION_FILE").orNull?.let { path ->
        rootProject.file(path).takeIf { it.isFile }?.inputStream()?.use { load(it) }
    }
}
val appVersionName = generatedVersion.getProperty("versionName", rootProject.file("version.txt").readText().trim())
val appVersionCode = generatedVersion.getProperty("versionCode", versionProperties.getProperty("localVersionCode")).toInt()
val updateChannel = generatedVersion.getProperty(
    "channel",
    providers.environmentVariable("UPDATE_CHANNEL").orElse("stable").get(),
)
val buildCommit = generatedVersion.getProperty("commit", "local")
val updatePublicKey = rootProject.file("updates/public-key.txt").takeIf { it.isFile }?.readText()?.trim().orEmpty()

fun ktLiteral(value: String): String =
    "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$") + "\""

val generatedConfigDir = layout.buildDirectory.dir("generated/appConfig/commonMain/kotlin")
val generateAppConfig = tasks.register("generateAppConfig") {
    outputs.dir(generatedConfigDir)
    inputs.property("versionName", appVersionName)
    inputs.property("versionCode", appVersionCode)
    inputs.property("updateChannel", updateChannel)
    inputs.property("buildCommit", buildCommit)
    inputs.property("pangguiSecret", pangguiSecret)
    inputs.property("hui798Gateway", hui798Gateway)
    inputs.property("hui798Salt", hui798Salt)
    inputs.property("updatePublicKey", updatePublicKey)
    doLast {
        val file = generatedConfigDir.get().asFile
            .resolve("com/mercury/yktwx/platform/AppConfig.kt")
        file.parentFile.mkdirs()
        file.writeText(
            """
            package com.mercury.yktwx.platform

            object AppConfig {
                const val APPLICATION_ID: String = "com.mercury.yktwx"
                const val VERSION_NAME: String = ${ktLiteral(appVersionName)}
                const val VERSION_CODE: Int = $appVersionCode
                const val UPDATE_CHANNEL: String = ${ktLiteral(updateChannel)}
                const val BUILD_COMMIT: String = ${ktLiteral(buildCommit)}
                const val PANGGUI_API_SECRET: String = ${ktLiteral(pangguiSecret)}
                const val HUI798_API_GATEWAY: String = ${ktLiteral(hui798Gateway)}
                const val HUI798_SIGN_SALT: String = ${ktLiteral(hui798Salt)}
                const val UPDATE_PUBLIC_KEY: String = ${ktLiteral(updatePublicKey)}
            }
            """.trimIndent() + "\n",
        )
    }
}

kotlin {
    targets.configureEach {
        compilations.configureEach {
            compileTaskProvider.configure {
                compilerOptions {
                    freeCompilerArgs.addAll(
                        "-Xexpect-actual-classes",
                        "-opt-in=kotlin.time.ExperimentalTime",
                        "-opt-in=kotlin.uuid.ExperimentalUuidApi",
                        "-opt-in=kotlin.io.encoding.ExperimentalEncodingApi",
                    )
                }
            }
        }
    }
    android {
        namespace = "com.mercury.yktwx.shared"
        compileSdk = 37
        minSdk = 34
    }
    listOf(
        iosArm64(),
        iosSimulatorArm64(),
    ).forEach { target ->
        target.binaries.framework {
            baseName = "CaiXiaoTongShared"
            isStatic = true
        }
    }
    applyDefaultHierarchyTemplate()
    sourceSets {
        commonMain {
            kotlin.srcDir(generateAppConfig)
        }
        commonMain.dependencies {
            implementation(libs.coroutines.core)
            implementation(libs.serialization.json)
            implementation(libs.kotlinx.datetime)
            implementation(libs.ktor.client.core)
            implementation(libs.androidx.datastore.core.okio)
            implementation(libs.okio)
            implementation(libs.kmp.lifecycle.viewmodel.compose)
            implementation(libs.kmp.lifecycle.runtime.compose)
            implementation(libs.cmp.runtime)
            implementation(libs.cmp.foundation)
            implementation(libs.cmp.ui)
            implementation(libs.cmp.components.resources)
            implementation(libs.miuix.ui.kmp)
            implementation(libs.miuix.preference.kmp)
            implementation(libs.miuix.icons.symbol.kmp)
            implementation(libs.miuix.blur.kmp)
            implementation(libs.miuix.nav.kmp)
            implementation(libs.miuix.glass.kmp)
            implementation(libs.miuix.material.kmp)
            implementation(libs.aboutlibraries.core)
        }
        androidMain.dependencies {
            implementation(libs.ktor.client.okhttp)
            implementation(libs.coroutines.android)
            implementation(libs.okhttp)
            implementation(libs.androidx.activity.compose)
            implementation(libs.zxing.core)
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.coroutines.test)
        }
    }
}

compose.resources {
    packageOfResClass = "com.mercury.yktwx.shared.resources"
}

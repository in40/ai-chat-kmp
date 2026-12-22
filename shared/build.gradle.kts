import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.library)
    alias(libs.plugins.compose)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.sqldelight)
}

kotlin {
    androidTarget {
        @OptIn(ExperimentalKotlinGradlePluginApi::class)
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    iosX64()
    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        commonMain.dependencies {
            api(compose.runtime)
            api(compose.foundation)
            api(compose.material3)
            api(libs.compose.material.icons.core)
            implementation(compose.components.resources)
            api(compose.ui)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.cio)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.client.encoding)
            implementation(libs.ktor.serialization.kotlinx.json)
            implementation(libs.sqldelight.runtime)
            implementation(libs.kotlinx.datetime)
        }
        commonTest.dependencies { implementation(kotlin("test")) }
        androidMain.dependencies {
            implementation(libs.androidx.security.crypto)
            implementation(libs.androidx.activity.compose)
            implementation(libs.sqldelight.android.driver)
            implementation(libs.dagger)
            // WorksPad MAM SDK собран поверх okhttp + ktor-client-okhttp (ProxyManagerImpl):
            // боевое приложение их объявляет, без них getInstance падает с NoClassDefFoundError.
            implementation(libs.okhttp)
            implementation(libs.ktor.client.okhttp)
            implementation(libs.datastore)
            implementation(libs.markwon.core)
            implementation(libs.markwon.ext.tables)
            implementation(libs.markwon.ext.tasklist)
            implementation(libs.markwon.ext.strikethrough)
            implementation(libs.markwon.linkify)
            implementation(files("libs/workspad-mam-sdk.aar"))
        }
        iosMain.dependencies {
            implementation(libs.sqldelight.native.driver)
        }
    }
}

android {
    namespace = "com.in40.aichat.kmp.shared"
    compileSdk = libs.versions.compileSdk.get().toInt()
    defaultConfig { minSdk = libs.versions.minSdk.get().toInt() }
    sourceSets["main"].jniLibs.srcDirs("src/androidMain/jniLibs")
    sourceSets["main"].assets.srcDirs("src/androidMain/assets")
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

sqldelight {
    databases {
        create("ChatDatabase") {
            packageName.set("com.in40.aichat.kmp.shared.db")
        }
    }
}

compose.resources {
    packageOfResClass = "com.in40.aichat.kmp.shared.res"
}

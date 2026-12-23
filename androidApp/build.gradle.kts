plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "com.in40.aichat.kmp"
    compileSdk = libs.versions.compileSdk.get().toInt()
    buildFeatures { buildConfig = true }
    // Номер сборки («Сборка: <sha> <дата>» вверху настроек, он же в ссылке ?v=).
    // Сборочная машина — не git, поэтому штамп кладёт в BUILD_STAMP тот, кто тарит исходники.
    // -PbuildStamp=… явным свойством: файл в build-скрипте Gradle входом не считает и не пересобирает.
    val stamp = (project.findProperty("buildStamp")?.toString().orEmpty())
        .ifBlank { rootProject.file("BUILD_STAMP").takeIf { it.exists() }?.readText()?.trim().orEmpty() }
        .ifBlank { "dev" }
    defaultConfig {
        buildConfigField("String", "BUILD_STAMP", "\"$stamp\"")
        // -PcontainerId=true → боевой id (доступ к MAM/WorksPad), иначе демо-id.
        applicationId = if (project.findProperty("containerId") == "true") "com.in40.aichat" else "com.in40.aichat.kmp"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 3
        versionName = "0.3-kmp"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.compose)
}

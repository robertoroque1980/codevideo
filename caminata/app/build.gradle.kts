import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
// Datos del proyecto de Firebase, fuera del repositorio público. Sin el archivo, la app se arma sin registro.
val firebase = Properties().apply {
    rootProject.file("registro/firebase.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
android {
    namespace = "ar.caminata.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "ar.caminata.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 10
        versionName = "0.9.1"
        buildConfigField("String", "PROYECTO", "\"${firebase.getProperty("proyecto", "")}\"")
        buildConfigField("String", "CONTACTO", "\"${firebase.getProperty("contacto", "")}\"")
        buildConfigField("String", "CLAVE", "\"${firebase.getProperty("clave", "")}\"")
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
    testOptions { unitTests { isIncludeAndroidResources = true } }
}
dependencies {
    implementation(project(":nucleo"))
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

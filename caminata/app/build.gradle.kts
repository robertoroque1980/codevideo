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
// La firma con la que se suben las versiones a Google Play tampoco va al repositorio.
val firma = Properties().apply {
    rootProject.file("registro/firma.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
android {
    namespace = "ar.caminata.app"
    compileSdk = 36
    defaultConfig {
        applicationId = "ar.andares.historias" // Definitivo: en Google Play no se puede cambiar.
        minSdk = 26
        targetSdk = 36
        versionCode = 13
        versionName = "0.12"
        buildConfigField("String", "PROYECTO", "\"${firebase.getProperty("proyecto", "")}\"")
        buildConfigField("String", "CONTACTO", "\"${firebase.getProperty("contacto", "")}\"")
        buildConfigField("String", "CLAVE", "\"${firebase.getProperty("clave", "")}\"")
    }
    if (firma.isNotEmpty()) signingConfigs.create("tienda") {
        storeFile = rootProject.file("registro/andares.jks"); storePassword = firma.getProperty("clave")
        keyAlias = "andares"; keyPassword = firma.getProperty("clave")
    }
    buildTypes { release { signingConfig = signingConfigs.findByName("tienda") } }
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

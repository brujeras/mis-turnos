plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}
// Datos del proyecto de Firebase. Sin este archivo la app compila y funciona sin sincronizar.
if (file("google-services.json").exists()) apply(plugin = "com.google.gms.google-services")
android {
    namespace = "app.misturnos"
    compileSdk = 36
    defaultConfig {
        applicationId = "app.misturnos"
        minSdk = 26
        targetSdk = 36
        versionCode = 13
        versionName = "0.12"
    }
    buildTypes {
        release {
            // Firmada con la clave de este PC: las actualizaciones tienen que salir del mismo PC.
            // Sin recortar código hasta poder probarlo en un móvil de verdad.
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    buildFeatures { compose = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.maxParallelForks = 3
            it.maxHeapSize = "3g"
            // PDF reales para las pruebas: fuera del proyecto, solo si se indica la carpeta
            it.systemProperty("pdfs", System.getenv("TURNOS_PDFS") ?: "")
            it.systemProperty("yo", System.getenv("TURNOS_YO") ?: "")
            it.systemProperty("emulator", System.getenv("TURNOS_EMULATOR") ?: "")
            it.systemProperty("shots", System.getenv("TURNOS_SHOTS") ?: "")
            it.systemProperty("live", System.getenv("TURNOS_LIVE") ?: "")
            it.systemProperty("robolectric.graphicsMode", "NATIVE")
            it.testLogging { showStandardStreams = true; exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
        }
    }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.11.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    implementation(platform("com.google.firebase:firebase-bom:34.6.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.10.2")
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")
    implementation("com.google.zxing:core:3.5.3")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16.1")
    testImplementation("androidx.test.ext:junit:1.3.0")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

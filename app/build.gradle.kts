plugins {
 id("com.android.application")
 id("org.jetbrains.kotlin.android")
}
android {
 namespace = "com.myapk.assistant"
 compileSdk = 35
 defaultConfig {
  applicationId = "com.myapk.assistant"
  minSdk = 29
  targetSdk = 35
  versionCode = 3
  versionName = "1.2-phase2-speech"
  ndk { abiFilters += listOf("arm64-v8a") }
  externalNativeBuild { cmake { cppFlags += listOf("-std=c++17") } }
 }
 ndkVersion = "27.2.12479018"
 compileOptions {
  sourceCompatibility = JavaVersion.VERSION_17
  targetCompatibility = JavaVersion.VERSION_17
 }
 externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt"); version = "3.22.1" } }
 kotlinOptions { jvmTarget = "17" }
}
dependencies {
 implementation("androidx.core:core-ktx:1.15.0")
 implementation("androidx.datastore:datastore-preferences:1.1.7")
 implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
 implementation("net.zetetic:sqlcipher-android:4.6.1")
 implementation("androidx.sqlite:sqlite-ktx:2.4.0")
 // Bundled on-device OCR models; no model download or network fallback.
 implementation("com.google.mlkit:text-recognition:16.0.1")
 implementation("com.google.mlkit:text-recognition-devanagari:16.0.1")
 testImplementation("junit:junit:4.13.2")
 testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
}
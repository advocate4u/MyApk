plugins {
 id("com.android.application")
 id("org.jetbrains.kotlin.android")
}
val stableKeystorePath = System.getenv("MYASSIST_KEYSTORE_PATH")
val myAssistVersionCode = (System.getenv("MYASSIST_VERSION_CODE") ?: "8").toInt()
val myAssistVersionName = System.getenv("MYASSIST_VERSION_NAME") ?: "1.7-alarm-fix"

android {
 namespace = "com.myapk.assistant"
 compileSdk = 35
 defaultConfig {
  applicationId = "com.myapk.assistant"
  minSdk = 29
  targetSdk = 35
  versionCode = myAssistVersionCode
  versionName = myAssistVersionName
  ndk { abiFilters += listOf("arm64-v8a") }
  externalNativeBuild { cmake { cppFlags += listOf("-std=c++17") } }
 }
 ndkVersion = "27.2.12479018"
 signingConfigs {
  if (!stableKeystorePath.isNullOrBlank()) {
   create("stableDebug") {
    storeFile = file(stableKeystorePath)
    storePassword = System.getenv("MYASSIST_STORE_PASSWORD")
    keyAlias = System.getenv("MYASSIST_KEY_ALIAS")
    keyPassword = System.getenv("MYASSIST_KEY_PASSWORD")
   }
   create("stableRelease") {
    storeFile = file(stableKeystorePath)
    storePassword = System.getenv("MYASSIST_STORE_PASSWORD")
    keyAlias = System.getenv("MYASSIST_KEY_ALIAS")
    keyPassword = System.getenv("MYASSIST_KEY_PASSWORD")
   }
  }
 }
 buildTypes {
  getByName("debug") {
   if (!stableKeystorePath.isNullOrBlank()) signingConfig = signingConfigs.getByName("stableDebug")
  }
  getByName("release") {
   if (!stableKeystorePath.isNullOrBlank()) signingConfig = signingConfigs.getByName("stableRelease")
   isMinifyEnabled = false
  }
 }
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
 implementation("com.google.mlkit:text-recognition-devanagari:16.0.1")
 testImplementation("junit:junit:4.13.2")
 testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
}

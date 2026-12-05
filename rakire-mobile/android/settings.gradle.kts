pluginManagement {
    val flutterSdkPath = run {
        val properties = java.util.Properties()
        file("local.properties").inputStream().use { properties.load(it) }
        val flutterSdkPath = properties.getProperty("flutter.sdk")
        require(flutterSdkPath != null) { "flutter.sdk not set in local.properties" }
        flutterSdkPath
    }

    includeBuild("$flutterSdkPath/packages/flutter_tools/gradle")

    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    id("dev.flutter.flutter-plugin-loader") version "1.0.0"
    // 8.9.1 au minimum : androidx.core 1.18, tire par flutter_secure_storage, refuse
    // les versions anterieures du plugin Android.
    id("com.android.application") version "8.9.1" apply false
    // 2.3 : RootEncoder (diffusion des directs) apporte la bibliotheque standard Kotlin
    // 2.3, qu'un compilateur 2.1 ne sait pas lire.
    id("org.jetbrains.kotlin.android") version "2.3.21" apply false
}

include(":app")

plugins {
    id("com.android.application")
    id("kotlin-android")
    // The Flutter Gradle Plugin must be applied after the Android and Kotlin Gradle plugins.
    id("dev.flutter.flutter-gradle-plugin")
}

android {
    namespace = "bf.rakire.rakire"
    // Valeurs imposees plutot que celles de Flutter, qui sont en retard sur les plugins :
    // androidx.core 1.18 exige de compiler contre l'API 36, et connectivity_plus,
    // flutter_secure_storage, path_provider et video_player reclament le NDK 27.
    // Compiler contre une API recente ne change ni le comportement a l'execution
    // (targetSdk) ni les appareils compatibles (minSdk).
    compileSdk = 36
    ndkVersion = "27.0.12077973"

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }


    defaultConfig {
        // TODO: Specify your own unique Application ID (https://developer.android.com/studio/build/application-id.html).
        applicationId = "bf.rakire.rakire"
        // You can update the following values to match your application needs.
        // For more information, see: https://flutter.dev/to/review-gradle-config.
        // Android 6.0 (2015) au minimum, au lieu du 5.0 propose par Flutter.
        // Impose par flutter_secure_storage, ou vivent les jetons de session : c'est a
        // partir d'Android 6 que le Keystore materiel est garanti. Les contourner
        // (tools:overrideLibrary) ferait planter l'application a l'execution sur les
        // appareils concernes, et ranger les jetons ailleurs les exposerait.
        // Android 5.x represente aujourd'hui une part residuelle du parc actif.
        minSdk = 23
        targetSdk = flutter.targetSdkVersion
        versionCode = flutter.versionCode
        versionName = flutter.versionName
    }

    buildTypes {
        release {
            // TODO: Add your own signing config for the release build.
            // Signing with the debug keys for now, so `flutter run --release` works.
            signingConfig = signingConfigs.getByName("debug")
        }
    }
}

// Kotlin 2.3 : l'ancien bloc kotlinOptions n'est plus accepte.
kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
    }
}

flutter {
    source = "../.."
}

dependencies {
    // Diffusion des directs depuis la camera : RootEncoder (Apache 2.0), Kotlin pur, donc
    // sans bibliotheque native a aligner sur les pages de 16 Ko qu'exige Google Play.
    // Remplace apivideo_live_stream, dont les .so etaient alignes sur 4 Ko.
    implementation("com.github.pedroSG94.RootEncoder:library:2.8.1")
}

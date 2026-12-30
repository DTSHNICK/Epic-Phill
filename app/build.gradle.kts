plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val runNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 0

android {
    namespace = "ua.epicmoment"
    compileSdk = 35

    defaultConfig {
        applicationId = "ua.epicmoment"
        minSdk = 26
        targetSdk = 35
        versionCode = 1 + runNumber
        versionName = "1.0.$runNumber"
    }

    // browser: без доступу до сповіщень, інакше Play Protect не дає ставити APK з браузера.
    // youtube: ще й керує YouTube Music, тому ставиться через adb.
    flavorDimensions += "source"
    productFlavors {
        create("browser") { dimension = "source" }
        create("youtube") { dimension = "source" }
    }

    signingConfigs {
        // Цей ключ відкритий для всіх, див. розділ «Підпис» у README.
        // Він потрібен, щоб нові збірки ставилися поверх старих.
        create("open") {
            storeFile = rootProject.file("signing/public.jks")
            storePassword = "epicmoment"
            keyAlias = "epic"
            keyPassword = "epicmoment"
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("open")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}

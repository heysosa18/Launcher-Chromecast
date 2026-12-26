import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "dev.heyner.tvhome"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "dev.heyner.tvhome"
        minSdk = 26
        targetSdk = 34
        versionCode = 6
        versionName = "1.4.0"
        ndk {
            abiFilters += "armeabi-v7a"
        }
    }

    // P10: firma propia de release. El keystore y sus contraseñas viven FUERA del repositorio,
    // en ~/.android/tvhome-release.properties (lo crea scripts/new-keystore.ps1).
    // Si el archivo no existe, la release se firma con la clave debug y Gradle lo avisa.
    val releaseProps = File(System.getProperty("user.home"), ".android/tvhome-release.properties")
    signingConfigs {
        if (releaseProps.exists()) {
            val p = Properties().apply { releaseProps.inputStream().use { load(it) } }
            create("release") {
                storeFile = File(p.getProperty("storeFile"))
                storePassword = p.getProperty("storePassword")
                keyAlias = p.getProperty("keyAlias")
                keyPassword = p.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        // Release con R8 (minify + shrinkResources) desde P9; firma propia desde P10.
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: run {
                logger.warn("AVISO: no existe ${releaseProps.path}; la release se firma con la clave debug.")
                signingConfigs.getByName("debug")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    // Banners propios por app (banner_override_<paquete con _>.png). Viven en app/src/local/,
    // ignorado por git: suelen llevar logos de terceros y el repo es público.
    sourceSets["main"].res.srcDir("src/local/res")
}

// Deja la release en dist/tvhome-<versión>.apk, de donde la toma scripts/install.ps1.
tasks.register<Copy>("copyReleaseApk") {
    val apkName = "tvhome-${android.defaultConfig.versionName}.apk"
    // Sin dependsOn, Gradle 9 falla por usar la salida de otra tarea; además, si el build falla no se copia nada.
    dependsOn("packageRelease")
    from(layout.buildDirectory.file("outputs/apk/release/app-release.apk"))
    into(rootProject.layout.projectDirectory.dir("dist"))
    rename { apkName }
}
tasks.matching { it.name == "assembleRelease" }.configureEach { finalizedBy("copyReleaseApk") }

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.tv.material)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.androidx.datastore.preferences)

    testImplementation(libs.junit)
    // org.json viene en Android, pero en los tests de JVM es un stub vacío.
    testImplementation(libs.json)
    testImplementation(libs.kotlinx.coroutines.test)
}

import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Your release key. keystore.properties sits next to settings.gradle.kts and is never
// committed. Without it, release builds fall back to the shared debug key.
val keystoreFile = rootProject.file("keystore.properties")
val keystore = Properties().apply { if (keystoreFile.exists()) keystoreFile.inputStream().use { load(it) } }

// Machine settings in local.properties (never committed). See docs/GOOGLE-SIGN-IN.md.
//   mealbook.googleWebClientId=xxxx.apps.googleusercontent.com
//   mealbook.serverUrl=http://192.168.0.10:3002
//   mealbook.allowHttp=true      (plain http to a laptop; false once the server is on https)
val localFile = rootProject.file("local.properties")
val local = Properties().apply { if (localFile.exists()) localFile.inputStream().use { load(it) } }

android {
    namespace = "app.mealbook"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "app.mealbook"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "0.2.0"
        resValue("string", "google_web_client_id", local.getProperty("mealbook.googleWebClientId", ""))
        resValue("string", "default_server_url", local.getProperty("mealbook.serverUrl", "http://10.0.2.2:3002"))
        manifestPlaceholders["allowHttp"] = local.getProperty("mealbook.allowHttp", "true")
    }

    signingConfigs {
        // The standard Android debug key, committed so that every build of the debug APK
        // (yours and Claude's) has the same SHA-1 for the Google sign-in client.
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        if (keystoreFile.exists()) {
            create("release") {
                storeFile = rootProject.file(keystore.getProperty("storeFile"))
                storePassword = keystore.getProperty("storePassword")
                keyAlias = keystore.getProperty("keyAlias")
                keyPassword = keystore.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    androidResources {
        // Only our two languages: drops the libraries' translations we never show.
        localeFilters += listOf("en", "bn")
    }

    buildFeatures {
        compose = true
        buildConfig = false
        resValues = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all { test ->
            // The server's recorded answers, so MealDbTest can load real sync pages.
            val examples = rootProject.file("../shared/api/examples")
            test.systemProperty("apiExamples", examples.absolutePath)
            test.inputs.dir(examples)
            // TwoPhonesE2eTest runs only when a server is given:
            //   MEALBOOK_SERVER=http://127.0.0.1:3000 ./gradlew :app:testDebugUnitTest
            System.getenv("MEALBOOK_SERVER")?.let { test.systemProperty("mealbook.server", it) }
        }
    }

    packaging {
        resources.excludes += setOf(
            "META-INF/*.version",
            "META-INF/**/LICENSE*",
            "kotlin/**",
            "DebugProbesKt.bin",
        )
    }
}

dependencies {
    implementation(project(":core"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.googleid)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
}

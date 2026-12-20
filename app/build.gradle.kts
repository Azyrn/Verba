import com.android.build.api.variant.FilterConfiguration.FilterType.ABI
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use(::load)
}

android {
    namespace = "com.skeler.verba"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.skeler.verba"
        minSdk = 24
        targetSdk = 36
        versionCode = 5
        versionName = "1.4.0"

        // The translation Worker (worker/) holds the DeepSeek key; the app only
        // knows where it is and the token that lets it in.
        buildConfigField(
            "String",
            "VERBA_API_URL",
            "\"${localProperties.getProperty("verba.apiUrl").orEmpty()}\"",
        )
        buildConfigField(
            "String",
            "VERBA_APP_TOKEN",
            "\"${localProperties.getProperty("verba.appToken").orEmpty()}\"",
        )

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        val storePath = localProperties.getProperty("signing.storeFile")
        if (storePath != null) {
            create("release") {
                storeFile = file(storePath)
                storePassword = localProperties.getProperty("signing.storePassword")
                keyAlias = localProperties.getProperty("signing.keyAlias")
                keyPassword = localProperties.getProperty("signing.keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.findByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    splits {
        abi {
            // -Pverba.abi=arm64-v8a builds just that one APK: quicker and
            // lighter when all you want is to install on a phone.
            val onlyAbi = providers.gradleProperty("verba.abi").orNull
            isEnable = true
            reset()
            if (onlyAbi != null) include(onlyAbi) else include("arm64-v8a", "armeabi-v7a")
            isUniversalApk = onlyAbi == null
        }
    }
}

// Distinct versionCode per ABI split so Play Store multi-apk upload works.
// Universal apk keeps base versionCode; each split gets an offset.
androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        val abiCodes = mapOf("armeabi-v7a" to 1, "arm64-v8a" to 2)
        variant.outputs.forEach { output ->
            val abi = output.filters.find { it.filterType == ABI }?.identifier
            val base = output.versionCode.get() ?: 0
            abiCodes[abi]?.let { offset ->
                output.versionCode.set(base * 10 + offset)
            }
        }
    }
}

// Hilt 2.61's Java processor still resolves a metadata reader for Kotlin 2.3.
configurations.matching { it.name.startsWith("hiltAnnotationProcessor") }.configureEach {
    resolutionStrategy.force("org.jetbrains.kotlin:kotlin-metadata-jvm:${libs.versions.kotlin.get()}")
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.animation)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.retrofit)
    implementation(libs.retrofit.converter.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.mlkit.translate)
    implementation(libs.mlkit.language.id)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}

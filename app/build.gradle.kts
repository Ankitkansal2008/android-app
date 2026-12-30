import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.roborazzi)
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

fun escapeBuildConfigString(value: String): String =
    "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

val geminiApiKey: String = (
    localProps.getProperty("GEMINI_API_KEY")
        ?: System.getenv("GEMINI_API_KEY")
        ?: ""
).trim()

val geminiModel: String = (
    localProps.getProperty("GEMINI_MODEL")
        ?: System.getenv("GEMINI_MODEL")
        ?: "gemini-3.5-flash-lite"
).trim().ifEmpty { "gemini-3.5-flash-lite" }

val aiProxyUrl: String = (
    localProps.getProperty("AI_PROXY_URL")
        ?: System.getenv("AI_PROXY_URL")
        ?: ""
).trim()

val aiProxyToken: String = (
    localProps.getProperty("AI_PROXY_TOKEN")
        ?: System.getenv("AI_PROXY_TOKEN")
        ?: ""
).trim()

val supabaseUrl: String = (
    localProps.getProperty("SUPABASE_URL")
        ?: System.getenv("SUPABASE_URL")
        ?: ""
).trim()

val supabaseAnonKey: String = (
    localProps.getProperty("SUPABASE_ANON_KEY")
        ?: System.getenv("SUPABASE_ANON_KEY")
        ?: ""
).trim()

android {
    namespace = "com.studysetu.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.studysetu.app"
        minSdk = 24
        targetSdk = 36
        versionCode = 22
        versionName = "19.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "GEMINI_API_KEY", escapeBuildConfigString(geminiApiKey))
        buildConfigField("String", "GEMINI_MODEL", escapeBuildConfigString(geminiModel))
        buildConfigField("String", "AI_PROXY_URL", escapeBuildConfigString(aiProxyUrl))
        buildConfigField("String", "AI_PROXY_TOKEN", escapeBuildConfigString(aiProxyToken))
        buildConfigField("String", "SUPABASE_URL", escapeBuildConfigString(supabaseUrl))
        buildConfigField("String", "SUPABASE_ANON_KEY", escapeBuildConfigString(supabaseAnonKey))
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.systemProperty(
                    "robolectric.dependency.repo.url",
                    "https://maven-central.storage-download.googleapis.com/maven2/"
                )
                it.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
                // Compose UI tests require debugImplementation(ui-test-manifest) for ComponentActivity.
                if (it.name == "testReleaseUnitTest") {
                    it.exclude("com/studysetu/app/ui/**")
                }
            }
        }
    }

    sourceSets {
        getByName("test").assets.srcDir("$projectDir/schemas")
    }
}

roborazzi {
    outputDir.set(rootProject.layout.projectDirectory.dir("screenshots"))
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)

    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.mlkit.text.recognition)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.junit)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.ui.test.junit4)

    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)

    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}

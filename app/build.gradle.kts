import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

val local = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

android {
    namespace = "app.brickcraft.companion"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.brickcraft.companion"
        minSdk = 26
        targetSdk = 35
        versionCode = 12
        versionName = "0.7.1"
        // Phones only: the library for the image model is big, and comes once for every kind of processor.
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
        buildConfigField("String", "REBRICKABLE_KEY", "\"${local.getProperty("REBRICKABLE_KEY", "")}\"")
    }

    // What is published. A debug build runs several times slower on a phone. Same key as the debug builds up to 0.6.0, so that it installs over them.
    buildTypes { release { signingConfig = signingConfigs.getByName("debug") } }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
    androidResources { noCompress += "onnx" }
    packaging { jniLibs { useLegacyPackaging = true } } // a smaller download
    testOptions { unitTests.isIncludeAndroidResources = true; unitTests.isReturnDefaultValues = true }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.camera:camera-camera2:1.4.1")
    implementation("androidx.camera:camera-lifecycle:1.4.1")
    implementation("androidx.camera:camera-view:1.4.1")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")
    implementation("io.coil-kt:coil-compose:2.7.0")
    // Runs the small image model that recognises bundle parts. The PC version is for the tests.
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.32.0")
    testImplementation("com.microsoft.onnxruntime:onnxruntime:1.32.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
    // Compose UI tests under Robolectric; the manifest adds the empty activity they host the screen in.
    testImplementation(platform("androidx.compose:compose-bom:2024.12.01"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.test.espresso:espresso-core:3.5.1")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

// One JVM per test class. Robolectric + Compose leave state behind between classes: after a Collection screen
// test, a palette list in the next class stopped laying out rows that arrived later. The suite takes about a minute.
tasks.withType<Test>().configureEach {
    forkEvery = 1
    // The tests that make training pictures and the app's ready-made data run only when these are set (training/README.md).
    listOf("BRICK", "DRAW_TO", "LEARN_TO", "PHOTOS", "RECOG").forEach { inputs.property(it, System.getenv(it) ?: "") }
}

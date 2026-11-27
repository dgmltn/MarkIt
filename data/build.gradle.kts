plugins { alias(libs.plugins.android.library) }

val markitMinSdk = providers.gradleProperty("markit.minSdk").get().toInt()
val markitCompileSdk = providers.gradleProperty("markit.compileSdk").get().toInt()

kotlin { jvmToolchain(providers.gradleProperty("markit.jdk").get().toInt()) }

android {
    namespace = "com.dgmltn.markit.data"
    compileSdk = markitCompileSdk

    defaultConfig {
        minSdk = markitMinSdk
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Helpers both the JVM and the instrumented tests use.
    sourceSets {
        getByName("test").kotlin.srcDir("src/sharedTest/kotlin")
        getByName("androidTest").kotlin.srcDir("src/sharedTest/kotlin")
    }
}

dependencies {
    implementation(project(":domain"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.exifinterface)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.coroutines.core)
    implementation(libs.serialization.json)
    implementation(libs.kermit)
    implementation(libs.koin.android)

    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.coroutines.test)

    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.kotlin.test)
    androidTestImplementation(libs.kotlin.test.junit)
    androidTestImplementation(libs.coroutines.test)
}

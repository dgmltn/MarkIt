import com.android.build.api.artifact.SingleArtifact
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val markitMinSdk = providers.gradleProperty("markit.minSdk").get().toInt()
val markitTargetSdk = providers.gradleProperty("markit.targetSdk").get().toInt()
val markitCompileSdk = providers.gradleProperty("markit.compileSdk").get().toInt()

kotlin { jvmToolchain(providers.gradleProperty("markit.jdk").get().toInt()) }

android {
    namespace = "com.dgmltn.markit.app"
    compileSdk = markitCompileSdk

    defaultConfig {
        applicationId = "com.dgmltn.markit"
        minSdk = markitMinSdk
        targetSdk = markitTargetSdk
        versionCode = providers.gradleProperty("markit.versionCode").get().toInt()
        versionName = providers.gradleProperty("markit.versionName").get()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures { compose = true }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    // Release signing comes from the environment, which only the release workflow sets. Without
    // it, release builds come out unsigned.
    val keystore = providers.environmentVariable("ANDROID_KEYSTORE_FILE").orNull
    if (keystore != null) {
        signingConfigs {
            create("release") {
                storeFile = file(keystore)
                storePassword = providers.environmentVariable("ANDROID_KEYSTORE_PASSWORD").get()
                keyAlias = providers.environmentVariable("ANDROID_KEY_ALIAS").get()
                keyPassword = providers.environmentVariable("ANDROID_KEY_PASSWORD").get()
            }
        }
        buildTypes { getByName("release") { signingConfig = signingConfigs.getByName("release") } }
    }
}

/**
 * Fails when the merged manifest's `uses-permission` set differs from [allowed]. Each entry is the
 * permission name, followed by ` maxSdkVersion=N` when the manifest caps it.
 */
abstract class VerifyManifestPermissions : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val manifest: RegularFileProperty

    @get:Input abstract val allowed: SetProperty<String>

    @get:OutputFile abstract val report: RegularFileProperty

    @TaskAction
    fun verify() {
        val androidNs = "http://schemas.android.com/apk/res/android"
        val factory = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
        val document = factory.newDocumentBuilder().parse(manifest.get().asFile)
        val found =
            listOf("uses-permission", "uses-permission-sdk-23")
                .flatMap { tag ->
                    val nodes = document.getElementsByTagName(tag)
                    (0 until nodes.length).map { nodes.item(it) as Element }
                }
                .map { element ->
                    val name = element.getAttributeNS(androidNs, "name")
                    val maxSdk = element.getAttributeNS(androidNs, "maxSdkVersion")
                    if (maxSdk.isEmpty()) name else "$name maxSdkVersion=$maxSdk"
                }
                .toSortedSet()
        val expected = allowed.get().toSortedSet()
        if (found != expected) {
            throw GradleException(
                "Merged manifest permissions differ from the allow-list.\n" +
                    "Not allowed: ${found - expected}\nMissing: ${expected - found}",
            )
        }
        report.get().asFile.writeText(found.joinToString("\n"))
    }
}

androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        val name = variant.name.replaceFirstChar { it.uppercase() }
        val task =
            tasks.register<VerifyManifestPermissions>("verify${name}ManifestPermissions") {
                manifest.set(variant.artifacts.get(SingleArtifact.MERGED_MANIFEST))
                allowed.add("android.permission.WRITE_EXTERNAL_STORAGE maxSdkVersion=28")
                allowed.add(
                    variant.applicationId.map { "$it.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION" },
                )
                report.set(layout.buildDirectory.file("reports/manifest-permissions/$name.txt"))
            }
        tasks.named("check") { dependsOn(task) }
    }
}

dependencies {
    implementation(project(":domain"))
    implementation(project(":data"))

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.photopicker.compose)

    implementation(libs.koin.core)
    implementation(libs.koin.android)
    implementation(libs.koin.compose)
    implementation(libs.koin.compose.viewmodel)
    implementation(libs.collections.immutable)
    implementation(libs.coroutines.core)
    implementation(libs.kermit)

    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.kotlin.test.junit)
    testImplementation(libs.coroutines.test)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.runner)
    // Compose's test rule pulls an Espresso too old for the newest platform's input APIs.
    androidTestImplementation(libs.androidx.test.espresso)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.kotlin.test)
    androidTestImplementation(libs.kotlin.test.junit)
}

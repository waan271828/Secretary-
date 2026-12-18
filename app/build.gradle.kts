import java.net.URI
import java.security.MessageDigest

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.secretary.planner"
    compileSdk = 35
    defaultConfig { applicationId = "com.secretary.planner"; minSdk = 26; targetSdk = 35; versionCode = 72; versionName = "0.34.0" }
    // CI uses one persistent signing certificate so installed APKs can be updated.
    defaultConfig.testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    val persistentKey = System.getenv("SECRETARY_KEYSTORE_PATH")
    if (!persistentKey.isNullOrBlank()) {
        val password = requireNotNull(System.getenv("SECRETARY_KEYSTORE_PASSWORD"))
        signingConfigs.getByName("debug") {
            storeFile = file(persistentKey)
            storeType = "PKCS12"
            storePassword = password
            keyAlias = "secretary"
            keyPassword = password
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            if (!persistentKey.isNullOrBlank()) signingConfig = signingConfigs.getByName("debug")
        }
    }
    testOptions { unitTests.isIncludeAndroidResources = true }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("androidx.room:room-runtime:2.6.1")
    annotationProcessor("androidx.room:room-compiler:2.6.1")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    testImplementation("junit:junit:4.13.2")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    androidTestImplementation(platform("androidx.compose:compose-bom:2024.12.01"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("org.json:json:20240303")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
    implementation("androidx.compose.material3:material3")
}

// Robolectric fetches its Android runtime outside Gradle's repository configuration.
tasks.withType<Test>().configureEach {
    val central = if (System.getenv("GITHUB_ACTIONS") == "true")
        "https://maven-central.storage-download.googleapis.com/maven2" else "https://repo.maven.apache.org/maven2"
    systemProperty("robolectric.dependency.repo.url", central)
    maxHeapSize = "1024m"
}

// Fetch an unmodified MiSans variable font as a build input. Verify the exact
// upstream git blob before packaging. The application performs no font downloads.
val miSansResources = layout.buildDirectory.dir("generated/miSans/res")
val miSansBlob = "07a1ea59cebcd6469b129e59e2b6b7ec06ddde4c"
val prepareMiSans by tasks.registering {
    val output = miSansResources.map { it.file("font/misans_variable.ttf") }
    inputs.property("gitBlob",miSansBlob)
    outputs.file(output)
    doLast {
        val url = URI("https://raw.githubusercontent.com/dsrkafuu/misans/419cea1040b9f19c0c334782d0995334b268d4b5/raw/Normal/MiSansVF.ttf")
        val bytes = url.toURL().openConnection().apply {
            connectTimeout = 20000
            readTimeout = 60000
        }.getInputStream().use { it.readBytes() }
        val digest = MessageDigest.getInstance("SHA-1")
        digest.update("blob ${bytes.size}\u0000".toByteArray())
        check(digest.digest(bytes).joinToString("") { "%02x".format(it) } == miSansBlob) {
            "Unexpected MiSans font content"
        }
        val target = output.get().asFile
        target.parentFile.mkdirs()
        target.writeBytes(bytes)
    }
}
android.sourceSets.getByName("main").res.srcDir(miSansResources)
tasks.named("preBuild").configure { dependsOn(prepareMiSans) }

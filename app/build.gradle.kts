import java.net.URL
import java.security.MessageDigest

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.eyecontrol.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.eyecontrol.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 17
        versionName = "0.13.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    testOptions { unitTests.isReturnDefaultValues = true }
}
dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.lifecycle:lifecycle-service:2.8.7")
    implementation("androidx.camera:camera-core:1.4.1")
    implementation("androidx.camera:camera-camera2:1.4.1")
    implementation("androidx.camera:camera-lifecycle:1.4.1")
    implementation("androidx.camera:camera-view:1.4.1")
    implementation("com.google.mediapipe:tasks-vision:0.10.20")
    testImplementation("junit:junit:4.13.2")
}
val modelFile = layout.projectDirectory.file("src/main/assets/face_landmarker.task")
tasks.register("downloadFaceLandmarker") {
    outputs.file(modelFile)
    outputs.upToDateWhen { false }
    doLast {
        val output = modelFile.asFile
        val expected = "64184e229b263107bc2b804c6625db1341ff2bb731874b0bcc2fe6544e0bc9ff"
        fun sha256(): String = MessageDigest.getInstance("SHA-256")
            .digest(output.readBytes()).joinToString("") { "%02x".format(it) }
        if (!output.exists() || sha256() != expected) {
            output.delete()
            output.parentFile.mkdirs()
            val url = URL("https://storage.googleapis.com/mediapipe-models/face_landmarker/face_landmarker/float16/1/face_landmarker.task")
            url.openStream().use { input -> output.outputStream().use { input.copyTo(it) } }
        }
        check(sha256() == expected) { "MediaPipe model SHA-256 doğrulaması başarısız." }
    }
}
tasks.named("preBuild").configure { dependsOn("downloadFaceLandmarker") }

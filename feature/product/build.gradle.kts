plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.example.ecom.feature.product"
    compileSdk = 37

    defaultConfig {
        minSdk = 24
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(project(":core:data"))
    implementation(project(":core:api"))
    implementation(project(":core:ui"))
    implementation(project(":core:navigation"))
    implementation(libs.constraintlayout)
    // Camera cho tìm kiếm bằng ảnh
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)
}

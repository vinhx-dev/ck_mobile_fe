plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.example.ecom.feature.admin"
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
    implementation(libs.appcompat)
    implementation(libs.material)
    implementation(project(":core:data"))
    implementation(project(":core:api"))
    implementation(project(":core:ui"))
    implementation(project(":core:navigation"))
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
    implementation(libs.constraintlayout)
    implementation(libs.navigation.fragment)
    implementation(libs.lifecycle.viewmodel)
}

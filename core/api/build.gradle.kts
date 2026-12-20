import java.util.Properties
import java.net.URI

plugins {
    alias(libs.plugins.android.library)
}

val localProperties = Properties().apply {
    val localPropertiesFile = rootProject.file("local.properties")
    if (localPropertiesFile.exists()) {
        localPropertiesFile.inputStream().use { load(it) }
    }
}
// ===== App gọi DUY NHẤT 1 địa chỉ: gateway (nginx trong be/docker-compose.yml) =====
// Gateway tự chia đường:  /api/ -> backend   /search/ -> tìm ảnh   /tryon/ -> thử đồ
// Mặc định: emulator gọi gateway trên máy tính (http://10.0.2.2:8000/).
// Dùng ngrok: thêm vào local.properties rồi build lại:
//   server.url=https://abc-xyz.ngrok-free.app/
fun setting(name: String): String? = providers.gradleProperty(name).orNull
    ?.trim()?.takeIf { it.isNotEmpty() }
    ?: localProperties.getProperty(name)?.trim()?.takeIf { it.isNotEmpty() }

val serverUrl: String = (setting("server.url") ?: "http://10.0.2.2:8000/").trimEnd('/') + "/"
// Chạy không có gateway (dev, không Docker): đặt riêng từng service trong local.properties
//   api.url=http://10.0.2.2:8080/api/   search.url=http://10.0.2.2:8082/   tryon.url=http://10.0.2.2:8081/api/
fun slash(url: String) = url.trimEnd('/') + "/"
val baseUrl: String = setting("api.url")?.let(::slash) ?: (serverUrl + "api/")                 // backend Spring
val imageSearchBaseUrl: String = setting("search.url")?.let(::slash) ?: (serverUrl + "search/") // AI_search_img
val tryOnBaseUrl: String = setting("tryon.url")?.let(::slash) ?: (serverUrl + "tryon/api/")     // AI_create_img

// Fail during the build instead of crashing the first time a service is used.
fun serviceUrlLiteral(value: String): String {
    val uri = URI(value)
    require(uri.scheme in listOf("http", "https") && uri.host != null
        && uri.userInfo == null && uri.query == null && uri.fragment == null
        && (uri.port == -1 || uri.port in 1..65535)) {
        "Service URL must be HTTP(S), without credentials, query or fragment: $value"
    }
    return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
}

android {
    namespace = "com.example.ecom.core.api"
    compileSdk = 37

    defaultConfig {
        minSdk = 24
        buildConfigField("String", "BASE_URL", serviceUrlLiteral(baseUrl))
        buildConfigField("String", "TRY_ON_BASE_URL", serviceUrlLiteral(tryOnBaseUrl))
        buildConfigField("String", "IMAGE_SEARCH_BASE_URL", serviceUrlLiteral(imageSearchBaseUrl))
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    api("com.squareup.retrofit2:retrofit:2.11.0")
    api("com.squareup.retrofit2:converter-gson:2.11.0")
    api("com.squareup.okhttp3:logging-interceptor:4.12.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    // api: lấy token đăng nhập từ bộ nhớ cục bộ (SessionManager)
    api(project(":core:data"))
}

import java.util.Properties

plugins {
    id("mobilespoofing.android.application")
    id("mobilespoofing.android.compose")
    id("mobilespoofing.android.hilt")
}

/**
 * Resolves the AMap key from, in order: -P / gradle.properties, local.properties, the environment.
 *
 * Two things here are deliberate:
 *
 *  - local.properties is read explicitly, because Gradle does NOT load it into project properties.
 *    Only AGP reads that file, and only for sdk.dir/ndk.dir — so a bare findProperty() silently
 *    misses anything a contributor put there, which is exactly the bug this replaced.
 *
 *  - it is read through the Provider API so the configuration cache registers the file as an
 *    input. A plain File read is not tracked: the cached configuration would outlive an edit to
 *    the key and the build would keep injecting the stale value with no warning at all.
 */
val localPropertiesKey: Provider<String> =
    providers.fileContents(rootProject.layout.projectDirectory.file("local.properties"))
        .asText
        .map { text ->
            Properties().apply { load(text.reader()) }.getProperty("AMAP_API_KEY").orEmpty()
        }

val amapKey: String? = listOf(
    providers.gradleProperty("AMAP_API_KEY"),
    localPropertiesKey,
    providers.environmentVariable("AMAP_API_KEY"),
).firstNotNullOfOrNull { it.orNull?.takeIf(String::isNotBlank) }

/**
 * LLM configuration for the AI scene assistant.
 *
 * Resolution order: the repository-root .env file first (KEY=VALUE lines; blank lines and #
 * comments ignored; surrounding single or double quotes removed), then a Gradle property,
 * local.properties, and finally an environment variable of the same name. The .env file is
 * optional: asText.orNull is null when it does not exist instead of failing the build, and
 * providers.fileContents keeps both files tracked as configuration-cache inputs. LLM_BASE_URL and
 * LLM_MODEL have non-secret defaults; an empty LLM_API_KEY is the supported offline mode (the
 * screen then only uses OfflineScenarioParser and never calls out).
 */
fun parseDotEnv(text: String): Map<String, String> {
    val values = linkedMapOf<String, String>()
    text.removePrefix("\uFEFF").lineSequence().forEach { rawLine ->
        val line = rawLine.trim()
        if (line.isEmpty() || line.startsWith("#")) return@forEach
        val entry = if (line.startsWith("export ")) line.removePrefix("export ").trim() else line
        val separator = entry.indexOf('=')
        if (separator <= 0) return@forEach
        val key = entry.substring(0, separator).trim()
        var value = entry.substring(separator + 1).trim()
        if (value.length >= 2 &&
            ((value.startsWith("\"") && value.endsWith("\"")) ||
                (value.startsWith("'") && value.endsWith("'")))
        ) {
            value = value.substring(1, value.length - 1)
        }
        if (key.isNotEmpty()) values[key] = value
    }
    return values
}

val dotEnv: Map<String, String> = parseDotEnv(
    providers.fileContents(rootProject.layout.projectDirectory.file(".env")).asText.orNull.orEmpty(),
)

val localPropertiesText: Provider<String> =
    providers.fileContents(rootProject.layout.projectDirectory.file("local.properties")).asText

fun llmSetting(name: String, default: String): String {
    val fromLocalProperties = localPropertiesText.map { text ->
        Properties().apply { load(text.reader()) }.getProperty(name).orEmpty()
    }
    return listOf(
        dotEnv[name].orEmpty(),
        providers.gradleProperty(name).orNull.orEmpty(),
        fromLocalProperties.orNull.orEmpty(),
        providers.environmentVariable(name).orNull.orEmpty(),
    ).firstOrNull { it.isNotBlank() } ?: default
}

fun buildConfigString(value: String): String =
    "\"" + value
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\n", "\\n")
        .replace("\r", "") + "\""

val llmApiKey: String = llmSetting("LLM_API_KEY", "")
val llmBaseUrl: String = llmSetting("LLM_BASE_URL", "https://api.deepseek.com")
val llmModel: String = llmSetting("LLM_MODEL", "deepseek-chat")
// Local auth server used by the 我的 account tab (register / login / profile). Same resolution
// order as the LLM settings: .env -> gradle property -> local.properties -> environment.
val apiBaseUrl: String = llmSetting("API_BASE_URL", "https://mobile.uhbijn.icu")
val llmProxyUrl: String = llmSetting("LLM_PROXY_URL", "")

// Signing material lives in a git-ignored file. Absent on a fresh clone and in CI without
// secrets, in which case the release build simply stays unsigned instead of failing to configure.
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) keystorePropertiesFile.inputStream().use { load(it) }
}

if (amapKey.isNullOrBlank()) {
    logger.warn(
        "AMAP_API_KEY is not set. The build will succeed, but the map will fail to render at " +
            "runtime with an auth error. Set it in local.properties, gradle.properties, or the " +
            "environment. See README.md for the registration steps."
    )
}

android {
    namespace = "com.snake.mobilespoofing"

    defaultConfig {
        applicationId = "com.snake.mobilespoofing"
        versionCode = 15
        versionName = "0.2.5"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // NOTE: do NOT add an applicationIdSuffix to the debug build type. The AMap key is
        // registered against the package name (and the signing certificate's SHA-1), so a
        // ".debug" suffix would silently break the map in every debug build.
        manifestPlaceholders["AMAP_API_KEY"] = amapKey ?: "replace_with_your_key"

        // The real LLM key is NEVER part of a release build: release talks to the server-side
        // proxy at {API_BASE_URL}/api/llm with the signed-in user's Bearer token. Debug builds
        // may still use a direct local key from .env.
        buildConfigField("String", "LLM_BASE_URL", buildConfigString(llmBaseUrl))
        buildConfigField("String", "LLM_MODEL", buildConfigString(llmModel))
        buildConfigField("String", "API_BASE_URL", buildConfigString(apiBaseUrl))
    }

    signingConfigs {
        if (keystorePropertiesFile.exists()) {
            create("release") {
                storeFile = file(requireNotNull(keystoreProperties.getProperty("storeFile")) {
                    "keystore.properties is missing storeFile"
                })
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
                // NOTE: AGP 9 ignores enableV1Signing for minSdk >= 24, so the Gradle task emits a
                // v2-only APK. The shipped artifact is zipaligned and re-signed with apksigner
                // (v1 + v2) so OEM installers that inspect the JAR certificate still accept it.
            }
        }
    }

    buildTypes {
        release {
            buildConfigField("String", "LLM_API_KEY", buildConfigString(""))
            buildConfigField(
                "String",
                "LLM_PROXY_URL",
                buildConfigString(llmProxyUrl.ifBlank { apiBaseUrl.trimEnd('/') + "/api/llm" }),
            )
            isMinifyEnabled = true
            // Pairing resource shrinking with minification is standard, but AMap resolves some
            // resources reflectively, so verify a release build on a device before shipping one.
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (keystorePropertiesFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        debug {
            buildConfigField("String", "LLM_API_KEY", buildConfigString(llmApiKey))
            buildConfigField("String", "LLM_PROXY_URL", buildConfigString(llmProxyUrl))
            isMinifyEnabled = false
        }
    }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:geo"))
    implementation(project(":core:data"))
    implementation(project(":core:location"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.google.android.material)
    implementation(libs.androidx.compose.material.icons.core)

    implementation(libs.kotlinx.coroutines.android)

    // On-device chat video compression (H.264/AAC, ≤720p) before uploading to /api/media.
    implementation(libs.androidx.media3.transformer)
    implementation(libs.androidx.media3.effect)
    implementation(libs.androidx.media3.common)

    implementation(libs.amap.maps)
    implementation(libs.amap.search)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    // JVM implementation of org.json for local unit tests (Android provides org.json at runtime).
    testImplementation(libs.org.json)

    androidTestImplementation(project(":core:geo"))
    androidTestImplementation(libs.androidx.test.core.ktx)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
}

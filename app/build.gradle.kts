import com.android.build.api.variant.HasUnitTestBuilder
import java.io.FileInputStream
import java.util.Collections
import java.util.Properties
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

plugins {
    id("echotide.android.application")
    alias(libs.plugins.androidx.baselineprofile)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}
val localProperties = Properties()
val localPropertiesFile = rootProject.file("local.properties")
if (localPropertiesFile.exists()) {
    localProperties.load(FileInputStream(localPropertiesFile))
}
// Android 14–17 专用变体：同一套代码以 minSdk 34 再打一套包
val android14MinSdk = 34
val releaseAndroid14BuildType = "releaseAndroid14"
val fullReleaseAndroid14BuildType = "fullReleaseAndroid14"
android {
    namespace = "com.yichao.evilgodxu"
    defaultConfig {
        applicationId = "com.yichao.evilgodxu"
        versionCode = 203
        versionName = "10.2.1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk {
            // 仅打包 arm64
            abiFilters += listOf("arm64-v8a")
        }
    }
    signingConfigs {
        create("release") {
            storeFile = file("../jh.keystore")
            storePassword = localProperties.getProperty("KEYSTORE_PASSWORD", "")
            keyAlias = localProperties.getProperty("KEY_ALIAS", "jh")
            keyPassword = localProperties.getProperty("KEY_PASSWORD", "")
            // 仅用 v2 签名：开 v3 会让签名器省略 v2
            enableV2Signing = true
            enableV3Signing = false
        }
    }
    androidResources {
        // 仅中文：滤掉依赖库的其他语种资源，避免全量翻译撑大资源表
        localeFilters += listOf("zh")
    }
    buildTypes {
        release {
            optimization {
                enable = true
            }
            signingConfig = signingConfigs.getByName("release")
        }
        create("fullRelease") {
            initWith(getByName("release"))
            matchingFallbacks += listOf("release")
            optimization {
                enable = true
            }
            signingConfig = signingConfigs.getByName("release")
        }
        create(releaseAndroid14BuildType) {
            initWith(getByName("release"))
            matchingFallbacks.clear()
            matchingFallbacks += listOf("release")
            optimization {
                enable = true
            }
            signingConfig = signingConfigs.getByName("release")
        }
        create(fullReleaseAndroid14BuildType) {
            initWith(getByName("fullRelease"))
            matchingFallbacks.clear()
            matchingFallbacks += listOf("fullRelease", "release")
            optimization {
                enable = true
            }
            signingConfig = signingConfigs.getByName("release")
        }
        debug {
            isDebuggable = true
        }
    }
    packaging {
        jniLibs {
            useLegacyPackaging = false
        }
        dex {
            useLegacyPackaging = true
        }
        resources {
            excludes += setOf(
                "META-INF/*.kotlin_module",
                "META-INF/DebugProbesKt.bin",
                "DebugProbesKt.bin",
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE",
                "META-INF/LICENSE.txt",
                "META-INF/LICENSE.md",
                "META-INF/NOTICE",
                "META-INF/NOTICE.txt",
                "META-INF/NOTICE.md",
                "META-INF/INDEX.LIST",
                "META-INF/*.SF",
                "META-INF/*.DSA",
                "META-INF/*.RSA",
                "META-INF/*.version",
                "META-INF/androidx/**",
            )
        }
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
        }
    }
    buildFeatures {
        compose = true
    }
    lint {
        disable += "ChromeOsAbiSupport"
        lintConfig = file("lint.xml")
    }
}
baselineProfile {
    dexLayoutOptimization = true
}
val apkVersionName = android.defaultConfig.versionName ?: "0.0.0"
val nativeSizeBudget = mapOf(
    "libechotide_codec.so" to 784 * 1024,
    "libechotide_usb_iso.so" to 21 * 1024,
    "libechotide_spectrum.so" to 60 * 1024,
)
val nativeSizeBudgetLean = nativeSizeBudget + ("libechotide_codec.so" to 64 * 1024)
val leanApkName = "EchoTideMusic-$apkVersionName-arm64-v8a.apk"
val fullApkName = "EchoTideMusic-$apkVersionName-full-arm64-v8a.apk"
val leanAndroid14ApkName = "EchoTideMusic-$apkVersionName-android14-arm64-v8a.apk"
val fullAndroid14ApkName = "EchoTideMusic-$apkVersionName-full-android14-arm64-v8a.apk"
val nativeSizeCheckTasks = mapOf(
    "Release" to Triple("release", leanApkName, nativeSizeBudgetLean),
    "FullRelease" to Triple("fullRelease", fullApkName, nativeSizeBudget),
    "ReleaseAndroid14" to Triple(releaseAndroid14BuildType, leanAndroid14ApkName, nativeSizeBudgetLean),
    "FullReleaseAndroid14" to Triple(fullReleaseAndroid14BuildType, fullAndroid14ApkName, nativeSizeBudget),
).map { (variantSuffix, spec) ->
    val (buildDirName, apkName, budget) = spec
    val apkFile = layout.buildDirectory.file("outputs/apk/$buildDirName/$apkName")
    tasks.register("check${variantSuffix}NativeSize") {
        description = "校验发布包 $apkName 内 strip 后的原生库体积未超出预算"
        dependsOn("package$variantSuffix")
        doLast {
            val apk = apkFile.get().asFile
            if (!apk.isFile) throw GradleException("未找到待校验发布包 ${apk.absolutePath}")
            val sizes = ZipFile(apk).use { zip ->
                Collections.list(zip.entries()).asSequence()
                    .filter { e: ZipEntry -> e.name.startsWith("lib/arm64-v8a/") && e.name.endsWith(".so") }
                    .associate { e: ZipEntry -> e.name.substringAfterLast('/') to e.size }
            }
            val missing = budget.keys.filter { it !in sizes }
            if (missing.isNotEmpty()) {
                throw GradleException("发布包 ${apk.name} 缺少原生库：${missing.joinToString()}")
            }
            val exceeded = budget.mapNotNull { (name, limit) ->
                val size = sizes.getValue(name)
                if (size <= limit) null else "$name 为 $size 字节，超出预算 $limit（${size - limit} 字节）"
            }
            if (exceeded.isNotEmpty()) {
                throw GradleException("原生库体积超出预算：\n" + exceeded.joinToString("\n"))
            }
        }
    }
}
val checkNativeSize = tasks.register("checkNativeSize") {
    description = "校验两套发布包（通用版 / Android 14 专用版）的原生库体积预算，并确认 Full 版解码库确实包含自研有损核"
    dependsOn(nativeSizeCheckTasks)
    val apkPairs = listOf(
        layout.buildDirectory.file("outputs/apk/release/$leanApkName") to
            layout.buildDirectory.file("outputs/apk/fullRelease/$fullApkName"),
        layout.buildDirectory.file("outputs/apk/$releaseAndroid14BuildType/$leanAndroid14ApkName") to
            layout.buildDirectory.file("outputs/apk/$fullReleaseAndroid14BuildType/$fullAndroid14ApkName"),
    )
    doLast {
        apkPairs.forEach { (leanApk, fullApk) ->
            val lean = leanApk.get().asFile
            val full = fullApk.get().asFile
            val codecSizes = listOf(lean, full).map { apk ->
                val codecSize = ZipFile(apk).use { zip ->
                    val entry = zip.getEntry("lib/arm64-v8a/libechotide_codec.so")
                        ?: throw GradleException("${apk.name} 缺少 libechotide_codec.so")
                    entry.size
                }
                apk.name to codecSize
            }
            if (codecSizes[1].second <= codecSizes[0].second) {
                throw GradleException(
                    "Full 版解码库 ${codecSizes[1].second} 字节未大于标准版 ${codecSizes[0].second} 字节，有损核开关可能未生效",
                )
            }
        }
    }
}
androidComponents {
    finalizeDsl { extension ->
        // Baseline Profile 插件按发布构建类型派生辅助构建类型，调整顺序确保它们仍消费正确的解码核。
        listOf("nonMinifiedFullRelease", "benchmarkFullRelease").forEach { name ->
            extension.buildTypes.getByName(name).matchingFallbacks.apply {
                clear()
                addAll(listOf("fullRelease", "release"))
            }
        }
        listOf("nonMinifiedFullReleaseAndroid14", "benchmarkFullReleaseAndroid14").forEach { name ->
            extension.buildTypes.getByName(name).matchingFallbacks.apply {
                clear()
                addAll(listOf("fullReleaseAndroid14", "fullRelease", "release"))
            }
        }
        listOf("nonMinifiedReleaseAndroid14", "benchmarkReleaseAndroid14").forEach { name ->
            extension.buildTypes.getByName(name).matchingFallbacks.apply {
                clear()
                addAll(listOf("releaseAndroid14", "release"))
            }
        }
    }
    beforeVariants(selector().all()) { variant ->
        if (variant.name.endsWith("Android14")) {
            variant.minSdk = android14MinSdk
            (variant as? HasUnitTestBuilder)?.enableUnitTest = false
        } else {
            (variant as HasUnitTestBuilder).enableUnitTest = true
        }
    }
    onVariants(selector().all()) { variant ->
        val apkName = when (variant.buildType) {
            "fullRelease" -> fullApkName
            fullReleaseAndroid14BuildType -> fullAndroid14ApkName
            releaseAndroid14BuildType -> leanAndroid14ApkName
            else -> leanApkName
        }
        variant.outputs.forEach { output ->
            output.outputFileName.set(apkName)
        }
    }
}
tasks.matching {
    it.name in setOf("assembleRelease", "assembleFullRelease", "assembleReleaseAndroid14", "assembleFullReleaseAndroid14")
}.configureEach {
    finalizedBy(
        when (name) {
            "assembleRelease" -> "checkReleaseNativeSize"
            "assembleFullRelease" -> "checkFullReleaseNativeSize"
            "assembleReleaseAndroid14" -> "checkReleaseAndroid14NativeSize"
            else -> "checkFullReleaseAndroid14NativeSize"
        }
    )
}
tasks.register("assembleReleaseAll") {
    group = "build"
    description = "一次构建通用版与 Android 14 专用版共四个发布 APK，并执行原生库体积门禁"
    dependsOn(
        "assembleRelease",
        "assembleFullRelease",
        "assembleReleaseAndroid14",
        "assembleFullReleaseAndroid14",
        checkNativeSize,
    )
}
dependencies {
    androidTestImplementation(libs.androidx.test.runner)
    implementation(project(":core:audio"))
    implementation(project(":core:common"))
    implementation(project(":core:data"))
    implementation(project(":core:model"))
    implementation(project(":core:permission"))
    implementation(project(":core:ui"))
    implementation(project(":feature:home"))
    implementation(project(":feature:metadata"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:spectrum"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.datastore)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    baselineProfile(project(":baselineprofile"))
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.org.json)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}

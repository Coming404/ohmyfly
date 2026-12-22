import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.kotlinSerialization)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    jvmToolchain(21)

    android {
        namespace = "com.ohmyfly.shared"
        compileSdk {
            version = release(libs.versions.android.compileSdk.get().toInt())
        }
        minSdk = libs.versions.android.minSdk.get().toInt()
        androidResources {
            enable = true
        }
        withHostTest {}
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_21)
        }
    }

    // Apple toolchains require macOS; do not create unbuildable native tasks on Linux CI.
    if (providers.systemProperty("os.name").get().startsWith("Mac")) {
        val nativeCore = rootDir.resolve("native-core/build/ios/NativeCore.xcframework")
        // 设备归档只注册真机目标；模拟器开发仍使用完整目标集合。
        val deviceOnly = providers.gradleProperty("iosDeviceOnly").map(String::toBooleanStrict).getOrElse(false)
        val nativeTargets = buildList {
            add(iosArm64() to "ios-arm64")
            if (!deviceOnly) add(iosSimulatorArm64() to "ios-arm64_x86_64-simulator")
        }
        nativeTargets.forEach { (target, slice) ->
            target.binaries.framework {
                baseName = "Shared"
                isStatic = true
            }
            // Shared 是静态框架，NativeCore 由 iosApp 链接；cinterop 只读取头文件。
            target.compilations.getByName("main").cinterops.create("nativeCore") {
                compilerOpts("-F${nativeCore.resolve(slice)}")
            }
        }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(libs.ktor.client.core)
            implementation(libs.androidx.datastore.preferences)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.okio)
            implementation(libs.kotlinLogging)
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.ui)
            implementation(libs.flagkit)
            implementation(libs.miuix.ui)
            implementation(libs.miuix.core)
            implementation(libs.miuix.preference)
            implementation(libs.miuix.icons)
            implementation(libs.miuix.blur)
            implementation(libs.miuix.shader)
            implementation(project(":miuix-squircle"))
            implementation(libs.miuix.nav)
            implementation(libs.androidx.lifecycle.runtime.compose)
            implementation(libs.kotlinx.serialization.json)
        }
        // 模版功能与平台编辑器保持独立目录，不复制到既有页面源码中。
        val templates = rootDir.resolve("native-core/templates")
        commonMain.get().kotlin.srcDir(templates.resolve("common"))
        androidMain.get().kotlin.srcDir(templates.resolve("android"))
        androidMain.dependencies {
            implementation(project(":scripta"))
            implementation(libs.ktor.client.okhttp)
            implementation(files(rootDir.resolve("native-core/build/android/native-core.aar")))
        }
        if (providers.systemProperty("os.name").get().startsWith("Mac")) {
            iosMain.get().kotlin.srcDir(templates.resolve("ios/kotlin"))
            iosMain.dependencies {
                implementation(libs.ktor.client.darwin)
            }
        }
        commonTest.dependencies {
            implementation(libs.ktor.client.mock)
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

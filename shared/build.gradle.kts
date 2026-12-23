plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.android.lint)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

kotlin {
    compilerOptions {
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    android {
        namespace = "com.bespectacledcyborg.remoteexplorer.shared"
        compileSdk {
            version = release(37) {
                minorApiLevel = 1
            }
        }
        minSdk = 34
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
        }
        androidResources {
            enable = true
        }
        withHostTest {
            isIncludeAndroidResources = true
        }
    }

    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "Shared"
            isStatic = true
            binaryOption("bundleId", "com.bespectacledcyborg.remoteexplorer.shared")
        }
    }

    sourceSets {
        matching { it.name.startsWith("ios") }.configureEach {
            languageSettings {
                optIn("kotlinx.cinterop.BetaInteropApi")
                optIn("kotlinx.cinterop.ExperimentalForeignApi")
            }
        }
        commonMain.dependencies {
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.datetime)
            implementation(libs.okio)
            implementation(libs.kotlinx.atomicfu)

            implementation(libs.jb.compose.runtime)
            implementation(libs.jb.compose.foundation)
            implementation(libs.jb.compose.ui)
            implementation(libs.jb.compose.ui.tooling.preview)
            implementation(libs.jb.compose.components.resources)
            implementation(libs.jb.compose.material3)
            implementation(libs.jb.compose.material.icons.extended)
            implementation(libs.jb.lifecycle.viewmodel.compose)
            implementation(libs.jb.lifecycle.runtime.compose)
            implementation(libs.jb.navigation.compose)

            api(libs.room.runtime)

            api(libs.sketch.compose)
            implementation(libs.sketch.extensions.compose)
            implementation(libs.sketch.compose.resources)
            implementation(libs.sketch.animated.gif)
            implementation(libs.sketch.animated.webp)
            implementation(libs.sketch.svg)
            api(libs.sketch.http.ktor3)
            implementation(libs.zoomimage.compose.sketch4)

            implementation(libs.ktor.client.core)
            implementation(libs.ktor.server.core)
        }
        androidMain.dependencies {
            implementation(project.dependencies.platform(libs.compose.bom))
            implementation(libs.core.ktx)
            implementation(libs.lifecycle.runtime.ktx)
            implementation(libs.lifecycle.viewmodel.compose)
            implementation(libs.activity.compose)
            implementation(libs.navigation.compose)
            implementation(libs.kotlinx.coroutines.android)
            implementation(libs.material.icons.extended)
            implementation(libs.room.ktx)
            implementation(libs.smbj)
            implementation(libs.ktor.server.jetty.jakarta)
            implementation(libs.ktor.client.okhttp)
            implementation(libs.metadata.extractor)
            implementation(libs.sentry.android.core)
            api(libs.work.runtime.ktx)
        }
        iosMain {
            dependencies {
                implementation(libs.jb.compose.ui.backhandler)
                implementation(libs.ktor.client.darwin)
                implementation(libs.ktor.server.cio)
                implementation(libs.sqlite.bundled)
            }
        }
        iosTest.dependencies {
            implementation(libs.kotlin.test)
        }
        getByName("androidHostTest").dependencies {
            implementation(libs.junit)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.ktor.server.test.host)
            implementation(libs.room.testing)
            implementation(libs.sqlite.bundled)
            implementation(libs.sqlite.framework)
            implementation(libs.robolectric)
            implementation(libs.androidx.test.core)
        }
    }
}

lint {
    textReport = true
}

androidComponents {
    onVariants { variant ->
        variant.hostTests.values.forEach { it.sources.assets?.addStaticSourceDirectory("schemas") }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    add("kspAndroid", libs.room.compiler)
    add("kspIosArm64", libs.room.compiler)
    add("kspIosSimulatorArm64", libs.room.compiler)
}

compose.resources {
    packageOfResClass = "com.bespectacledcyborg.remoteexplorer.shared.resources"
}

composeCompiler {
    stabilityConfigurationFiles = listOf(
        rootProject.layout.projectDirectory.file("stability/sketch_compose_compiler_config.conf")
    )
}

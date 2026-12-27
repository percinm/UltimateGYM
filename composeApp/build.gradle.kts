import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinxSerialization)
    alias(libs.plugins.sqlDelight)
}   

/** Geri bildirim adresini koda yazmadan derlemeye katar; adres git'e girmeyen local.properties'ten gelir. */
abstract class GenerateFeedbackEmail : DefaultTask() {
    @get:Input
    abstract val email: Property<String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun generate() {
        val file = outputDir.file("com/percin/ultimategym/util/FeedbackEmail.kt").get().asFile
        file.parentFile.mkdirs()
        file.writeText("package com.percin.ultimategym.util\n\ninternal const val FEEDBACK_EMAIL = \"${email.get()}\"\n")
    }
}

val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

val generateFeedbackEmail = tasks.register<GenerateFeedbackEmail>("generateFeedbackEmail") {
    email.set(localProperties.getProperty("feedback.email", ""))
    outputDir.set(layout.buildDirectory.dir("generated/feedbackEmail"))
}

kotlin {
    androidLibrary {
        // Uygulama modulundeki namespace (com.percin.ultimategym) ile cakismamali.
        namespace = "com.percin.ultimategym.shared"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        compileSdkExtension = libs.versions.android.compileSdkExtension.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()

        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_11)
        }

        // Compose Multiplatform resources ve ic_notification/ic_check icin gerekli
        androidResources {
            enable = true
        }
    }
    
    listOf(
        iosArm64(),
        iosSimulatorArm64()
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "UltimateGYM"
            isStatic = true
        }
    }
    
    sourceSets {
        androidMain.dependencies {
            implementation(libs.compose.uiToolingPreview)
            implementation(libs.androidx.activity.compose)
            implementation(libs.sqldelight.android)
            implementation(libs.androidx.camera.core)
            implementation(libs.androidx.camera.camera2)
            implementation(libs.androidx.camera.lifecycle)
            implementation(libs.androidx.camera.view)
            implementation(libs.google.mlkit.barcode.scanning)
            implementation(libs.google.guava.android)
            implementation(libs.androidx.health)
        }
        commonMain {
            kotlin.srcDir(generateFeedbackEmail)
        }
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)
            implementation(libs.compose.uiToolingPreview)
            implementation(libs.androidx.lifecycle.runtimeCompose)
            implementation(libs.kotlinx.datetime)
            implementation(libs.material3.adaptive)
            implementation(libs.material3.navigation.suite)
            implementation(libs.ktor.serialization.kotlinx.json)
            implementation(libs.sqldelight.coroutines)
            implementation(libs.compose.icons.extended)
            implementation(libs.reorderable)
            implementation(libs.qrose)
        }
        nativeMain.dependencies {
            implementation(libs.sqldelight.native)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}

sqldelight {
    databases {
        register("UGDatabase") {
            packageName.set("com.percin.ultimategym.database")
        }
    }
}

dependencies {
    androidRuntimeClasspath(libs.compose.uiTooling)
}

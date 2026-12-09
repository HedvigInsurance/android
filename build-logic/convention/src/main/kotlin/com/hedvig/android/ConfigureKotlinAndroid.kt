package com.hedvig.android

import org.gradle.accessors.dm.LibrariesForLibs
import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.gradle.kotlin.dsl.the
import org.jetbrains.kotlin.gradle.dsl.KotlinAndroidProjectExtension

/**
 * Configure base Kotlin with Android options for both application and library modules
 */
internal fun Project.configureKotlinAndroid(commonExtension: AndroidCommonExtension) {
  val libs = the<LibrariesForLibs>()

  commonExtension.apply {
    compileSdk {
      version = release(libs.versions.compileSdkVersion.get().toInt()) {
        minorApiLevel = libs.versions.compileSdkMinorVersion.get().toInt()
      }
    }

    defaultConfig.apply {
      minSdk = libs.versions.minSdkVersion.get().toInt()
    }

    compileOptions.apply {
      isCoreLibraryDesugaringEnabled = true
      sourceCompatibility = JavaVersion.VERSION_21
      targetCompatibility = JavaVersion.VERSION_21
    }

    configureAutomaticNamespace(this)
  }

  project.configure<KotlinAndroidProjectExtension> {
    compilerOptions.configureKotlinCompilerOptions()
  }

  dependencies {
    add("coreLibraryDesugaring", libs.coreLibraryDesugaring.get())
  }
}

private fun Project.configureAutomaticNamespace(commonExtension: AndroidCommonExtension) {
  configureAutomaticNamespace(path, commonExtension.namespace, { commonExtension.namespace = it })
}

/**
 * Takes the project name and creates an aptly named namespace definition for it. For example
 * project name: :notification-badge-data-fake
 * results in: com.hedvig.android.notification.badge.data.fake
 */
internal fun configureAutomaticNamespace(path: String, namespace: String?, setNameSpace: (String) -> Unit) {
  if (path.contains(".") || path.contains("_")) error("Module names should just contain `-` between words")
  if (namespace == null) {
    setNameSpace(
      "com.hedvig.android" + path
        .replace(":", ".") // Change the ':' suffix into a `.` to go after com.hedvig.android
        .replace("-", ".") // Change all '-' in the module name into '.'
        .replace("public", "pub"), // "public" breaks the generateRFile agp task, "pub" should suffice
    )
  }
}

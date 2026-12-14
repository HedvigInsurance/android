import com.android.build.api.dsl.KotlinMultiplatformAndroidCompilation
import com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget
import com.hedvig.android.configureAutomaticNamespace
import com.hedvig.android.configureKotlinCompilerOptions
import org.gradle.accessors.dm.LibrariesForLibs
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.kotlin.dsl.configure
import org.gradle.kotlin.dsl.dependencies
import org.gradle.kotlin.dsl.the
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.JvmDefaultMode
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinJvmCompilerOptions
import org.jetbrains.kotlin.gradle.dsl.KotlinMultiplatformExtension
import org.jetbrains.kotlin.gradle.dsl.KotlinVersion
import org.jetbrains.kotlin.gradle.plugin.KotlinHierarchyBuilder

class KotlinMultiplatformAndroidLibraryConventionPlugin : Plugin<Project> {
  override fun apply(target: Project) {
    with(target) {
      val libs = the<LibrariesForLibs>()
      with(pluginManager) {
        apply(libs.plugins.androidLibraryMultiplatform.get().pluginId)
      }

      configureKotlinAndroidMultiplatform()
    }
  }
}

/**
 * Replacement of [KotlinHierarchyBuilder.withAndroidTarget] while using `androidLibrary {}` instead of `androidTarget`
 * as one of the KMP targets.
 */
@OptIn(ExperimentalKotlinGradlePluginApi::class)
fun KotlinHierarchyBuilder.withAndroidLibraryTarget() {
  withCompilations {
    it is KotlinMultiplatformAndroidCompilation
  }
}

/**
 * Configure base Kotlin Multiplatform libraries that also need to be an android target
 *
 * See [com.hedvig.android.configureKotlinAndroid] as the source of truth for what must be done here. There are
 * currently no common parent interfaces for android KMP libraries, android libraries and android applications atm.
 * tl;dr [com.hedvig.android.AndroidCommonExtension] does not have a common parent with
 * [com.android.build.api.dsl.KotlinMultiplatformAndroidLibraryTarget] so this contains copy-pasted code
 */
private fun Project.configureKotlinAndroidMultiplatform() {
  val libs = the<LibrariesForLibs>()

  project.configure<KotlinMultiplatformExtension> {
    // `jvmAndAndroidMain` is available to every module with both targets, for code that is shared by
    // the two JVM-backed platforms only (haptics, top app bars, anything with a native counterpart).
    @OptIn(ExperimentalKotlinGradlePluginApi::class)
    applyDefaultHierarchyTemplate {
      common {
        group("jvmAndAndroid") {
          withAndroidLibraryTarget()
          withJvm()
        }
      }
    }
    targets.withType(KotlinMultiplatformAndroidLibraryTarget::class.java) {
      androidResources.enable = true
      compileSdk {
        version = release(libs.versions.compileSdkVersion.get().toInt()) {
          minorApiLevel = libs.versions.compileSdkMinorVersion.get().toInt()
        }
      }
      minSdk = libs.versions.minSdkVersion.get().toInt()
      enableCoreLibraryDesugaring = true
      compilations.configureEach {
        compileTaskProvider.configure {
          compilerOptions {
            configureKotlinCompilerOptions()
          }
        }
        compileTaskProvider.configure {
          compilerOptions {
            if (this is KotlinJvmCompilerOptions) {
              this.jvmTarget.set(JvmTarget.JVM_21)
              this.jvmDefault.set(JvmDefaultMode.NO_COMPATIBILITY)
            }
            this.languageVersion.set(KotlinVersion.KOTLIN_2_3)
          }
        }
      }
      configureAutomaticNamespace(path, namespace, { namespace = it })
    }
  }

  dependencies {
    add("coreLibraryDesugaring", libs.coreLibraryDesugaring.get())
  }
}

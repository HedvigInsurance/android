import com.hedvig.android.registerUmbrellaClasspathGuard
import org.gradle.api.internal.catalog.DelegatingProjectDependency
import org.jetbrains.kotlin.gradle.plugin.mpp.apple.XCFramework
import org.jetbrains.kotlin.gradle.swiftexport.ExperimentalSwiftExportDsl

plugins {
  id("hedvig.multiplatform.library.ios")
  id("hedvig.multiplatform.library.android")
  id("hedvig.gradle.plugin")
  id("com.rickclephas.kmp.nativecoroutines")
}

kotlin {
  sourceSets.configureEach {
    languageSettings.optIn("kotlin.experimental.ExperimentalObjCName")
  }
  val frameworkName = "HedvigShared"
  val xcf = XCFramework(frameworkName)
  // Only what iOS calls: the auth client, the logger and the holder with the read failures. A module
  // with reads for iOS is added here, and nothing else changes. Everything a module here reaches
  // through its public API is linked into the framework, so exporting a module iOS does not use only
  // adds bytes and header surface (network-clients alone dragged Apollo, Arrow and Okio in, ~2.9 MB).
  // Keep this list free of Compose UI: one such export pulls Skiko and ~70 MB of Skia, ICU and
  // HarfBuzz into the iOS app. iOS builds its UI natively. Every other KMP module keeps compiling
  // for iOS under the convention plugin, so re-exporting one later is a one-line change here.
  val projectsToExport: List<DelegatingProjectDependency> = listOf(
    projects.authlib,
    projects.dataImportantMessages,
    projects.iosDataBridge,
    projects.loggingPublic,
  )
  listOf(
    iosArm64(),
    iosSimulatorArm64(),
  ).forEach { iosTarget ->
    iosTarget.binaries.framework {
      isStatic = true
      for (projectToExport in projectsToExport) {
        export(projectToExport)
      }
      binaryOption("bundleId", frameworkName)
      // -Oz instead of -O3 for the Kotlin side: measured -18% shipped bytes on the device slice.
      binaryOption("smallBinary", "true")
      baseName = frameworkName
      xcf.add(this)
    }
  }

  // SPIKE: Swift export of the same modules, next to the Objective-C framework above.
  export {
    @OptIn(ExperimentalSwiftExportDsl::class)
    swift {
      moduleName = frameworkName
      rootPackage = "com.hedvig.android.umbrella"
      swiftPackageIntegration {
        outputDirectory.set(layout.buildDirectory.dir("SwiftPackage"))
        // Without a root package every Kotlin type is reached as `com.hedvig.android.<package>.<Type>`.
        configure(projects.authlib) { rootPackage = "com.hedvig.android.authlib" }
        configure(projects.dataImportantMessages) { rootPackage = "com.hedvig.android.data.importantmessages.ios" }
        configure(projects.iosDataBridge) { rootPackage = "com.hedvig.android.iosdata.bridge" }
        configure(projects.loggingPublic) { rootPackage = "com.hedvig.android.logger" }
        configure(projects.networkClients) { rootPackage = "com.hedvig.android.network.clients" }
        configure(projects.coreDatastorePublic) { rootPackage = "com.hedvig.android.core.datastore" }
        configure(projects.languageCore) { rootPackage = "com.hedvig.android.language" }
        configure(projects.coreBuildConstants) { rootPackage = "com.hedvig.android.core.buildconstants" }
      }
    }
  }

  // SPIKE: the Swift package binary gets the same -Oz as the Objective-C framework, so sizes compare like for like.
  targets.withType<org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget>().configureEach {
    binaries.configureEach {
      binaryOption("smallBinary", "true")
    }
  }

  sourceSets {
    commonMain.dependencies {
      for (projectToExport in projectsToExport) {
        api(projectToExport)
      }
    }
    nativeMain.dependencies {
      implementation(libs.apollo.runtime)
      implementation(projects.coreBuildConstants)
      implementation(projects.coreCommonPublic)
      implementation(projects.coreDatastorePublic)
      implementation(projects.languageCore)
      implementation(projects.networkClients)
      implementation(projects.trackingCore)
    }
    nativeTest.dependencies {
      implementation(libs.assertK)
      implementation(libs.ktor.client.mock)
      implementation(projects.apolloCore)
      implementation(projects.apolloNetworkCacheManager)
      implementation(projects.dataPayingMember)
    }
  }
}

registerUmbrellaClasspathGuard()

// SPIKE: KMP-NativeCoroutines Swift export compatibility mode.
nativeCoroutines {
  swiftExport = true
}

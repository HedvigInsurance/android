plugins {
  id("hedvig.multiplatform.library.ios")
  id("hedvig.multiplatform.library.android")
  id("hedvig.gradle.plugin")
  id("com.rickclephas.kmp.nativecoroutines")
}

hedvig {
  serialization()
}

kotlin {
  android {
    withHostTest {}
  }
  sourceSets {
    commonMain.dependencies {
      implementation(libs.coroutines.core)
    }
    androidMain.dependencies {
      // Not named in source: the compiler needs Lifecycle to call DefaultUnleash, which defaults a parameter of it.
      implementation(libs.jetbrains.lifecycle.common)
      implementation(libs.kotlinx.serialization.json)
      implementation(libs.unleash)
      implementation(projects.authCorePublic)
      implementation(projects.authEventCore)
      implementation(projects.coreBuildConstants)
      implementation(projects.coreCommonPublic)
    }
    jvmMain.dependencies {
      implementation(libs.kotlinx.serialization.json)
      implementation(libs.ktor.client.core)
      implementation(libs.ktor.client.okhttp)
      implementation(projects.authCorePublic)
      implementation(projects.coreBuildConstants)
      implementation(projects.coreCommonPublic)
    }
    jvmTest.dependencies {
      implementation(libs.androidx.datastore.preferencesCore)
      implementation(libs.coroutines.test)
      implementation(libs.junit)
      implementation(libs.ktor.client.mock)
      implementation(projects.languageCore)
      implementation(projects.loggingTest)
    }
    getByName("androidHostTest").dependencies {
      implementation(libs.assertK)
      implementation(libs.coroutines.test)
      implementation(libs.junit)
      implementation(libs.kotlin.test)
      implementation(projects.loggingTest)
    }
  }
}

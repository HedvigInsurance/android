plugins {
  id("hedvig.multiplatform.library.ios")
  id("hedvig.gradle.plugin")
  id("com.rickclephas.kmp.nativecoroutines")
}

hedvig {
  serialization()
}

kotlin {
  explicitApi()
  sourceSets {
    commonMain.dependencies {
      implementation(libs.kotlinx.serialization.json)
      implementation(libs.ktor.client.contentNegotiation)
      implementation(libs.ktor.client.core)
      implementation(libs.ktor.client.json)
      implementation(libs.ktor.client.logging)
    }
    jvmMain.dependencies {
      api(libs.ktor.client.core)
      implementation(libs.ktor.client.okhttp)
    }
    jvmTest.dependencies {
      implementation(kotlin("test"))
      implementation(libs.assertK)
      implementation(libs.coroutines.test)
      implementation(libs.ktor.client.mock)
    }
    iosMain.dependencies {
      implementation(libs.ktor.client.darwin)
    }
  }
}

// SPIKE: KMP-NativeCoroutines Swift export compatibility mode.
nativeCoroutines {
  swiftExport = true
}

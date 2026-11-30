plugins {
  id("hedvig.multiplatform.library.ios")
  id("hedvig.gradle.plugin")
}

kotlin {
  sourceSets {
    commonMain.dependencies {
      api(libs.apollo.runtime)
      implementation(libs.apollo.engine.ktor)
      implementation(libs.ktor.client.mock)
    }
  }
}

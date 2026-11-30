plugins {
  id("hedvig.multiplatform.library.ios")
  id("hedvig.gradle.plugin")
}

hedvig {
  serialization()
}

kotlin {
  sourceSets {
    commonMain.dependencies {
      implementation(libs.androidx.compose.runtime.annotation)
      implementation(libs.kotlinx.serialization.core)
      implementation(projects.apolloOctopusPublic)
      implementation(projects.coreLocale)
    }
  }
}

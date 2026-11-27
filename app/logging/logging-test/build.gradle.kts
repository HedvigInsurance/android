plugins {
  id("hedvig.multiplatform.library.ios")
  id("hedvig.gradle.plugin")
}

kotlin {
  sourceSets {
    commonMain.dependencies {
      api(projects.loggingPublic)
    }
    jvmMain.dependencies {
      api(libs.junit)
    }
  }
}

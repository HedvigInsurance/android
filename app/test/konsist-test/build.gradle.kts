plugins {
  id("hedvig.jvm.library")
  id("hedvig.gradle.plugin")
}

dependencies {
  testImplementation(libs.junit)
  testImplementation(libs.konsist)
}

// The tests read every module's sources, none of which are inputs of this module's test task, so Gradle would
// otherwise report it up to date, or restore it from the build cache, after a change made elsewhere.
tasks.withType<Test>().configureEach {
  outputs.upToDateWhen { false }
  outputs.cacheIf { false }
}

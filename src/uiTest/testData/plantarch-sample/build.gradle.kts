// Sample project opened by the PlantArch UI tests (see scripts/run-ui-tests.sh).
// The plugin analyzes compiled classes, so the project must contain at least
// one compilable Java module. Kept intentionally minimal.
plugins {
  java
}

repositories {
  mavenCentral()
}

dependencies {
  implementation("com.google.guava:guava:33.0.0-jre")
}

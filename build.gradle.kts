import org.jetbrains.changelog.Changelog
import org.jetbrains.changelog.markdownToHTML

plugins {
  id("java") // Java support
  alias(libs.plugins.kotlin) // Kotlin support
  alias(libs.plugins.intelliJPlatform) // IntelliJ Platform Gradle Plugin
  alias(libs.plugins.changelog) // Gradle Changelog Plugin
  alias(libs.plugins.qodana) // Gradle Qodana Plugin
  alias(libs.plugins.kover) // Gradle Kover Plugin
  kotlin("plugin.serialization") version "2.0.20"
  id("org.sonarqube") version "6.2.0.5505"
  id("checkstyle")
}

group = providers.gradleProperty("pluginGroup").get()

version = providers.gradleProperty("pluginVersion").get()

// Set the JVM language level used to build the project.
kotlin { jvmToolchain(21) }

// Configure project's dependencies
repositories {
  mavenLocal()
  mavenCentral()

  // IntelliJ Platform Gradle Plugin Repositories Extension - read more:
  // https://plugins.jetbrains.com/docs/intellij/tools-intellij-platform-gradle-plugin-repositories-extension.html
  intellijPlatform { defaultRepositories() }
}

// Dependencies are managed with Gradle version catalog - read more:
// https://docs.gradle.org/current/userguide/platforms.html#sub:version-catalog
dependencies {
  // Kotest Core
  testImplementation("io.kotest:kotest-runner-junit5:5.9.1")
  testImplementation("io.kotest:kotest-assertions-core:5.9.1")
  testImplementation("io.kotest:kotest-framework-datatest:5.9.1")

  implementation("org.jetbrains.kotlinx:kotlinx-serialization-core:1.7.3")
  implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
  implementation("com.charleskorn.kaml:kaml:0.61.0")
  implementation("net.sourceforge.plantuml:plantuml:1.2025.4")

  implementation("org.ow2.asm:asm:9.7.1")
  implementation("org.ow2.asm:asm-commons:9.7.1")

  // Batik ohne Xerces & xml-apis einbinden
  implementation("org.apache.xmlgraphics:batik-transcoder:1.19") {
    exclude(group = "xerces", module = "xercesImpl")
    exclude(group = "xml-apis", module = "xml-apis")
  }
  // Required at runtime: PNGTranscoder loads its PNG write adapters
  // (org.apache.batik.ext.awt.image.codec.*) from this module via reflection
  implementation("org.apache.xmlgraphics:batik-codec:1.19") {
    exclude(group = "xerces", module = "xercesImpl")
    exclude(group = "xml-apis", module = "xml-apis")
  }

  // IntelliJ Platform Gradle Plugin Dependencies Extension - read more:
  // https://plugins.jetbrains.com/docs/intellij/tools-intellij-platform-gradle-plugin-dependencies-extension.html
  intellijPlatform {
    create(providers.gradleProperty("platformType"), providers.gradleProperty("platformVersion"))

    // Plugin Dependencies. Uses `platformBundledPlugins` property from the gradle.properties file
    // for bundled IntelliJ Platform plugins.
    bundledPlugins(providers.gradleProperty("platformBundledPlugins").map { it.split(',') })

    // Plugin Dependencies. Uses `platformPlugins` property from the gradle.properties file for
    // plugin from JetBrains Marketplace.
    plugins(providers.gradleProperty("platformPlugins").map { it.split(',') })

    //    testFramework(TestFrameworkType.JUnit5)
    testRuntimeOnly("junit:junit:4.13.2")
  }
}

tasks.test { useJUnitPlatform() }

// Configure IntelliJ Platform Gradle Plugin - read more:
// https://plugins.jetbrains.com/docs/intellij/tools-intellij-platform-gradle-plugin-extension.html
intellijPlatform {
  pluginConfiguration {
    name = providers.gradleProperty("pluginName")
    version = providers.gradleProperty("pluginVersion")

    // Extract the <!-- Plugin description --> section from README.md and provide for the plugin's
    // manifest
    description =
        providers.fileContents(layout.projectDirectory.file("README.md")).asText.map {
          val start = "<!-- Plugin description -->"
          val end = "<!-- Plugin description end -->"

          with(it.lines()) {
            if (!containsAll(listOf(start, end))) {
              throw GradleException(
                  "Plugin description section not found in README.md:\n$start ... $end"
              )
            }
            subList(indexOf(start) + 1, indexOf(end)).joinToString("\n").let(::markdownToHTML)
          }
        }

    val changelog = project.changelog // local variable for configuration cache compatibility
    // Get the latest available change notes from the changelog file
    changeNotes =
        providers.gradleProperty("pluginVersion").map { pluginVersion ->
          with(changelog) {
            renderItem(
                (getOrNull(pluginVersion) ?: getUnreleased())
                    .withHeader(false)
                    .withEmptySections(false),
                Changelog.OutputType.HTML,
            )
          }
        }

    ideaVersion {
      sinceBuild = providers.gradleProperty("pluginSinceBuild")
      untilBuild = provider { null }
    }
  }

  signing {
    certificateChain = providers.environmentVariable("CERTIFICATE_CHAIN")
    privateKey = providers.environmentVariable("PRIVATE_KEY")
    password = providers.environmentVariable("PRIVATE_KEY_PASSWORD")
  }

  publishing {
    token = providers.environmentVariable("PUBLISH_TOKEN")
    // The pluginVersion is based on the SemVer (https://semver.org) and supports pre-release
    // labels, like 2.1.7-alpha.3
    // Specify pre-release label to publish the plugin in a custom Release Channel automatically.
    // Read more:
    // https://plugins.jetbrains.com/docs/intellij/deployment.html#specifying-a-release-channel
    channels =
        providers.gradleProperty("pluginVersion").map {
          listOf(it.substringAfter('-', "").substringBefore('.').ifEmpty { "default" })
        }
  }

  pluginVerification { ides { recommended() } }
}

// Configure Gradle Changelog Plugin - read more:
// https://github.com/JetBrains/gradle-changelog-plugin
changelog {
  groups.empty()
  repositoryUrl = providers.gradleProperty("pluginRepositoryUrl")
}

// Configure Gradle Kover Plugin - read more: https://github.com/Kotlin/kotlinx-kover#configuration
kover { reports { total { xml { onCheck = true } } } }

tasks {
  wrapper { gradleVersion = providers.gradleProperty("gradleVersion").get() }

  publishPlugin { dependsOn(patchChangelog) }

  // The sandbox IDE (platform 2024.2) fails at startup with
  // "Cannot init component state (GradleJvmSupportMatrix)": the downloaded
  // Gradle-JVM compatibility data contains Java 25+, which the platform's
  // JavaVersion parser doesn't know yet (JetBrains issue MPS-38662, fixed in
  // newer platforms). Remove the persisted sandbox state before each run so
  // the IDE starts with a clean default state instead.
  matching { it.name == "runIde" || it.name == "runIdeForUiTests" }.configureEach {
    val sandboxDir = layout.buildDirectory.dir("idea-sandbox")
    doFirst {
      sandboxDir.get().asFile
        .walkTopDown()
        .filter { it.isFile && it.name == "app-internal-state.db" && it.parentFile.name == "config" }
        .forEach { it.delete() }
    }
  }
}

intellijPlatformTesting {
  runIde {
    register("runIdeForUiTests") {
      task {
        jvmArgumentProviders += CommandLineArgumentProvider {
          listOf(
              "-Drobot-server.port=8082",
              "-Dide.mac.message.dialogs.as.sheets=false",
              "-Djb.privacy.policy.text=<!--999.999-->",
              "-Djb.consents.confirmation.enabled=false",
          )
        }
      }

      plugins { robotServerPlugin() }
    }
  }
}

sonarqube {
  properties {
    property("sonar.projectKey", "mrdolch:MrDolch_plantarch-intellij-plugin")
    property("sonar.branch.name", "main") // Setze hier den Branch-Namen
  }
}

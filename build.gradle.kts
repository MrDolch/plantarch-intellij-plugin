import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.jetbrains.changelog.Changelog
import org.jetbrains.changelog.markdownToHTML
import org.jetbrains.intellij.platform.gradle.tasks.RunIdeTask

plugins {
  id("java") // Java support
  alias(libs.plugins.kotlin) // Kotlin support
  alias(libs.plugins.intelliJPlatform) // IntelliJ Platform Gradle Plugin
  alias(libs.plugins.changelog) // Gradle Changelog Plugin
  alias(libs.plugins.qodana) // Gradle Qodana Plugin
  alias(libs.plugins.kover) // Gradle Kover Plugin
  alias(libs.plugins.spotless) // Code formatting via Spotless (ktfmt)
  kotlin("plugin.serialization") version libs.versions.kotlin.get()
  id("org.sonarqube") version "7.6.0.18749"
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
  testImplementation("io.kotest:kotest-runner-junit5:6.3.0")
  testImplementation("io.kotest:kotest-assertions-core:6.3.0")

  implementation("org.jetbrains.kotlinx:kotlinx-serialization-core:1.13.0")
  implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
  implementation("com.charleskorn.kaml:kaml:0.104.0")
  implementation("net.sourceforge.plantuml:plantuml:1.2026.10")

  implementation("org.ow2.asm:asm:9.10.1")
  implementation("org.ow2.asm:asm-commons:9.10.1")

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
kover {
  currentProject {
    instrumentation {
      // The uiTest task drives a sandbox IDE via robot-server and must never
      // run as part of `check`/`build` (see scripts/run-ui-tests.sh). Kover's
      // artifact generation normally depends on *all* Test tasks, which would
      // pull uiTest into `check` via the xml report's onCheck=true below.
      // Excluding it here keeps coverage reporting for `test` intact while
      // uiTest stays runnable explicitly (without instrumentation).
      disabledForTestTasks.add("uiTest")
    }
  }
  reports { total { xml { onCheck = true } } }
}

spotless {
  kotlin {
    target("src/**/*.kt")
    ktfmt().googleStyle()
  }
}

tasks {
  wrapper { gradleVersion = providers.gradleProperty("gradleVersion").get() }

  publishPlugin { dependsOn(patchChangelog) }

  // The sandbox IDE (platform 2024.2) fails at startup with
  // "Cannot init component state (GradleJvmSupportMatrix)": the downloaded
  // Gradle-JVM compatibility data contains Java 25+, which the platform's
  // JavaVersion parser doesn't know yet (JetBrains issue MPS-38662, fixed in
  // newer platforms). Remove the persisted sandbox state before each run so
  // the IDE starts with a clean default state instead.
  matching { it.name == "runIde" || it.name == "runIdeForUiTests" || it.name == "runIdeForUiTestsDe" }.configureEach {
    val sandboxDir = layout.buildDirectory.dir("idea-sandbox")
    doFirst {
      // Delete the entire config directory to ensure no stale state persists.
      // The IDE will recreate it with fresh defaults on startup.
      sandboxDir.get().asFile
        .walkTopDown()
        .filter { it.isDirectory && it.name.startsWith("config") }
        .forEach { it.deleteRecursively() }
    }
  }
}

// Sample project opened by runIdeForUiTests and analyzed by the UI tests.
val uiTestSampleProject = layout.projectDirectory.dir("src/uiTest/testData/plantarch-sample")

intellijPlatformTesting {
  runIde {
    // Robot-server port + privacy/consent auto-accept, shared by both sandbox
    // variants (fresh instance per task — argument providers are not shared).
    fun sandboxIdeJvmArgs() =
      CommandLineArgumentProvider {
        listOf(
          "-Drobot-server.port=8082",
          "-Dide.mac.message.dialogs.as.sheets=false",
          "-Djb.privacy.policy.text=<!--999.999-->",
          "-Djb.consents.confirmation.enabled=false",
        )
      }

    register("runIdeForUiTests") {
      task {
        jvmArgumentProviders += sandboxIdeJvmArgs()
        // Open the sample project directly on startup (RunIdeTask extends
        // JavaExec, so program args are forwarded to the IDE main class).
        args(uiTestSampleProject.asFile.absolutePath)
      }

      plugins { robotServerPlugin() }
    }

    // German-locale variant for manual i18n checks. As a registered runIde
    // task it gets its own isolated sandbox (config/plugins/system/log dirs
    // suffixed _runIdeForUiTestsDe), so the DE stub and selectedLocale=de
    // never leak into the sandbox the robot UI tests use — those expect
    // English action texts. See enableDeLocaleForUiTests below.
    register("runIdeForUiTestsDe") {
      task {
        jvmArgumentProviders += sandboxIdeJvmArgs()
        args(uiTestSampleProject.asFile.absolutePath)
      }

      plugins { robotServerPlugin() }
    }
  }
}

// IDEA Community ships no German language pack, so "Deutsch" never appears in
// the Language & Region settings and DynamicBundle — hence all plugin i18n
// strings, including the action texts resolved via the action.<id>.text
// convention from <resource-bundle> — stays on English. `runIdeForUiTestsDe`
// therefore starts an isolated sandbox IDE with a minimal languageBundle stub
// and selectedLocale=de preinstalled (enableDeLocaleForUiTests below). The
// sandbox directories are read from the RunIdeTask itself
// (sandboxPluginsDirectory/sandboxConfigDirectory), so this keeps working when
// IPGP moves the sandbox root — it did in 2.20: build/idea-sandbox became
// .intellijPlatform/sandbox/<project>/<product>/ with per-task suffixes.
val enableDeLocaleForUiTests by tasks.registering {
  group = "intellij platform"
  description =
    "Installs a German languageBundle stub and selects locale 'de' in the runIdeForUiTestsDe sandbox."
  dependsOn("prepareSandbox_runIdeForUiTestsDe")
  val deRunIde = tasks.named("runIdeForUiTestsDe", RunIdeTask::class)
  doLast {
    val runTask = deRunIde.get()
    val pluginsDir = runTask.sandboxPluginsDirectory.get().asFile
    val configDir = runTask.sandboxConfigDirectory.get().asFile
    logger.lifecycle("DE sandbox plugins: $pluginsDir")
    logger.lifecycle("DE sandbox config:  $configDir")
    // 1) languageBundle stub: LocalizationUtil.getLocale() silently falls
    //    back to English when no plugin registers a languageBundle EP for the
    //    selected locale, so selectedLocale=de alone would not stick.
    val stubJar = File(pluginsDir, "localization-de-stub/lib/localization-de-stub.jar")
    stubJar.parentFile.mkdirs()
    ZipOutputStream(stubJar.outputStream()).use { zip ->
      zip.putNextEntry(ZipEntry("META-INF/plugin.xml"))
      zip.write(
        """
          <idea-plugin>
            <id>localization.de.stub</id>
            <name>German Locale Test Stub</name>
            <version>1.0</version>
            <idea-version since-build="242"/>
            <category>IDE Localization</category>
            <vendor>plantarch-intellij-plugin (local test stub)</vendor>
            <description>Test-only stub that registers a German languageBundle so the sandbox IDE can run with locale de.</description>
            <depends>com.intellij.modules.platform</depends>
            <extensions defaultExtensionNs="com.intellij">
              <languageBundle locale="de" displayName="Deutsch"/>
            </extensions>
          </idea-plugin>
          """
          .trimIndent().toByteArray(Charsets.UTF_8)
      )
      zip.closeEntry()
    }
    // 2) Persisted locale state: LocalizationStateService stores its state in
    //    <config>/options/ide.general.xml.
    val ideGeneralXml = File(configDir, "options/ide.general.xml")
    ideGeneralXml.parentFile.mkdirs()
    val componentRegex =
      Regex("""<component name="LocalizationStateService">[\s\S]*?</component>""")
    val stateComponent =
      """<component name="LocalizationStateService">
    <option name="selectedLocale" value="de" />
  </component>"""
    val content =
      if (ideGeneralXml.exists()) ideGeneralXml.readText()
      else "<application>\n</application>\n"
    val updated =
      when {
        componentRegex.containsMatchIn(content) ->
          componentRegex.replace(content, stateComponent)

        content.contains("</application>") ->
          content.replace("</application>", "  $stateComponent\n</application>")
        // Fresh sandbox: the IDE may not have written the file yet, and an
        // existing self-closing <application/> has no end tag to insert into.
        content.contains("<application/>") ->
          content.replace(
            "<application/>", "<application>\n  $stateComponent\n</application>"
          )

        else -> error("Cannot insert LocalizationStateService into $ideGeneralXml: $content")
      }
    ideGeneralXml.writeText(updated)
  }
}

tasks.named("runIdeForUiTestsDe") { dependsOn(enableDeLocaleForUiTests) }

// --- UI tests (remote robot) -------------------------------------------------
// The uiTest source set drives the sandbox IDE started by runIdeForUiTests.
// It is intentionally NOT wired into `check`/`build`: the tests need a running
// IDE with the robot-server plugin. Start everything via
// scripts/run-ui-tests.sh, or run `runIdeForUiTests` manually and then `uiTest`.
val uiTestSourceSet = sourceSets.create("uiTest")

tasks.register<Test>("uiTest") {
  description =
    "Runs the remote-robot UI tests against a running IDE (start it with runIdeForUiTests or scripts/run-ui-tests.sh)."
  group = "verification"
  testClassesDirs = uiTestSourceSet.output.classesDirs
  classpath = uiTestSourceSet.runtimeClasspath
  useJUnitPlatform()
  jvmArgs(
    // Gson must reflect into java.lang.Throwable (ExecuteResponse.exception)
    // to build its type adapter; the Java 17+ module system blocks that
    // without an explicit --add-opens ("Unable to create converter ...").
    "--add-opens=java.base/java.lang=ALL-UNNAMED",
    "--add-opens=java.base/java.util=ALL-UNNAMED",
  )
  systemProperty(
    "robotUrl",
    providers.gradleProperty("robotUrl").getOrElse("http://127.0.0.1:8082")
  )
  systemProperty(
    "uiTest.screenshotDir",
    layout.buildDirectory.dir("ui-test-screenshots").get().asFile.absolutePath
  )
}

dependencies {
  // Main resources provide the localized action texts for Find Action in UI tests.
  "uiTestImplementation"(sourceSets.main.get().output)
  "uiTestImplementation"("com.intellij.remoterobot:remote-robot:0.11.23")
  "uiTestImplementation"("com.intellij.remoterobot:remote-fixtures:0.11.23")
  // RemoteRobot's constructor default parameter references OkHttpClient, which
  // remote-robot declares as non-transitive.
  "uiTestImplementation"("com.squareup.okhttp3:okhttp:5.5.1")
  // kotlin.stdlib.default.dependency=false, so declare it explicitly for uiTest.
  "uiTestImplementation"("org.jetbrains.kotlin:kotlin-stdlib:2.0.21")
  "uiTestImplementation"("org.junit.jupiter:junit-jupiter:5.11.4")
  "uiTestRuntimeOnly"("org.junit.platform:junit-platform-launcher:1.11.4")
}

sonarqube {
  properties {
    property("sonar.projectKey", "mrdolch:MrDolch_plantarch-intellij-plugin")
    property("sonar.branch.name", "main") // Setze hier den Branch-Namen
  }
}

// Doc-Bilder: rendert die Dependency-Diagramme des Plugins selbst (aus den
// kompilierten Klassen, echte Asm.renderDiagram-Pipeline) als SVG plus
// PUML-Quelle (ohne State-Block) nach docs/images — aktuell die beiden
// Feature-Bilder (Libraries + Members). PNG bewusst nicht: gerastertes Text
// ist fontabhaengig und liesse die Bilder zwischen Umgebungen altern.
// Laeuft als Teil von `build` und explizit per `./gradlew docsImages`.
val docsImages by tasks.registering(JavaExec::class) {
  group = "documentation"
  description = "Renders the plugin's own dependency diagrams into docs/images (SVG+PUML)."
  dependsOn(tasks.named("testClasses"))
  classpath = sourceSets["test"].runtimeClasspath
  mainClass.set("com.github.mrdolch.plantarchintellijplugin.docs.DocsImagesGenerator")
  val librariesFile = layout.buildDirectory.file("docs-images/libraries.txt")
  doFirst {
    // Externe Libraries (Compile-Classpath: Platform-Jars + Third-Party,
    // ein Jar pro Zeile) für das Libraries-Feature-Bild.
    librariesFile.get().asFile.parentFile.mkdirs()
    librariesFile.get().asFile.writeText(
      sourceSets["main"].compileClasspath.files
        .filter { it.isFile && it.name.endsWith(".jar") }
        .joinToString("\n"))
  }
  args(
    layout.projectDirectory.dir("docs/images").asFile.absolutePath,
    layout.buildDirectory.dir("classes/kotlin/main").get().asFile.absolutePath,
    librariesFile.get().asFile.absolutePath,
  )
}

tasks.named("build") { dependsOn(docsImages) }

// Level-0-Doc-Bild: rendert das Level-0 System-Context-Diagramm des Plugins selbst (aus den
// kompilierten Klassen + Dependencies, echte Level-0-Collector-Pipeline) als SVG plus PUML-Quelle
// nach docs/images. Laeuft als Teil von `build` und explizit per `./gradlew level0DocImages`.
val level0DocImages by tasks.registering(JavaExec::class) {
  group = "documentation"
  description = "Renders the plugin's own Level-0 system-context diagram into docs/images."
  dependsOn(tasks.named("testClasses"))
  classpath = sourceSets["test"].runtimeClasspath
  mainClass.set("com.github.mrdolch.plantarchintellijplugin.docs.Level0DocImageGenerator")
  val librariesFile = layout.buildDirectory.file("level0-doc-images/libraries.txt")
  doFirst {
    librariesFile.get().asFile.parentFile.mkdirs()
    librariesFile.get().asFile.writeText(
      sourceSets["main"].compileClasspath.files
        .filter { it.isFile && it.name.endsWith(".jar") }
        .joinToString("\n"))
  }
  args(
    layout.projectDirectory.dir("docs/images").asFile.absolutePath,
    layout.buildDirectory.dir("classes/kotlin/main").get().asFile.absolutePath,
    layout.projectDirectory.asFile.absolutePath,
    librariesFile.get().asFile.absolutePath,
  )
}

tasks.named("build") { dependsOn(level0DocImages) }

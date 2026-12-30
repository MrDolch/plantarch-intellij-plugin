package com.github.mrdolch.plantarchintellijplugin.uitest

import com.intellij.remoterobot.RemoteRobot
import com.intellij.remoterobot.fixtures.CommonContainerFixture
import com.intellij.remoterobot.fixtures.JButtonFixture
import com.intellij.remoterobot.search.locators.byXpath
import com.intellij.remoterobot.stepsProcessing.step
import com.intellij.remoterobot.utils.keyboard
import com.intellij.remoterobot.utils.waitFor
import com.intellij.remoterobot.utils.waitForIgnoringError
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Timeout
import java.awt.event.KeyEvent
import java.io.File
import java.time.Duration.ofSeconds
import java.time.Duration.ofMinutes
import java.util.ResourceBundle
import javax.imageio.ImageIO

/**
 * End-to-end UI test for the PlantArch diagram editor.
 *
 * Prerequisites:
 *  - a sandbox IDE with the robot-server plugin is running on port 8082
 *    (started by `scripts/run-ui-tests.sh` or manually via `runIdeForUiTests`),
 *  - the IDE was started with the sample project
 *    (src/uiTest/testData/plantarch-sample) — `runIdeForUiTests` passes it
 *    as a program argument automatically.
 *
 * The test drives the UI the way a user would:
 *  1. open DemoApp.java via "Go to Class" (Ctrl+Shift+N),
 *  2. trigger the "Render PlantArch Diagram" action via "Find Action"
 *     (Ctrl+Shift+A) — with an editor open, the action uses the editor's
 *     class directly and no class-chooser dialog appears,
 *  3. wait until the plugin overwrites its "Compiling..." placeholder in the
 *     temporary diagram file with the rendered PlantUML,
 *  4. verify the rendered diagram contains the analyzed classes.
 *
 * Every step is documented with a screenshot in build/ui-test-screenshots/.
 */
@Timeout(20 * 60) // seconds — generous: first run includes Gradle sync + indexing
class PlantArchDiagramUiTest {

  private val robot = RemoteRobot(System.getProperty("robotUrl", "http://127.0.0.1:8082"))

  private val screenshotDir =
      File(System.getProperty("uiTest.screenshotDir", "build/ui-test-screenshots"))

  // The plugin writes its diagram via File.createTempFile("dependency-diagram-",
  // ".plantarch") into the IDE's temp dir — the random suffix is unknown, so
  // we scan the temp dirs for matching files instead of guessing one exact
  // name. (Constants duplicated from DiagramEditorProvider so that uiTest
  // stays free of the plugin's classpath, which would drag in the whole
  // IntelliJ platform.)
  private val diagramFilePattern = Regex("dependency-diagram-.*\\.plantarch")

  private val initialPlaceholderMarker = "title Compiling... Analyzing..."

  // Verified against the robot-server hierarchy dump of the trust dialog.
  private val trustButtonXpath = "//div[@class='JButton' and @accessiblename='Trust Project']"
  private val mainFrameXpath = "//div[@class='IdeFrameImpl']"

  private var shotCounter = 0

  @Test
  fun `render diagram of sample project`() {
    // 1. The robot-server must answer (IDE is up and the plugin loaded).
    //    NOTE: use runJs, not callJs — callJs prefixes the script with
    //    "const global = global;" which the 0.11.23 server rejects
    //    ("redeclaration of var global"), and its response carries no
    //    result field (deserialize()!! would NPE).
    step("waiting for robot-server") {
      val deadline = System.currentTimeMillis() + ofMinutes(2).toMillis()
      var lastError: String? = null
      while (System.currentTimeMillis() < deadline) {
        val result = runCatching { robot.runJs("'ping'") }
        if (result.isSuccess) return@step
        lastError =
            result.exceptionOrNull()?.let { "${it::class.java.name}: ${it.message}" } ?: "unknown"
        println("[uiTest] robot-server ping failed: $lastError")
        Thread.sleep(ofSeconds(2).toMillis())
      }
      error("robot-server not reachable: $lastError")
    }
    capture("ide-ready")

    // 2. Wait until the project is ready. If the "Trust and Open Project"
    //    dialog blocks startup, click "Trust Project" (the script also
    //    pre-trusts the sample project in trusted-paths.xml).
    step("waiting for project ready") {
      awaitProjectReady()
    }
    capture("project-frame")

    // 3. Give Gradle sync/indexing a chance to finish. The retry loop below
    //    covers the rest: if the class is not found yet, the cycle is repeated.
    Thread.sleep(ofSeconds(20).toMillis())

    // 4. Trigger the action. With DemoApp.java open in an editor the action
    //    uses the editor's class directly — no class-chooser dialog.
    //    The sample project's Gradle import needs a few minutes after the
    //    project opens; until then the diagram renders empty (classPaths: []).
    //    So we keep re-triggering within a global time budget until one
    //    attempt produces the fully rendered diagram.
    var rendered: String? = null
    val diagramsBefore = diagramTempFiles().map { it.absolutePath }.toSet()
    val triggerDeadline = System.currentTimeMillis() + ofMinutes(12).toMillis()
    var attempt = 0
    while (rendered == null && System.currentTimeMillis() < triggerDeadline) {
      attempt++
      println("[uiTest] action attempt $attempt")
      openDemoAppInEditor()
      triggerRenderAction()

      // Per-attempt budget: enough for compile+render of the small sample,
      // short enough to re-trigger promptly while the Gradle import runs.
      rendered =
          runCatching { awaitRenderedDiagram(ofMinutes(2), diagramsBefore) }.getOrNull()
      if (rendered != null) break

      // Nothing usable yet (e.g. Gradle import still running → the
      // diagram renders empty): close stray dialogs/popups and retry.
      println("[uiTest] attempt $attempt did not produce a rendered diagram, retrying")
      capture("attempt-$attempt-failed")
      robot.keyboard { escape() }
      Thread.sleep(ofSeconds(3).toMillis())
    }

    // 5. Verify the rendered diagram.
    val content =
        checkNotNull(rendered) { "diagram was not rendered within 12 minutes ($attempt attempts)" }
    assertTrue(
        content.contains("DemoApp"),
        "rendered diagram does not mention DemoApp:\n$content")
    assertTrue(
        content.contains("DemoService"),
        "rendered diagram does not mention DemoService:\n$content")

    // Evidence: keep the rendered PlantUML next to the screenshots.
    File(screenshotDir, "rendered-diagram.plantarch").writeText(content)
    capture("diagram-rendered")
    println("[uiTest] SUCCESS — rendered diagram:\n$content")
  }

  /**
   * Waits until the main frame of the opened project appears. If the
   * "Trust and Open Project" dialog blocks startup, clicks "Trust Project"
   * (accessiblename verified against the robot-server hierarchy dump).
   */
  private fun awaitProjectReady() {
    val deadline = System.currentTimeMillis() + ofMinutes(3).toMillis()
    var trustHandled = false
    while (System.currentTimeMillis() < deadline) {
      if (!trustHandled) {
        val trustButtons =
            robot.findAll(JButtonFixture::class.java, byXpath(trustButtonXpath))
        if (trustButtons.isNotEmpty()) {
          println("[uiTest] trust dialog detected - clicking 'Trust Project'")
          capture("trust-dialog")
          trustButtons.first().click()
          trustHandled = true
          Thread.sleep(ofSeconds(3).toMillis())
          continue
        }
      }
      if (robot.findAll<CommonContainerFixture>(byXpath(mainFrameXpath)).isNotEmpty()) {
        return
      }
      Thread.sleep(ofSeconds(3).toMillis())
    }
    error("project main frame did not appear within 3 minutes")
  }

  /** Opens DemoApp.java via "Go to Class" (Ctrl+Shift+N, typed, Enter). */
  private fun openDemoAppInEditor() {
    step("opening DemoApp.java") {
      robot.keyboard {
        hotKey(KeyEvent.VK_CONTROL, KeyEvent.VK_SHIFT, KeyEvent.VK_N)
        Thread.sleep(ofSeconds(2).toMillis())
        enterText("DemoApp", 30)
        Thread.sleep(ofSeconds(2).toMillis())
        enter()
      }
      Thread.sleep(ofSeconds(3).toMillis())
    }
  }

  /** Triggers the plugin action via "Find Action" (Ctrl+Shift+A). */
  private fun triggerRenderAction() {
    val actionText =
        ResourceBundle.getBundle("messages.i18n").getString("action.PlantArch.ShowDiagram.text")
    step("triggering $actionText") {
      robot.keyboard {
        hotKey(KeyEvent.VK_CONTROL, KeyEvent.VK_SHIFT, KeyEvent.VK_A)
        Thread.sleep(ofSeconds(2).toMillis())
        enterText(actionText, 30)
        Thread.sleep(ofSeconds(2).toMillis())
        enter()
      }
    }
  }

  /**
   * Temp directories the diagram file may live in. The IDE writes it via
   * [java.io.File.createTempFile] into its own java.io.tmpdir, which is not
   * necessarily the test JVM's tmpdir — so check the usual suspects.
   */
  private fun diagramTempDirs(): List<File> =
      listOfNotNull(System.getProperty("java.io.tmpdir")?.let(::File), File("/tmp"))
          .distinctBy { it.absolutePath }

  /** All diagram temp files currently present in the candidate temp dirs. */
  private fun diagramTempFiles(): List<File> =
      diagramTempDirs()
          .flatMap { dir ->
            runCatching {
                dir.listFiles()?.filter { it.name.matches(diagramFilePattern) }?.toList()
                    ?: emptyList()
              }
              .getOrNull()
              ?: emptyList()
          }

  /**
   * Waits until one of the plugin's NEW diagram temp files (i.e. not present
   * in [diagramsBefore], so leftovers from earlier runs are ignored) contains
   * the fully rendered PlantUML.
   *
   * Counts as rendered only when the "Compiling..." placeholder is gone AND
   * the file mentions DemoService. An empty diagram (the sample project's
   * Gradle import not finished yet → classPaths: [] → no classes rendered)
   * must NOT pass. If the NEWEST file is a complete-but-empty diagram it will
   * never gain DemoService, so we fail fast and let the caller re-trigger the
   * action instead of burning the whole timeout on a dead file.
   */
  private fun awaitRenderedDiagram(
      timeout: java.time.Duration,
      diagramsBefore: Set<String>,
  ): String {
    val deadline = System.currentTimeMillis() + timeout.toMillis()
    var lastInfo = "<no diagram file yet>"
    while (System.currentTimeMillis() < deadline) {
      val candidates =
          diagramTempFiles()
              .filter { it.absolutePath !in diagramsBefore }
              .sortedByDescending { it.lastModified() }

      // Any rendered file (from this or an earlier attempt) is a success.
      for (file in candidates) {
        val content = runCatching { file.readText() }.getOrNull() ?: continue
        if (!content.contains(initialPlaceholderMarker) && content.contains("DemoService")) {
          println("[uiTest] rendered diagram found: ${file.absolutePath} (${content.length} chars)")
          return content
        }
      }

      // Nothing rendered yet. Fail fast only on the newest file: if it is a
      // complete diagram without DemoService, the Gradle import wasn't ready
      // when the action ran and this file is final — re-triggering is the only
      // way forward. Older placeholder files are left to finish.
      val newest = candidates.firstOrNull()
      if (newest != null) {
        val content = runCatching { newest.readText() }.getOrNull()
        if (content != null &&
            !content.contains(initialPlaceholderMarker) &&
            !content.contains("DemoService") &&
            content.contains("@enduml")
        ) {
          error("diagram rendered empty (classPaths not ready): ${newest.absolutePath}")
        }
        lastInfo = "${newest.name}: ${content?.length ?: "?"} chars"
      }
      Thread.sleep(2000)
    }
    error("diagram file not rendered in time; last state: $lastInfo")
  }

  /** Full-screen screenshot, numbered and named per step. */
  private fun capture(stepName: String): File {
    shotCounter++
    val file = File(screenshotDir, "%02d-%s.png".format(shotCounter, stepName))
    file.parentFile.mkdirs()
    ImageIO.write(robot.getScreenshot(), "png", file)
    println("[uiTest] screenshot: ${file.absolutePath}")
    return file
  }
}
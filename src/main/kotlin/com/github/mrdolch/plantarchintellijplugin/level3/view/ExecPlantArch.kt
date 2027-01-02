package com.github.mrdolch.plantarchintellijplugin.level3.view

import com.github.mrdolch.plantarchintellijplugin.I18n
import com.github.mrdolch.plantarchintellijplugin.asm.Asm
import com.github.mrdolch.plantarchintellijplugin.asm.ContainersCache
import com.github.mrdolch.plantarchintellijplugin.asm.DepKind
import com.github.mrdolch.plantarchintellijplugin.asm.MarkerClasses
import com.github.mrdolch.plantarchintellijplugin.asm.Parameters
import com.github.mrdolch.plantarchintellijplugin.asm.Result
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.compiler.CompilerManager
import com.intellij.openapi.compiler.CompilerMessageCategory
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.progress.Task
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.openapi.vfs.VirtualFileManager
import java.nio.file.Path
import java.util.concurrent.CompletableFuture
import java.util.concurrent.atomic.AtomicBoolean

object ExecPlantArch {

  /** Upper limit of compiler errors shown in the error diagram. */
  private const val MAX_REPORTED_ERRORS = 10

  object TaskLock {
    val isRunning = AtomicBoolean(false)
    val isWaiting = AtomicBoolean(false)

    @Volatile var pendingJob: Parameters? = null
  }

  fun runAnalyzerBackgroundTask(
    project: Project,
    optionPanelState: OptionPanelState,
    skipCompile: Boolean,
    onResult: (Result) -> Unit = {},
  ) {
    val asmParameters: Parameters = createRenderParameters(optionPanelState)
    if (!TaskLock.isRunning.compareAndSet(false, true)) {
      // Bereits laufend → Task nicht nochmal starten
      TaskLock.pendingJob = asmParameters
      TaskLock.isWaiting.set(true)
      return
    }

    ProgressManager.getInstance()
      .run(
        object : Task.Backgroundable(project, I18n.message("progress.running.analysis"), false) {
          override fun run(indicator: ProgressIndicator) {
            fun finish(result: Result) {
              indicator.text = I18n.message("progress.updating.ui")
              val plantuml =
                result.plantUml +
                  "\n${OptionPanelState.Companion.MARKER_STARTCONFIG}\n${optionPanelState.toYaml()}\n${OptionPanelState.Companion.MARKER_ENDCONFIG}"
              writeDiagram(plantuml, optionPanelState.targetPumlFile)
              onResult(result)
            }
            try {
              if (!skipCompile) {
                indicator.text = I18n.message("progress.compiling")
                val outcome = compileSynchronously(project)
                if (!outcome.success) {
                  NotificationGroupManager.getInstance()
                    .getNotificationGroup("PlantArch")
                    .createNotification(
                      I18n.message("notification.build.failed.title"),
                      I18n.message("notification.build.failed.text"),
                      NotificationType.ERROR,
                    )
                    .notify(project)
                  // Beim Build-Fehler kann die IDE automatisch zur fehlerhaften Klasse
                  // springen; den Diagramm-Editor wieder in den Fokus holen, damit der
                  // Nutzer beim Diagramm bleibt.
                  focusDiagramEditor(project, optionPanelState.targetPumlFile)
                }
              }

              if (!skipCompile) {
                // Nach einem Build können sich Klasseninhalte unter gleichen Pfaden geändert
                // haben; der Container-Index muss daher neu aufgebaut werden.
                ContainersCache.clear()
              }

              indicator.text = I18n.message("progress.analyzing.classes")
              val resultPlantuml = Asm.renderDiagram(asmParameters)

              finish(resultPlantuml)
            } finally {
              TaskLock.isRunning.set(false) // Task wieder freigeben
              // Falls ein weiterer Job inzwischen ansteht → sofort starten
              if (TaskLock.isWaiting.compareAndSet(true, false)) {
                TaskLock.pendingJob?.let {
                  TaskLock.pendingJob = null
                  runAnalyzerBackgroundTask(project, optionPanelState, true, onResult)
                }
              }
            }
          }
        },
      )
  }

  private fun writeDiagram(
    plantuml: String,
    diagramFilename: String,
  ) {
    val application = ApplicationManager.getApplication()
    val virtualFileManager = VirtualFileManager.getInstance()
    application.invokeLater {
      virtualFileManager.refreshAndFindFileByUrl("file://$diagramFilename")?.let {
        application.runWriteAction { VfsUtil.saveText(it, plantuml) }
      }
    }
  }

  private class CompileOutcome(val success: Boolean, val errorMessages: List<String>)

  private fun compileSynchronously(project: Project): CompileOutcome {
    val future = CompletableFuture<CompileOutcome>()
    ApplicationManager.getApplication().invokeLater {
      CompilerManager.getInstance(project).make { aborted, errors, _, context ->
        val messages =
          context
            ?.getMessages(CompilerMessageCategory.ERROR)
            .orEmpty()
            .mapNotNull { it.message?.takeIf { m -> m.isNotBlank() } }
            .take(MAX_REPORTED_ERRORS)
        future.complete(CompileOutcome(!aborted && errors == 0, messages))
      }
    }
    return future.get()
  }

  /**
   * Holt den Editor für das Diagramm-File in den Fokus. Nach einem Build-Fehler kann die IDE
   * automatisch zur fehlerhaften Klasse springen; damit der Nutzer beim Diagramm-Editor bleibt,
   * wird sein Tab wieder aktiviert.
   */
  private fun focusDiagramEditor(project: Project, diagramFilePath: String) {
    ApplicationManager.getApplication().invokeLater {
      if (project.isDisposed) return@invokeLater
      val file = LocalFileSystem.getInstance().findFileByPath(diagramFilePath) ?: return@invokeLater
      FileEditorManager.getInstance(project).openFile(file, true)
    }
  }

  fun createRenderParameters(optionPanelState: OptionPanelState): Parameters {
    val showArrows = optionPanelState.showDependencies
    return Parameters(
      title = optionPanelState.title,
      caption = optionPanelState.description,
      libraryPaths = optionPanelState.libraryPaths.map { Path.of(it) }.toSet(),
      classPaths = optionPanelState.classPaths.map { Path.of(it) }.toSet(),
      showPackages = optionPanelState.showPackages,
      showUseByMethodNames = optionPanelState.showUseByMethodNames,
      // Snapshot der veränderbaren Mengen: der Analyzer liest sie auf einem
      // Hintergrund-Thread, während der EDT sie per Klick mutieren kann (Data-Race).
      classesToAnalyze = optionPanelState.classesToAnalyze.toSet(),
      classesToHide = optionPanelState.classesToHide.toSet(),
      librariesToHide = optionPanelState.librariesToHide.toSet(),
      markerClasses = MarkerClasses(optionPanelState.markerClasses),
      targetPumlFile = optionPanelState.targetPumlFile,
      buildErrorTitle = I18n.message("diagram.build.error.bold"),
      buildErrorText = I18n.message("diagram.build.error.text"),
      showLibraries = optionPanelState.showLibraries,
      plantumlInlineOptions = optionPanelState.plamtumlInlineOptions,
      dependencyTypes =
        DepKind.entries
          .filter { it != DepKind.INSN_TYPE || showArrows.fieldType }
          .filter { it != DepKind.FIELD_TYPE || showArrows.fieldType }
          .filter { it != DepKind.FIELD_ACCESS || showArrows.methodCall }
          .filter { it != DepKind.METHOD_CALL || showArrows.methodCall }
          .filter { it != DepKind.METHOD_PARAM || showArrows.methodParameterType }
          .filter { it != DepKind.METHOD_RET || showArrows.methodReturnType }
          .filter { it != DepKind.IMPLEMENTS || showArrows.classInheritance }
          .filter { it != DepKind.EXTENDS || showArrows.classInheritance }
          .filter { it != DepKind.ANNOTATION || showArrows.classAnnotation }
          .filter { it != DepKind.GENERIC || showArrows.classGenericType }
          .toSet(),
    )
  }
}

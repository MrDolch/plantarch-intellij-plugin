package com.github.mrdolch.plantarchintellijplugin.app

import com.github.mrdolch.plantarchintellijplugin.I18n
import com.github.mrdolch.plantarchintellijplugin.diagram.view.Level0OptionPanelState
import com.github.mrdolch.plantarchintellijplugin.level0.Level0Configuration
import com.github.mrdolch.plantarchintellijplugin.level0.Level0DiagramGenerator
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.progress.Task
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VfsUtil
import java.io.File
import java.nio.file.Path
import java.nio.file.Paths

/** Generates the Level-0 system-boundary diagram and opens it in the PlantArch editor. */
class ActionShowLevel0Diagram : AnAction() {
  override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

  override fun actionPerformed(e: AnActionEvent) {
    val project = e.project ?: return
    ProgressManager.getInstance()
        .run(
            object : Task.Backgroundable(
                project,
                I18n.message("progress.generating.level0"),
                false,
            ) {
              override fun run(indicator: ProgressIndicator) {
                indicator.text = I18n.message("progress.generating.level0")
                val config =
                    Level0Configuration.load(
                        project.basePath?.let { Path.of(it) } ?: Path.of("")
                    )
                val target =
                    File.createTempFile("level-0-diagram-", ".plantarch").apply {
                      delete()
                      deleteOnExit()
                    }
                val state =
                    Level0OptionPanelState.createDefault(
                        projectName = project.name,
                        targetPlantarchFile = target.canonicalPath,
                        configuration = config,
                    )
                val puml = Level0DiagramGenerator().generate(project, state.toRenderOptions())
                val content = Level0OptionPanelState.buildPlantarchContent(puml, state)
                ApplicationManager.getApplication().invokeLater {
                  if (project.isDisposed) return@invokeLater
                  openDiagram(project, target.canonicalPath, content)
                }
              }
            }
        )
  }

  private fun openDiagram(project: Project, diagramFilename: String, content: String) {
    val path = Paths.get(diagramFilename)
    val parentPath = path.parent?.toString() ?: return
    val fileName = path.fileName.toString()

    WriteCommandAction.runWriteCommandAction(
        project,
        I18n.message("action.show.level0.diagram"),
        null,
        {
          val parentDir =
              VfsUtil.createDirectoryIfMissing(parentPath)
                  ?: error("Cannot create/find directory: $parentPath")
          val file = parentDir.findChild(fileName) ?: parentDir.createChildData(project, fileName)
          VfsUtil.saveText(file, content)
          FileEditorManager.getInstance(project).openFile(file, true)
        },
    )
  }
}

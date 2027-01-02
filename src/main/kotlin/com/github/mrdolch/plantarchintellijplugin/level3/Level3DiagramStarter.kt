package com.github.mrdolch.plantarchintellijplugin.level3

import com.github.mrdolch.plantarchintellijplugin.I18n
import com.github.mrdolch.plantarchintellijplugin.configuration.PersistConfigurationService
import com.github.mrdolch.plantarchintellijplugin.level3.view.DiagramEditor.Companion.initialPuml
import com.github.mrdolch.plantarchintellijplugin.level3.view.OptionPanelState
import com.github.mrdolch.plantarchintellijplugin.level3.view.OptionPanelState.Companion.MARKER_ENDCONFIG
import com.github.mrdolch.plantarchintellijplugin.level3.view.OptionPanelState.Companion.MARKER_STARTCONFIG
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.psi.PsiClassOwner
import com.intellij.psi.PsiDocumentManager
import java.nio.file.Paths

/**
 * Erzeugt für eine Klasse ein neues Level-3-Diagramm und öffnet es im Editor. Wird vom
 * [ActionStartNewDiagram] (Klasse aus Chooser oder aktuellem Editor) und vom Level-0-Viewer
 * (Rechts-Klick auf ein Interface) geteilt.
 */
object Level3DiagramStarter {
  fun currentClassName(project: Project): String? {
    val editor = FileEditorManager.getInstance(project).selectedTextEditor ?: return null
    val psiFile =
      PsiDocumentManager.getInstance(project).getPsiFile(editor.document) as? PsiClassOwner
        ?: return null
    return psiFile.classes.firstOrNull()?.qualifiedName
  }

  fun openForClass(project: Project, className: String) {
    val configuration = PersistConfigurationService.getInstance().state
    val options = OptionPanelState.createDefaultOptionPanelState(project, className, configuration)

    writeDiagramAndOpenEditor(
      project,
      "${initialPuml()}\n$MARKER_STARTCONFIG\n${options.toYaml()}$MARKER_ENDCONFIG\n",
      options.targetPumlFile,
    )
  }

  private fun writeDiagramAndOpenEditor(
    project: Project,
    plantuml: String,
    diagramFilename: String,
  ) {
    val path = Paths.get(diagramFilename)
    val parentPath = path.parent?.toString() ?: return
    val fileName = path.fileName.toString()

    WriteCommandAction.runWriteCommandAction(
      project,
      I18n.message("action.create.uml.diagram"),
      null,
      {
        val parentDir =
          VfsUtil.createDirectoryIfMissing(parentPath)
            ?: error("Cannot create/find directory: $parentPath")

        val file = parentDir.createChildData(project, fileName)

        VfsUtil.saveText(file, plantuml)
        FileEditorManager.getInstance(project).openFile(file, true)
      },
    )
  }
}

package com.github.mrdolch.plantarchintellijplugin.level3

import com.github.mrdolch.plantarchintellijplugin.I18n
import com.github.mrdolch.plantarchintellijplugin.diagram.utils.ProjectClassChooser
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.project.Project
import com.intellij.psi.PsiClassOwner
import com.intellij.psi.PsiDocumentManager

class ActionStartNewDiagram : AnAction() {

  override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

  override fun actionPerformed(e: AnActionEvent) {
    e.project?.let { project ->
      val className =
        tryGetClassName(project) ?: ProjectClassChooser.openProjectClassDialog(project)
      if (className == null) {
        NotificationGroupManager.getInstance()
          .getNotificationGroup("PlantArch")
          .createNotification(
            I18n.message("notification.cannot.start.diagram.title"),
            NotificationType.WARNING,
          )
          .notify(project)
        return
      }

      Level3DiagramStarter.openForClass(project, className)
    }
  }
}

private fun tryGetClassName(project: Project): String? {
  val editor = FileEditorManager.getInstance(project).selectedTextEditor ?: return null
  val psiFile =
    PsiDocumentManager.getInstance(project).getPsiFile(editor.document) as? PsiClassOwner
      ?: return null
  return psiFile.classes.firstOrNull()?.qualifiedName
}

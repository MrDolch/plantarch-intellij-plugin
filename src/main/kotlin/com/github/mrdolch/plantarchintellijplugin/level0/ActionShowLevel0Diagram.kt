package com.github.mrdolch.plantarchintellijplugin.level0

import com.intellij.openapi.actionSystem.ActionUpdateThread
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent

/** Generates the Level-0 system-boundary diagram and opens it in the PlantArch editor. */
class ActionShowLevel0Diagram : AnAction() {
  override fun getActionUpdateThread(): ActionUpdateThread = ActionUpdateThread.BGT

  override fun actionPerformed(e: AnActionEvent) {
    val project = e.project ?: return
    Level0DiagramStarter.renderAndOpen(project)
  }
}

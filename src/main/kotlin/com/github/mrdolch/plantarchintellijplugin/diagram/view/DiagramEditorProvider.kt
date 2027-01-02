package com.github.mrdolch.plantarchintellijplugin.diagram.view

import com.github.mrdolch.plantarchintellijplugin.level0.view.Level0DiagramEditor
import com.github.mrdolch.plantarchintellijplugin.level3.view.DiagramEditor
import com.intellij.openapi.fileEditor.FileEditor
import com.intellij.openapi.fileEditor.FileEditorPolicy
import com.intellij.openapi.fileEditor.FileEditorProvider
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile

class DiagramEditorProvider : FileEditorProvider, DumbAware {
  companion object {
    const val FILE_EXTENSION = "plantarch"
    const val FILE_PREFIX_DEPENDENCY_DIAGRAM = "dependency-diagram-"
    const val FILE_PREFIX_LEVEL0_DIAGRAM = "level-0-diagram-"
    private const val LEVEL0_STATE_KEY = "targetPlantarchFile:"
  }

  override fun accept(project: Project, file: VirtualFile) = file.extension == FILE_EXTENSION

  override fun createEditor(project: Project, file: VirtualFile): FileEditor =
    if (isLevel0Diagram(file)) Level0DiagramEditor(file) else DiagramEditor(file)

  private fun isLevel0Diagram(file: VirtualFile): Boolean =
    file.name.startsWith(FILE_PREFIX_LEVEL0_DIAGRAM) ||
      runCatching { String(file.contentsToByteArray()).contains(LEVEL0_STATE_KEY) }
        .getOrDefault(false)

  override fun getEditorTypeId(): String = "plantarch-diagram-editor"

  override fun getPolicy(): FileEditorPolicy = FileEditorPolicy.PLACE_BEFORE_DEFAULT_EDITOR
}

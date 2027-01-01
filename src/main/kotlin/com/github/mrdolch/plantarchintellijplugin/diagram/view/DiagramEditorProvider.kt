package com.github.mrdolch.plantarchintellijplugin.diagram.view

import com.github.mrdolch.plantarchintellijplugin.level0.view.Level0DiagramEditor
import com.github.mrdolch.plantarchintellijplugin.level3.view.DiagramEditor
import com.intellij.openapi.fileEditor.FileEditor
import com.intellij.openapi.fileEditor.FileEditorPolicy
import com.intellij.openapi.fileEditor.FileEditorProvider
import com.intellij.openapi.project.Project
import com.intellij.openapi.vfs.VirtualFile

class DiagramEditorProvider : FileEditorProvider {
  companion object {
    const val FILE_EXTENSION = "plantarch"
    const val FILE_PREFIX_DEPENDENCY_DIAGRAM = "dependency-diagram-"
    const val FILE_PREFIX_LEVEL0_DIAGRAM = "level-0-diagram-"
  }

  override fun accept(project: Project, file: VirtualFile) =
    file.extension == FILE_EXTENSION &&
      (file.name.startsWith(FILE_PREFIX_DEPENDENCY_DIAGRAM) ||
        file.name.startsWith(FILE_PREFIX_LEVEL0_DIAGRAM))

  override fun createEditor(project: Project, file: VirtualFile): FileEditor =
    if (file.name.startsWith(FILE_PREFIX_LEVEL0_DIAGRAM)) Level0DiagramEditor(file)
    else DiagramEditor(file)

  override fun getEditorTypeId(): String = "plantarch-diagram-editor"

  override fun getPolicy(): FileEditorPolicy = FileEditorPolicy.PLACE_BEFORE_DEFAULT_EDITOR
}

package com.github.mrdolch.plantarchintellijplugin.level0.view

import com.github.mrdolch.plantarchintellijplugin.I18n
import com.github.mrdolch.plantarchintellijplugin.configuration.Configuration
import com.github.mrdolch.plantarchintellijplugin.configuration.PersistConfigurationService
import com.github.mrdolch.plantarchintellijplugin.diagram.view.DragScrollPane
import com.github.mrdolch.plantarchintellijplugin.diagram.view.SideMenuToolWindowService
import com.github.mrdolch.plantarchintellijplugin.level0.Level0DiagramGenerator
import com.intellij.icons.AllIcons
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.fileEditor.FileEditor
import com.intellij.openapi.fileEditor.FileEditorState
import com.intellij.openapi.progress.ProgressIndicator
import com.intellij.openapi.progress.ProgressManager
import com.intellij.openapi.progress.Task
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.util.UserDataHolderBase
import com.intellij.openapi.vfs.VfsUtil
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import java.awt.FlowLayout
import java.beans.PropertyChangeListener
import javax.swing.JButton
import javax.swing.JCheckBox
import javax.swing.JComponent
import javax.swing.JPanel
import javax.swing.ScrollPaneConstants
import javax.swing.SwingConstants

class Level0DiagramEditor(private val diagramFile: VirtualFile) :
  UserDataHolderBase(), FileEditor, DumbAware {
  private val globalConfiguration: Configuration = PersistConfigurationService.getInstance().state
  private val state: Level0OptionPanelState
  private val project: Project
  private val optionPanel: Level0OptionPanel
  private val viewer: Level0ViewerPanel
  private val panel: JPanel
  private val disposable = Disposer.newDisposable()
  private val sideMenu: SideMenuToolWindowService

  init {
    val diagramContent = String(diagramFile.contentsToByteArray())
    state =
      Level0OptionPanelState.fromYaml(
        diagramContent
          .substringAfter(Level0OptionPanelState.MARKER_STARTCONFIG)
          .substringBefore(Level0OptionPanelState.MARKER_ENDCONFIG),
        globalConfiguration,
      )
    project =
      ProjectManager.getInstance().openProjects.firstOrNull { it.name == state.projectName }
        ?: ProjectManager.getInstance().defaultProject

    val autoRender = JCheckBox(I18n.message("editor.button.auto.render"), true)
    optionPanel =
      Level0OptionPanel(state, { if (autoRender.isSelected) renderDiagram() }, globalConfiguration)
    sideMenu = SideMenuToolWindowService.getInstance(project)
    sideMenu.register(this, optionPanel)

    val initialPuml =
      diagramContent.substringBefore(Level0OptionPanelState.MARKER_STARTCONFIG).ifBlank {
        "@startuml\n@enduml\n"
      }
    viewer =
      Level0ViewerPanel(initialPuml, project) {
        sideMenu.show(this@Level0DiagramEditor)
      }

    val refreshButton =
      JButton(I18n.message("editor.button.refresh")).apply {
        toolTipText = I18n.message("editor.button.refresh.tooltip")
        addActionListener { renderDiagram() }
      }

    val contextMenuButton =
      JButton(AllIcons.General.ArrowDown).apply {
        toolTipText = I18n.message("editor.button.context.menu.tooltip")
        accessibleContext.accessibleName = toolTipText
        addActionListener {
          viewer.showGeneralContextMenu(this, 0, height)
        }
      }

    panel =
      JPanel(BorderLayout()).apply {
        add(
          DragScrollPane(
              JPanel(FlowLayout(FlowLayout.LEFT)).apply {
                border = JBUI.Borders.emptyBottom(4)
                add(contextMenuButton)
                add(refreshButton)
                add(autoRender.apply { horizontalTextPosition = SwingConstants.LEFT })
              },
            )
            .apply { verticalScrollBarPolicy = ScrollPaneConstants.VERTICAL_SCROLLBAR_NEVER },
          BorderLayout.NORTH,
        )
        add(
          DragScrollPane(viewer).apply {
            border = JBUI.Borders.empty()
          },
          BorderLayout.CENTER,
        )
      }

    if (!diagramContent.contains(Level0OptionPanelState.MARKER_STARTCONFIG)) {
      renderDiagram()
    }
  }

  fun renderDiagram() {
    state.title = optionPanel.titleField.text
    state.caption = optionPanel.captionArea.text
    state.plantumlInlineOptions = optionPanel.stylesArea.text
    optionPanel.excludeFields.forEach { (id, field) ->
      if (field.text.isBlank()) state.collectorExcludes.remove(id)
      else state.collectorExcludes[id] = field.text
    }
    optionPanel.collectorCheckboxes.forEach { (id, checkbox) ->
      if (checkbox.isSelected) state.enabledCollectors.add(id)
      else state.enabledCollectors.remove(id)
    }
    val snapshot =
      state.copy(
        enabledCollectors = state.enabledCollectors.toMutableSet(),
        collectorExcludes = state.collectorExcludes.toMutableMap(),
      )
    val options = snapshot.toRenderOptions()
    ProgressManager.getInstance()
      .run(
        object :
          Task.Backgroundable(
            project,
            I18n.message("progress.generating.level0"),
            false,
          ) {
          override fun run(indicator: ProgressIndicator) {
            indicator.text = I18n.message("progress.generating.level0")
            val puml = Level0DiagramGenerator().generate(project, options)
            val content = Level0OptionPanelState.buildPlantarchContent(puml, snapshot)
            ApplicationManager.getApplication().invokeLater {
              if (project.isDisposed) return@invokeLater
              ApplicationManager.getApplication().runWriteAction {
                VfsUtil.saveText(diagramFile, content)
              }
              viewer.updatePanel(puml)
            }
          }
        },
      )
  }

  override fun getComponent(): JComponent = panel

  override fun getPreferredFocusedComponent(): JComponent? = null

  override fun getName(): String = I18n.message("level0.editor.name")

  override fun setState(state: FileEditorState) {}

  override fun isModified(): Boolean = false

  override fun isValid(): Boolean = true

  override fun addPropertyChangeListener(p0: PropertyChangeListener) {}

  override fun removePropertyChangeListener(p0: PropertyChangeListener) {}

  override fun dispose() {
    sideMenu.unregister(this)
    Disposer.dispose(disposable)
  }

  override fun getFile(): VirtualFile = diagramFile
}

package com.github.mrdolch.plantarchintellijplugin.level3.view

import com.github.mrdolch.plantarchintellijplugin.I18n
import com.github.mrdolch.plantarchintellijplugin.configuration.Configuration
import com.github.mrdolch.plantarchintellijplugin.configuration.PersistConfigurationService
import com.github.mrdolch.plantarchintellijplugin.diagram.view.DragScrollPane
import com.github.mrdolch.plantarchintellijplugin.diagram.view.SideMenuToolWindowService
import com.intellij.icons.AllIcons
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.fileEditor.FileEditor
import com.intellij.openapi.fileEditor.FileEditorState
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.util.SystemInfo
import com.intellij.openapi.util.UserDataHolderBase
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.vfs.readText
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import java.awt.FlowLayout
import java.awt.event.ActionEvent
import java.awt.event.InputEvent
import java.awt.event.KeyEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.beans.PropertyChangeListener
import javax.swing.*
import javax.swing.border.TitledBorder

class DiagramEditor(private val diagramFile: VirtualFile) :
  UserDataHolderBase(), FileEditor, DumbAware {
  companion object {
    fun initialPuml(): String =
      "@startuml\ntitle ${I18n.message("editor.initial.title")} \ncaption ${I18n.message("editor.initial.caption")}\n@enduml\n"
  }

  private val panel: JPanel
  private val globalConfiguration: Configuration = PersistConfigurationService.getInstance().state
  private val optionPanelState: OptionPanelState
  private lateinit var history: StateHistory
  private val optionPanel: OptionPanel
  private val pngViewerPanel: PngViewerPanel
  private val disposable = Disposer.newDisposable()
  private val sideMenu: SideMenuToolWindowService
  private val project: Project
  private val undoButton = JButton(I18n.message("editor.button.undo"))
  private val redoButton = JButton(I18n.message("editor.button.redo"))
  private var syncingUi = false

  init {
    val diagramContent = String(diagramFile.contentsToByteArray())
    optionPanelState = getOptionPanelState(diagramContent, globalConfiguration)
    project = getProjectByName(optionPanelState.projectName)
    history = StateHistory(optionPanelState)
    optionPanel =
      OptionPanel(
        optionPanelState,
        history,
        globals = globalConfiguration,
      ) {
        updateUndoRedoButtons()
        renderDiagram(skipCompile = false)
      }
    sideMenu = SideMenuToolWindowService.getInstance(project)
    sideMenu.register(this, optionPanel)

    val refreshButton =
      JButton(I18n.message("editor.button.refresh")).apply {
        toolTipText = I18n.message("editor.button.refresh.tooltip")
        addActionListener { renderDiagram(skipCompile = false) }
      }

    pngViewerPanel =
      PngViewerPanel(
        diagramFile.readText(),
        project,
        optionPanel,
        history,
        { undo() },
        { redo() },
        { sideMenu.show(this@DiagramEditor) },
      ) {
        renderDiagram(skipCompile = true)
      }

    if (diagramContent.startsWith(initialPuml())) {
      renderDiagram(skipCompile = false)
    } else {
      pngViewerPanel.updatePanel(
        diagramContent.substringBefore(OptionPanelState.MARKER_STARTCONFIG),
      )
    }

    val contextMenuButton =
      JButton(AllIcons.General.ArrowDown).apply {
        toolTipText = I18n.message("editor.button.context.menu.tooltip")
        accessibleContext.accessibleName = toolTipText
        addActionListener {
          pngViewerPanel.showGeneralContextMenu(this, 0, height)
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
                add(
                  undoButton.apply {
                    isEnabled = history.canUndo
                    addActionListener { undo() }
                  },
                )
                add(
                  redoButton.apply {
                    isEnabled = history.canRedo
                    addActionListener { redo() }
                  },
                )
              },
            )
            .apply { verticalScrollBarPolicy = ScrollPaneConstants.VERTICAL_SCROLLBAR_NEVER },
          BorderLayout.NORTH,
        )
        add(
          DragScrollPane(pngViewerPanel).apply {
            border = TitledBorder(I18n.message("editor.tab.dependency.diagram"))
          },
          BorderLayout.CENTER,
        )
      }
    panel.isFocusable = true
    pngViewerPanel.isFocusable = true
    pngViewerPanel.addMouseListener(
      object : MouseAdapter() {
        override fun mousePressed(e: MouseEvent) {
          pngViewerPanel.requestFocusInWindow()
        }
      },
    )
    installUndoRedoShortcuts()
  }

  private fun installUndoRedoShortcuts() {
    val modifier = if (SystemInfo.isMac) InputEvent.META_DOWN_MASK else InputEvent.CTRL_DOWN_MASK
    val inputMap = panel.getInputMap(JComponent.WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
    val actionMap = panel.actionMap
    inputMap.put(KeyStroke.getKeyStroke(KeyEvent.VK_Z, modifier), "plantarch.undo")
    actionMap.put(
      "plantarch.undo",
      object : AbstractAction() {
        override fun actionPerformed(e: ActionEvent?) = undo()
      },
    )
    val redoKeys = buildList {
      add(KeyStroke.getKeyStroke(KeyEvent.VK_Z, modifier or InputEvent.SHIFT_DOWN_MASK))
      if (!SystemInfo.isMac) add(KeyStroke.getKeyStroke(KeyEvent.VK_Y, modifier))
    }
    val redoAction =
      object : AbstractAction() {
        override fun actionPerformed(e: ActionEvent?) = redo()
      }
    redoKeys.forEachIndexed { index, keyStroke ->
      val key = "plantarch.redo.$index"
      inputMap.put(keyStroke, key)
      actionMap.put(key, redoAction)
    }
  }

  fun getProjectByName(projectName: String) =
    ProjectManager.getInstance().openProjects.firstOrNull { it.name == projectName }
      ?: ProjectManager.getInstance().defaultProject

  private fun getOptionPanelState(
    diagramContent: String,
    globals: Configuration,
  ): OptionPanelState =
    OptionPanelState.fromYaml(
      diagramContent
        .substringAfter(OptionPanelState.MARKER_STARTCONFIG)
        .substringBefore(OptionPanelState.MARKER_ENDCONFIG),
      globals,
    )

  private fun runOnEdt(modality: ModalityState = ModalityState.any(), action: () -> Unit) {
    val app = ApplicationManager.getApplication()
    if (app.isDispatchThread) action() else app.invokeLater(action, modality)
  }

  fun renderDiagram(skipCompile: Boolean) {
    // collect States from Panels
    history.mutate {
      optionPanelState.title = optionPanel.titleField.text
      optionPanelState.description = optionPanel.captionArea.text
      optionPanelState.plamtumlInlineOptions = optionPanel.stylesArea.text
    }
    ExecPlantArch.runAnalyzerBackgroundTask(project, optionPanelState, skipCompile) { result ->
      runOnEdt {
        optionPanel.markerClassesArea.text = optionPanelState.markerClasses.joinToString("\n")
        optionPanel.updateDisplayControls()
        optionPanelState.librariesDiscovered.addAll(result.containersInDiagram)
        optionPanelState.classesInDiagram.apply {
          clear()
          addAll(result.classesInDiagram)
        }
        updateUndoRedoButtons()

        pngViewerPanel.updatePanel(result.plantUml)
      }
    }
  }

  fun undo() {
    val restored = history.undo() ?: return
    applyState(restored)
  }

  fun redo() {
    val restored = history.redo() ?: return
    applyState(restored)
  }

  private fun applyState(restored: OptionPanelState) {
    syncingUi = true
    try {
      with(optionPanelState) {
        title = restored.title
        description = restored.description
        plamtumlInlineOptions = restored.plamtumlInlineOptions
        showPackages = restored.showPackages
        showUseByMethodNames = restored.showUseByMethodNames
        showLibraries = restored.showLibraries
        showDependencies = restored.showDependencies
        classesToAnalyze.clear()
        classesToAnalyze.addAll(restored.classesToAnalyze)
        classesToHide.clear()
        classesToHide.addAll(restored.classesToHide)
        librariesToHide.clear()
        librariesToHide.addAll(restored.librariesToHide)
        markerClasses.clear()
        markerClasses.addAll(restored.markerClasses)
        overriddenSettings = restored.overriddenSettings?.toMutableSet()
        // classesInDiagram und librariesDiscovered sind Render-Ergebnisse
        // und bleiben auf dem aktuellen Stand
      }
      syncUiFromState()
    } finally {
      syncingUi = false
    }
    renderDiagram(skipCompile = true)
    updateUndoRedoButtons()
  }

  private fun syncUiFromState() {
    optionPanel.titleField.text = optionPanelState.title
    optionPanel.captionArea.text = optionPanelState.description
    optionPanel.stylesArea.text = optionPanelState.plamtumlInlineOptions
    optionPanel.markerClassesArea.text = optionPanelState.markerClasses.joinToString("\n")
    optionPanel.updateDisplayControls()
    optionPanel.syncOverrideControls()
  }

  private fun updateUndoRedoButtons() {
    undoButton.isEnabled = history.canUndo
    redoButton.isEnabled = history.canRedo
  }

  override fun getComponent(): JComponent = panel

  override fun getPreferredFocusedComponent(): JComponent? = panel

  override fun getName(): String = I18n.message("editor.name")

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

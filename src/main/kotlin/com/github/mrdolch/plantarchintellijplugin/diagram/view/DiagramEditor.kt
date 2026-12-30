package com.github.mrdolch.plantarchintellijplugin.diagram.view

import com.github.mrdolch.plantarchintellijplugin.I18n
import com.github.mrdolch.plantarchintellijplugin.asm.Containers
import com.github.mrdolch.plantarchintellijplugin.asm.ShowPackages
import com.github.mrdolch.plantarchintellijplugin.asm.UseByMethodNames
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.application.ModalityState
import com.intellij.openapi.fileEditor.FileEditor
import com.intellij.openapi.fileEditor.FileEditorState
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.ProjectManager
import com.intellij.openapi.ui.ComboBox
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.util.UserDataHolderBase
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.openapi.vfs.readText
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import java.awt.FlowLayout
import java.beans.PropertyChangeListener
import javax.swing.*
import javax.swing.border.TitledBorder

class DiagramEditor(private val diagramFile: VirtualFile) : UserDataHolderBase(), FileEditor {
  companion object {
    fun initialPuml(): String =
        "@startuml\ntitle ${I18n.message("editor.initial.title")} \ncaption ${I18n.message("editor.initial.caption")}\n@enduml\n"
  }

  private val panel: JPanel
  private val optionPanelState: OptionPanelState
  private lateinit var history: StateHistory
  private val optionPanel: OptionPanel
  private val pngViewerPanel: PngViewerPanel
  private val disposable = Disposer.newDisposable()
  private val project: Project
  private val undoButton = JButton(I18n.message("editor.button.undo"))
  private val redoButton = JButton(I18n.message("editor.button.redo"))
  private var syncingUi = false

  private val showMethodNamesDropdown: ComboBox<UseByMethodNames>
  private val showPackagesDropdown: ComboBox<ShowPackages>
  private val showLibraries: JCheckBox

  init {
    val diagramContent = String(diagramFile.contentsToByteArray())
    optionPanelState = getOptionPanelState(diagramContent)
    project = getProjectByName(optionPanelState.projectName)
    history = StateHistory(optionPanelState)
    optionPanel = OptionPanel(optionPanelState, history) { renderDiagram(true) }

    val autoRender = JCheckBox(I18n.message("editor.button.auto.render"), true)
    fun onChange() {
      if (autoRender.isSelected) renderDiagram(true)
    }
    val compileNowButton =
        JButton(I18n.message("editor.button.clear.cache")).apply { addActionListener {
          renderDiagram(false) }
        }
    val renderNowButton =
        JButton(I18n.message("editor.button.render.now")).apply { addActionListener { onChange() } }

    showMethodNamesDropdown =
        ComboBox(UseByMethodNames.entries.toTypedArray()).apply {
          selectedItem = optionPanelState.showUseByMethodNames
          addItemListener {
            if (syncingUi) return@addItemListener
            if (
                history.mutate {
                  optionPanelState.showUseByMethodNames = selectedItem as UseByMethodNames
                }
            )
                onChange()
          }
        }
    showPackagesDropdown =
        ComboBox(ShowPackages.entries.toTypedArray()).apply {
          selectedItem = optionPanelState.showPackages
          addItemListener {
            if (syncingUi) return@addItemListener
            if (history.mutate { optionPanelState.showPackages = selectedItem as ShowPackages })
                onChange()
          }
        }
    showLibraries =
        JCheckBox(I18n.message("editor.checkbox.show.libraries"), optionPanelState.showLibraries).apply {
          addActionListener {
            if (syncingUi) return@addActionListener
            if (history.mutate { optionPanelState.showLibraries = isSelected }) onChange()
          }
        }

    pngViewerPanel =
        PngViewerPanel(
            diagramFile.readText(),
            project,
            optionPanel,
            history,
            { undo() },
            { redo() },
        ) { renderDiagram(true) }

    if (diagramContent.startsWith(initialPuml())) {
      renderDiagram(false)
    } else {
      pngViewerPanel.updatePanel(
          diagramContent.substringBefore(OptionPanelState.MARKER_STARTCONFIG)
      )
    }

    panel =
        JPanel(BorderLayout()).apply {
          val left =
              DragScrollPane(optionPanel).apply {
                isVisible = false
                horizontalScrollBarPolicy = ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER
              }
          add(left, BorderLayout.WEST)
          add(
              DragScrollPane(
                      JPanel(FlowLayout(FlowLayout.LEFT)).apply {
                        border = JBUI.Borders.emptyBottom(4)
                        add(
                            JButton(I18n.message("editor.button.side.menu")).apply {
                              addActionListener { left.isVisible = !left.isVisible }
                            }
                        )
                        add(compileNowButton)
                        add(renderNowButton)
                        add(
                            undoButton.apply {
                              isEnabled = history.canUndo
                              addActionListener { undo() }
                            }
                        )
                        add(
                            redoButton.apply {
                              isEnabled = history.canRedo
                              addActionListener { redo() }
                            }
                        )
                        add(autoRender.apply { horizontalTextPosition = SwingConstants.LEFT })
                        add(JLabel(I18n.message("editor.label.show.methods")))
                        add(showMethodNamesDropdown)
                        add(JLabel(I18n.message("editor.label.show.packages")))
                        add(showPackagesDropdown)
                        add(showLibraries.apply { horizontalTextPosition = SwingConstants.LEFT })
                      }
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
  }

  fun getProjectByName(projectName: String) =
      ProjectManager.getInstance().openProjects.firstOrNull { it.name == projectName }
          ?: ProjectManager.getInstance().defaultProject

  private fun getOptionPanelState(diagramContent: String): OptionPanelState =
      OptionPanelState.fromYaml(
          diagramContent
              .substringAfter(OptionPanelState.MARKER_STARTCONFIG)
              .substringBefore(OptionPanelState.MARKER_ENDCONFIG)
      )

  private fun runOnEdt(modality: ModalityState = ModalityState.any(), action: () -> Unit) {
    val app = ApplicationManager.getApplication()
    if (app.isDispatchThread) action() else app.invokeLater(action, modality)
  }

  fun renderDiagram(isUpdate: Boolean) {
    if (isUpdate) {
      // collect States from Panels
      history.mutate {
        optionPanelState.title = optionPanel.titleField.text
        optionPanelState.description = optionPanel.captionArea.text
        optionPanelState.plamtumlInlineOptions = optionPanel.stylesArea.text
      }
    }
    ExecPlantArch.runAnalyzerBackgroundTask(project, optionPanelState, isUpdate) { result ->
      runOnEdt {
        optionPanel.markerClassesArea.text = optionPanelState.markerClasses.joinToString("\n")
        showLibraries.isSelected = optionPanelState.showLibraries
        optionPanelState.librariesDiscovered.addAll(result.containersInDiagram)
        optionPanelState.classesInDiagram.apply {
          clear()
          addAll(result.classesInDiagram)
        }
        showPackagesDropdown.selectedItem = optionPanelState.showPackages
        showMethodNamesDropdown.selectedItem = optionPanelState.showUseByMethodNames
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
        // classesInDiagram und librariesDiscovered sind Render-Ergebnisse
        // und bleiben auf dem aktuellen Stand
      }
      syncUiFromState()
    } finally {
      syncingUi = false
    }
    renderDiagram(true)
    updateUndoRedoButtons()
  }

  private fun syncUiFromState() {
    showMethodNamesDropdown.selectedItem = optionPanelState.showUseByMethodNames
    showPackagesDropdown.selectedItem = optionPanelState.showPackages
    showLibraries.isSelected = optionPanelState.showLibraries
    optionPanel.titleField.text = optionPanelState.title
    optionPanel.captionArea.text = optionPanelState.description
    optionPanel.stylesArea.text = optionPanelState.plamtumlInlineOptions
    optionPanel.markerClassesArea.text = optionPanelState.markerClasses.joinToString("\n")
  }

  private fun updateUndoRedoButtons() {
    undoButton.isEnabled = history.canUndo
    redoButton.isEnabled = history.canRedo
  }

  override fun getComponent(): JComponent = panel

  override fun getPreferredFocusedComponent(): JComponent? = null

  override fun getName(): String = I18n.message("editor.name")

  override fun setState(state: FileEditorState) {}

  override fun isModified(): Boolean = false

  override fun isValid(): Boolean = true

  override fun addPropertyChangeListener(p0: PropertyChangeListener) {}

  override fun removePropertyChangeListener(p0: PropertyChangeListener) {}

  override fun dispose() {
    Disposer.dispose(disposable)
  }

  override fun getFile(): VirtualFile = diagramFile
}

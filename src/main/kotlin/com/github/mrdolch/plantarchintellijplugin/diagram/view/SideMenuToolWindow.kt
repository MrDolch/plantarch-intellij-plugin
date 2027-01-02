package com.github.mrdolch.plantarchintellijplugin.diagram.view

import com.github.mrdolch.plantarchintellijplugin.I18n
import com.github.mrdolch.plantarchintellijplugin.level0.Level0DiagramStarter
import com.github.mrdolch.plantarchintellijplugin.level3.Level3DiagramStarter
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.Service
import com.intellij.openapi.fileEditor.FileEditor
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.fileEditor.FileEditorManagerEvent
import com.intellij.openapi.fileEditor.FileEditorManagerListener
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.IconLoader
import com.intellij.openapi.wm.ToolWindow
import com.intellij.openapi.wm.ToolWindowFactory
import com.intellij.openapi.wm.ToolWindowManager
import com.intellij.ui.content.Content
import com.intellij.ui.content.ContentFactory
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import java.awt.GridBagConstraints
import java.awt.GridBagLayout
import java.util.IdentityHashMap
import javax.swing.JButton
import javax.swing.JComponent
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.SwingConstants

const val SIDE_MENU_TOOL_WINDOW_ID = "PlantArch.SideMenu"

class SideMenuToolWindowFactory : ToolWindowFactory, DumbAware {
  override fun createToolWindowContent(project: Project, toolWindow: ToolWindow) {
    toolWindow.title = I18n.message("editor.side.menu.window.title")
    toolWindow.stripeTitle = I18n.message("editor.side.menu.stripe.title")
    toolWindow.setIcon(
      IconLoader.getIcon("/icons/plantArchToolWindow.svg", SideMenuToolWindowFactory::class.java),
    )
    toolWindow.setToHideOnEmptyContent(true)
    val service = SideMenuToolWindowService.getInstance(project)
    if (toolWindow.contentManager.contentCount == 0) {
      val content =
        ContentFactory.getInstance()
          .createContent(service.createWelcomeComponent(), "", false)
          .apply { setShouldDisposeContent(false) }
      toolWindow.contentManager.addContent(content)
      service.attach(toolWindow)
    }
  }
}

private class SideMenuWelcomePanel(private val project: Project) : JPanel() {
  private val level0Button =
    JButton(I18n.message("editor.side.menu.render.level0")).apply {
      addActionListener { Level0DiagramStarter.renderAndOpen(project) }
    }
  private val level3Button =
    JButton(I18n.message("editor.side.menu.render.level3")).apply {
      addActionListener {
        Level3DiagramStarter.currentClassName(project)?.let {
          Level3DiagramStarter.openForClass(project, it)
        }
      }
    }

  init {
    layout = BorderLayout()
    val content =
      JPanel(GridBagLayout()).apply {
        var row = 0
        fun addRow(component: JComponent) {
          add(
            component,
            GridBagConstraints().apply {
              gridx = 0
              gridy = row++
              weightx = 1.0
              fill = GridBagConstraints.HORIZONTAL
              insets = JBUI.insets(4)
            },
          )
        }
        addRow(
          JLabel(
            I18n.message("editor.side.menu.no.active.diagram"),
            SwingConstants.CENTER,
          ),
        )
        addRow(level0Button)
        addRow(level3Button)
      }
    add(content, BorderLayout.NORTH)
  }

  fun update() {
    level3Button.isVisible = Level3DiagramStarter.currentClassName(project) != null
    revalidate()
    repaint()
  }
}

/**
 * Keeps a single side-menu content bound to the active PlantArch diagram editor. Switching between
 * editors swaps the panel inside the tool window instead of creating per-editor tabs.
 */
@Service(Service.Level.PROJECT)
class SideMenuToolWindowService(private val project: Project) : Disposable {
  private val panels = IdentityHashMap<FileEditor, JComponent>()
  private val welcomePanel = SideMenuWelcomePanel(project)
  private var activeEditor: FileEditor? = null
  private var shownEditor: FileEditor? = null
  private var toolWindow: ToolWindow? = null
  private var content: Content? = null

  init {
    project.messageBus
      .connect(this)
      .subscribe(
        FileEditorManagerListener.FILE_EDITOR_MANAGER,
        object : FileEditorManagerListener {
          override fun selectionChanged(event: FileEditorManagerEvent) {
            updateActiveEditor(event.newEditor)
          }
        },
      )
  }

  fun createWelcomeComponent(): JComponent = welcomePanel

  fun attach(toolWindow: ToolWindow) {
    this.toolWindow = toolWindow
    ensureToolWindow()
    updateContent(activeEditor)
  }

  fun register(editor: FileEditor, component: JComponent) {
    panels[editor] = component
    if (FileEditorManager.getInstance(project).selectedEditor === editor) {
      updateActiveEditor(editor)
    }
    ApplicationManager.getApplication().invokeLater {
      if (!project.isDisposed) {
        updateActiveEditor(FileEditorManager.getInstance(project).selectedEditor)
      }
    }
  }

  fun unregister(editor: FileEditor) {
    panels.remove(editor)
    if (activeEditor === editor) {
      activeEditor = null
    }
    if (shownEditor === editor) {
      updateContent(activeEditor)
    }
  }

  fun show(editor: FileEditor) {
    if (project.isDisposed || !panels.containsKey(editor)) return
    val toolWindow = ensureToolWindow() ?: return
    activeEditor = editor
    updateContent(editor)
    if (!toolWindow.isAvailable) {
      toolWindow.setAvailable(true)
    }
    toolWindow.show { toolWindow.activate({}, true) }
  }

  private fun updateActiveEditor(editor: FileEditor?) {
    activeEditor = editor?.takeIf { panels.containsKey(it) }
    ensureToolWindow()
    updateContent(activeEditor)
  }

  private fun ensureToolWindow(): ToolWindow? {
    val toolWindow =
      ToolWindowManager.getInstance(project).getToolWindow(SIDE_MENU_TOOL_WINDOW_ID) ?: return null
    this.toolWindow = toolWindow
    if (content?.isValid != true) {
      val contentManager = toolWindow.contentManager
      val target =
        contentManager.contents.firstOrNull()
          ?: ContentFactory.getInstance().createContent(welcomePanel, "", false).also {
            contentManager.addContent(it)
          }
      target.setShouldDisposeContent(false)
      content = target
    }
    return toolWindow
  }

  private fun updateContent(editor: FileEditor?) {
    val content = content ?: return
    val panel = editor?.let { panels[it] }
    shownEditor = if (panel != null) editor else null
    if (panel != null) {
      content.setComponent(panel)
    } else {
      welcomePanel.update()
      content.setComponent(welcomePanel)
    }
  }

  override fun dispose() {
    content = null
    shownEditor = null
    activeEditor = null
    panels.clear()
    toolWindow = null
  }

  companion object {
    fun getInstance(project: Project): SideMenuToolWindowService =
      project.getService(SideMenuToolWindowService::class.java)
  }
}

package com.github.mrdolch.plantarchintellijplugin.diagram.view

import com.github.mrdolch.plantarchintellijplugin.I18n
import com.github.mrdolch.plantarchintellijplugin.asm.ShowPackages
import com.github.mrdolch.plantarchintellijplugin.asm.UseByMethodNames
import com.github.mrdolch.plantarchintellijplugin.diagram.utils.JumpToLibrary
import com.github.mrdolch.plantarchintellijplugin.diagram.utils.JumpToSource.jumpToClassInSources
import com.github.mrdolch.plantarchintellijplugin.diagram.utils.ProjectClassChooser
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.ide.CopyPasteManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.ui.DialogWrapper
import com.intellij.openapi.ui.Messages
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.components.JBTextArea
import java.awt.*
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.event.ItemEvent
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.event.MouseMotionAdapter
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.Serializable
import java.io.StringReader
import java.nio.charset.StandardCharsets
import javax.imageio.ImageIO
import javax.swing.ButtonGroup
import javax.swing.JCheckBoxMenuItem
import javax.swing.JComponent
import javax.swing.JMenu
import javax.swing.JMenuItem
import javax.swing.JPanel
import javax.swing.JPopupMenu
import javax.swing.JRadioButtonMenuItem
import javax.swing.JTextField
import kotlin.reflect.KMutableProperty1
import net.sourceforge.plantuml.FileFormat
import net.sourceforge.plantuml.FileFormatOption
import net.sourceforge.plantuml.SourceStringReader
import org.apache.batik.transcoder.TranscoderInput
import org.apache.batik.transcoder.TranscoderOutput
import org.apache.batik.transcoder.image.PNGTranscoder

class PngViewerPanel(
    puml: String,
    val project: Project,
    val optionPanel: OptionPanel,
    private val history: StateHistory,
    val onUndo: () -> Unit,
    val onRedo: () -> Unit,
    val onChange: () -> Unit,
) : JPanel(), Serializable {
  private lateinit var image: BufferedImage
  lateinit var svg: String
  lateinit var puml: String
  private var svgClassBoxes: List<SvgClassBox> = emptyList()
  private var titleBounds: Rectangle? = null
  private var captionBounds: Rectangle? = null
  private var optionPanelState = optionPanel.optionPanelState

  init {
    updatePanel(puml)
    installPopupHandlers()

    addMouseMotionListener(
        object : MouseMotionAdapter() {
          override fun mouseMoved(e: MouseEvent) {
            val overClass = svgClassBoxes.any { it.rect.contains(e.point) }
            cursor =
                if (overClass) Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
                else Cursor.getDefaultCursor()
          }
        }
    )
    addMouseListener(
        object : MouseAdapter() {
          override fun mouseClicked(e: MouseEvent) {
            svgClassBoxes
                .firstOrNull { it.rect.contains(e.point) }
                ?.let { box ->
                  val simplename = box.text
                  if (simplename.endsWith(".jar")) {
                    if (optionPanelState.librariesDiscovered.contains(simplename))
                        if (history.mutate { optionPanelState.librariesToHide.add(simplename) })
                            onChange()
                  } else {
                    val resolved =
                        resolveSvgClassBox(box, optionPanelState.classesInDiagram, puml)
                    val matching =
                        if (resolved != null) listOf(resolved)
                        else
                            optionPanelState.classesInDiagram.filter {
                              it.substringAfterLast(".", it) == simplename
                            }
                    if (e.isShiftDown) {
                      // Shift-Klick: "Focus only this Class" - alle anderen entfernen
                      matching.firstOrNull()?.let { focusOnlyClass(it) }
                    } else {
                      // Normaler Klick: Toggle Focus (letzte Klasse bleibt erhalten)
                      if (
                          history.mutate {
                            matching.forEach { classname ->
                              val wasInFocus = optionPanelState.classesToAnalyze.remove(classname)
                              if (!wasInFocus || optionPanelState.classesToAnalyze.isNotEmpty()) {
                                // Entweder wurde sie nicht entfernt (war nicht da), oder es sind noch andere da
                                if (!wasInFocus) optionPanelState.classesToAnalyze.add(classname)
                              } else {
                                // Sie war die letzte und wurde entfernt - wieder hinzufügen
                                optionPanelState.classesToAnalyze.add(classname)
                              }
                            }
                          }
                      )
                          onChange()
                    }
                  }
                }
          }
        }
    )
  }

  fun updatePanel(puml: String) {
    this.puml = puml
    svg = renderSvg(puml)
    if (svg.contains("An error has occur")) {
      NotificationGroupManager.getInstance()
          .getNotificationGroup("PlantArch")
          .createNotification(
              I18n.message("notification.rendering.error"),
              NotificationType.WARNING,
          )
          .notify(project)
    }
    image = renderPngFromSvg(svg)
    preferredSize = Dimension(image.width, image.height)
    svgClassBoxes = collectSvgClassBoxes(svg)
    val collectSvgTitleAndCaption = collectSvgTitleAndCaption(svg)
    titleBounds =
        collectSvgTitleAndCaption
            .filter { it.kind == SvgLabel.Kind.TITLE }
            .map { it.rect }
            .firstOrNull()
    captionBounds =
        collectSvgTitleAndCaption
            .filter { it.kind == SvgLabel.Kind.CAPTION }
            .map { it.rect }
            .firstOrNull()
    invalidate()
    updateUI()
  }

  fun renderPngFromSvg(svg: String): BufferedImage {
    val transcoder = PNGTranscoder().apply {
      addTranscodingHint(PNGTranscoder.KEY_BACKGROUND_COLOR, Color.WHITE)
    }

    val input = TranscoderInput(StringReader(svg))
    val outStream = ByteArrayOutputStream()
    val output = TranscoderOutput(outStream)

    transcoder.transcode(input, output)
    outStream.flush()
    return ImageIO.read(ByteArrayInputStream(outStream.toByteArray()))
  }

  fun renderSvg(puml: String): String = String(renderDiagram(puml, FileFormat.SVG))

  private fun renderDiagram(puml: String, format: FileFormat): ByteArray {
    val outputStream = ByteArrayOutputStream()
    SourceStringReader(puml).outputImage(outputStream, 0, FileFormatOption(format))
    return outputStream.toByteArray()
  }

  override fun paintComponent(g: Graphics) {
    super.paintComponent(g)
    g.drawImage(image, 0, 0, this)
  }

  private fun installPopupHandlers() {
    val listener =
        object : MouseAdapter() {
          private fun maybeShowPopup(e: MouseEvent) {
            if (!e.isPopupTrigger) return
            val box = svgClassBoxes.firstOrNull { it.rect.contains(e.point) }
            val titleUnderMouse = titleBounds?.contains(e.point) ?: false
            val captionUnderMouse = captionBounds?.contains(e.point) ?: false
            val popup =
                when {
                  titleUnderMouse ->
                      buildTextAreaPopup(
                          I18n.message("popup.edit.title"),
                          optionPanel.titleField.text,
                      ) { newText ->
                        optionPanel.titleField.text = newText
                        onChange()
                      }

                  captionUnderMouse ->
                      buildTextAreaPopup(
                          I18n.message("popup.edit.caption"),
                          optionPanel.captionArea.text,
                      ) { newText ->
                        optionPanel.captionArea.text = newText
                        onChange()
                      }

                  box == null -> buildGeneralPopup()
                  box.text.endsWith(".jar") -> buildLibraryPopup(box.text)
                  else ->
                      buildClassPopup(
                          resolveSvgClassBox(
                              box,
                              optionPanelState.classesInDiagram,
                              puml,
                          )
                              ?: box.text
                      )
                }
            popup.show(e.component, e.x, e.y)
          }

          override fun mousePressed(e: MouseEvent) = maybeShowPopup(e)

          override fun mouseReleased(e: MouseEvent) = maybeShowPopup(e)
        }
    addMouseListener(listener)
  }

  private fun buildGeneralPopup(): JPopupMenu =
      JPopupMenu().apply {
        add(
            JMenuItem(I18n.message("popup.menu.undo")).apply {
              isEnabled = history.canUndo
              addActionListener { onUndo() }
            }
        )
        add(
            JMenuItem(I18n.message("popup.menu.redo")).apply {
              isEnabled = history.canRedo
              addActionListener { onRedo() }
            }
        )
        addSeparator()
        add(
            JMenuItem(I18n.message("popup.menu.copy.png.image")).apply {
              addActionListener {
                CopyPasteManager.getInstance().setContents(ImageTransferable(image))
              }
            }
        )
        add(
            JMenuItem(I18n.message("popup.menu.copy.plantuml.source")).apply {
              addActionListener { CopyPasteManager.copyTextToClipboard(puml) }
            }
        )
        addSeparator()
        add(
            JMenuItem(I18n.message("popup.menu.copy.svg.image")).apply {
              addActionListener { CopyPasteManager.getInstance().setContents(SvgTransferable(svg)) }
            }
        )
        add(
            JMenuItem(I18n.message("popup.menu.copy.svg.xml")).apply {
              addActionListener { CopyPasteManager.copyTextToClipboard(svg) }
            }
        )
        addSeparator()
        add(
            JMenu(I18n.message("popup.menu.show.packages")).apply {
              val group = ButtonGroup()
              ShowPackages.entries.forEach { value ->
                val item =
                    JRadioButtonMenuItem(value.name).apply {
                      isSelected = (value == optionPanelState.showPackages)
                      addActionListener {
                        if (history.mutate { optionPanelState.showPackages = value }) onChange()
                      }
                    }
                group.add(item)
                add(item)
              }
            }
        )
        add(
            JMenu(I18n.message("popup.menu.show.methods")).apply {
              val group = ButtonGroup()
              UseByMethodNames.entries.forEach { value ->
                val item =
                    JRadioButtonMenuItem(value.name).apply {
                      isSelected = (value == optionPanelState.showUseByMethodNames)
                      addActionListener {
                        if (history.mutate { optionPanelState.showUseByMethodNames = value })
                            onChange()
                      }
                    }
                group.add(item)
                add(item)
              }
            }
        )
        add(
            buildCheckboxMenu(
                I18n.message("popup.menu.visible.arrows"),
                optionPanelState.showDependencies,
                listOf(
                    I18n.message("popup.dependency.class.inheritance") to
                        Dependency::classInheritance,
                    I18n.message("popup.dependency.class.generic.type") to
                        Dependency::classGenericType,
                    I18n.message("popup.dependency.class.annotation") to
                        Dependency::classAnnotation,
                    I18n.message("popup.dependency.method.call") to Dependency::methodCall,
                    I18n.message("popup.dependency.method.parameter.type") to
                        Dependency::methodParameterType,
                    I18n.message("popup.dependency.method.return.type") to
                        Dependency::methodReturnType,
                    I18n.message("popup.dependency.field.type") to Dependency::fieldType,
                ),
            ) {
              onChange()
            }
        )
        addSeparator()
        if (optionPanelState.classesToHide.isNotEmpty())
            add(
                JMenu(I18n.message("popup.menu.unhide.class")).apply {
                  optionPanelState.classesToHide.forEach { className ->
                    add(
                        JMenuItem(className).apply {
                          addActionListener {
                            if (
                                history.mutate { optionPanelState.classesToHide.remove(className) }
                            )
                                onChange()
                          }
                        }
                    )
                  }
                }
            )
        if (optionPanelState.showLibraries && optionPanelState.librariesToHide.isNotEmpty())
            add(
                JMenu(I18n.message("popup.menu.unhide.library")).apply {
                  optionPanelState.librariesToHide.forEach { libName ->
                    add(
                        JMenuItem(libName).apply {
                          addActionListener {
                            if (
                                history.mutate { optionPanelState.librariesToHide.remove(libName) }
                            )
                                onChange()
                          }
                        }
                    )
                  }
                }
            )
        if (!optionPanelState.showLibraries)
            add(
                JMenuItem(I18n.message("popup.menu.show.libraries")).apply {
                  addActionListener {
                    if (history.mutate { optionPanelState.showLibraries = true }) onChange()
                  }
                }
            )
        addSeparator()
        add(
            JMenuItem(I18n.message("popup.menu.add.class.from.project")).apply {
              addActionListener {
                ProjectClassChooser.openProjectClassDialog(project)?.let { classname ->
                  if (history.mutate { optionPanelState.classesToAnalyze.add(classname) })
                      onChange()
                }
              }
            }
        )
      }

  // Generischer Helfer für Checkbox-Menüs, die auf Boolean-Properties binden
  private fun <T> buildCheckboxMenu(
      title: String,
      target: T,
      items: List<Pair<String, KMutableProperty1<T, Boolean>>>,
      onChange: () -> Unit,
  ): JMenu =
      JMenu(title).apply {
        items.forEach { (label, prop) ->
          val item =
              JCheckBoxMenuItem(label, prop.get(target)).apply {
                addItemListener { e ->
                  val selected = (e.stateChange == ItemEvent.SELECTED)
                  if (history.mutate { prop.set(target, selected) }) onChange()
                }
              }
          add(item)
        }
      }

  private class EditDialog(dialogTitle: String, content: String) : DialogWrapper(true) {
    private val textArea =
        JBTextArea(content, 10, 50).apply {
          lineWrap = true
          wrapStyleWord = true
          emptyText.text = ""
        }

    init {
      title = dialogTitle
      init()
    }

    override fun createCenterPanel(): JComponent = JBScrollPane(textArea)

    fun result(): String = textArea.text.trimEnd()
  }

  fun buildTextAreaPopup(
      dialogTitle: String,
      content: String,
      onTitleChanged: (String) -> Unit,
  ): JPopupMenu =
      JPopupMenu().apply {
        add(
            JMenuItem(dialogTitle).apply {
              addActionListener {
                val dialog = EditDialog(dialogTitle, content)
                if (dialog.showAndGet()) {
                  onTitleChanged(dialog.result())
                }
              }
            }
        )
      }

  fun buildListPopup(
      dialogTitle: String,
      content: String,
      onTextChanged: (String) -> Unit,
  ): JPopupMenu =
      JPopupMenu().apply {
        add(
            JMenuItem(I18n.message("popup.edit")).apply {
              addActionListener {
                val textField = JTextField(content)
                Messages.showTextAreaDialog(textField, dialogTitle, "")
                if (textField.text != content) onTextChanged(textField.text.trim())
              }
            }
        )
      }

  private fun focusOnlyClass(className: String) {
    if (history.mutate {
        optionPanelState.classesToAnalyze.clear()
        optionPanelState.classesToAnalyze.add(className)
        optionPanelState.classesToHide.remove(className)
      })
        onChange()
  }

  private fun buildClassPopup(className: String): JPopupMenu =
      JPopupMenu().apply {
        add(
            JMenuItem(I18n.message("popup.menu.focus.class")).apply {
              addActionListener { focusOnlyClass(className) }
            }
        )
        addSeparator()
        add(
            JMenuItem(I18n.message("popup.menu.jump.to.source")).apply {
              addActionListener { jumpToClassInSources(project, className) }
            }
        )
        addSeparator()
        add(
            JMenuItem(I18n.message("popup.menu.make.to.marker")).apply {
              addActionListener {
                if (history.mutate { optionPanelState.markerClasses.add(className) }) onChange()
              }
            }
        )
        add(
            JMenuItem(I18n.message("popup.menu.hide.class")).apply {
              addActionListener {
                val toHide =
                    optionPanelState.classesInDiagram
                        .filter { it == className || it.substringAfterLast('.', it) == className }
                        .filter { !optionPanelState.classesToHide.contains(it) }
                // TODO: Chooser einbauen
                if (toHide.isNotEmpty()) {
                  if (
                      history.mutate {
                        optionPanelState.classesToAnalyze.removeAll(toHide)
                        optionPanelState.classesToHide.addAll(toHide)
                      }
                  )
                      onChange()
                }
              }
            }
        )
      }

  private fun buildLibraryPopup(libraryName: String): JPopupMenu =
      JPopupMenu().apply {
        add(
            JMenuItem(I18n.message("popup.menu.hide.library")).apply {
              addActionListener {
                if (history.mutate { optionPanelState.librariesToHide.add(libraryName) })
                    onChange()
              }
            }
        )
        addSeparator()
        add(
            JMenuItem(I18n.message("popup.menu.jump.to.project.view")).apply {
              addActionListener {
                optionPanelState.libraryPaths
                    .firstOrNull { it.replace('\\', '/').endsWith("/$libraryName") }
                    ?.let { libraryPath ->
                      JumpToLibrary.openLibraryInProjectView(project, libraryPath)
                    }
              }
            }
        )
      }
}

class ImageTransferable(val image: Image) : Transferable {
  override fun getTransferDataFlavors() = arrayOf(DataFlavor.imageFlavor)

  override fun isDataFlavorSupported(flavor: DataFlavor) = getTransferDataFlavors().contains(flavor)

  override fun getTransferData(flavor: DataFlavor) =
      if (isDataFlavorSupported(flavor)) image else ""
}

private class SvgTransferable(private val svg: String) : Transferable {
  override fun getTransferDataFlavors(): Array<DataFlavor> =
      arrayOf(DataFlavor("image/svg+xml; class=java.io.InputStream", "SVG (stream)"))

  override fun isDataFlavorSupported(flavor: DataFlavor) = getTransferDataFlavors().contains(flavor)

  override fun getTransferData(flavor: DataFlavor) =
      if (!isDataFlavorSupported(flavor)) ""
      else ByteArrayInputStream(svg.toByteArray(StandardCharsets.UTF_8))
}

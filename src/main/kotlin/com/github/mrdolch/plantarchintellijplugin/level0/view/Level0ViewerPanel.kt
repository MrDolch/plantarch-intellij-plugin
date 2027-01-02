package com.github.mrdolch.plantarchintellijplugin.level0.view

import com.github.mrdolch.plantarchintellijplugin.I18n
import com.github.mrdolch.plantarchintellijplugin.level0.parseLevel0ClassAliases
import com.github.mrdolch.plantarchintellijplugin.level3.Level3DiagramStarter
import com.github.mrdolch.plantarchintellijplugin.level3.view.ImageTransferable
import com.github.mrdolch.plantarchintellijplugin.level3.view.SvgClassBox
import com.github.mrdolch.plantarchintellijplugin.level3.view.collectSvgClassBoxes
import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.ide.CopyPasteManager
import com.intellij.openapi.project.Project
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Cursor
import java.awt.Dimension
import java.awt.Graphics
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.event.MouseMotionAdapter
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.StringReader
import java.nio.charset.StandardCharsets
import javax.imageio.ImageIO
import javax.swing.JMenuItem
import javax.swing.JPanel
import javax.swing.JPopupMenu
import net.sourceforge.plantuml.FileFormat
import net.sourceforge.plantuml.FileFormatOption
import net.sourceforge.plantuml.SourceStringReader
import org.apache.batik.transcoder.TranscoderInput
import org.apache.batik.transcoder.TranscoderOutput
import org.apache.batik.transcoder.image.PNGTranscoder

/** Simple PlantUML image viewer for the Level-0 diagram editor. */
class Level0ViewerPanel(
  puml: String,
  private val project: Project,
  private val onShowSideMenu: () -> Unit = {},
) : JPanel() {
  private lateinit var image: BufferedImage
  lateinit var svg: String
  lateinit var puml: String
    private set

  /** Anklickbare Diagramm-Elemente (aus [svg]); leer, solange nichts gerendert wurde. */
  private var svgClassBoxes: List<SvgClassBox> = emptyList()

  /** Alias → vollqualifizierter Klassenname aus den PUML-Drill-down-Kommentaren. */
  private var classAliases: Map<String, String> = emptyMap()

  init {
    layout = BorderLayout()
    installPopupHandlers()
    addMouseMotionListener(
      object : MouseMotionAdapter() {
        override fun mouseMoved(e: MouseEvent) {
          val overElement = svgClassBoxes.any { it.rect.contains(e.point) }
          cursor =
            if (overElement) Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
            else Cursor.getDefaultCursor()
        }
      },
    )
    updatePanel(puml)
  }

  fun updatePanel(puml: String) {
    this.puml = puml
    classAliases = parseLevel0ClassAliases(puml)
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
    svgClassBoxes = collectSvgClassBoxes(svg)
    preferredSize = Dimension(image.width, image.height)
    revalidate()
    repaint()
  }

  private fun renderSvg(puml: String): String = String(renderDiagram(puml, FileFormat.SVG))

  private fun renderPngFromSvg(svg: String): BufferedImage {
    val transcoder =
      PNGTranscoder().apply {
        addTranscodingHint(PNGTranscoder.KEY_BACKGROUND_COLOR, Color.WHITE)
      }
    val input = TranscoderInput(StringReader(svg))
    val outStream = ByteArrayOutputStream()
    val output = TranscoderOutput(outStream)
    transcoder.transcode(input, output)
    outStream.flush()
    return ImageIO.read(ByteArrayInputStream(outStream.toByteArray()))
  }

  private fun renderDiagram(puml: String, format: FileFormat): ByteArray {
    val outputStream = ByteArrayOutputStream()
    SourceStringReader(puml).outputImage(outputStream, 0, FileFormatOption(format))
    return outputStream.toByteArray()
  }

  override fun paintComponent(g: Graphics) {
    super.paintComponent(g)
    if (::image.isInitialized) g.drawImage(image, 0, 0, this)
  }

  override fun getToolTipText(e: MouseEvent): String? {
    val box = svgClassBoxes.firstOrNull { it.rect.contains(e.point) } ?: return null
    return if (box.dataEntity?.let { classAliases[it] } != null) {
      I18n.message("level0.tooltip.drilldown", box.text)
    } else {
      I18n.message("level0.tooltip.element.options")
    }
  }

  private fun installPopupHandlers() {
    addMouseListener(
      object : MouseAdapter() {
        override fun mousePressed(e: MouseEvent) = maybeShowPopup(e)

        override fun mouseReleased(e: MouseEvent) = maybeShowPopup(e)

        override fun mouseClicked(e: MouseEvent) {
          if (e.button != MouseEvent.BUTTON1) return
          val box = svgClassBoxes.firstOrNull { it.rect.contains(e.point) } ?: return
          val className = box.dataEntity?.let { classAliases[it] } ?: return
          Level3DiagramStarter.openForClass(project, className)
        }

        private fun maybeShowPopup(e: MouseEvent) {
          if (!e.isPopupTrigger) return
          buildPopup(e).show(e.component, e.x, e.y)
        }

        /**
         * Generisches Popup, ergänzt um den Drill-down-Menüpunkt, wenn der Klickpunkt auf einem
         * Level-0-Interface mit Klassen-Zuordnung liegt (siehe LEVEL0_CLASS_COMMENT_PREFIX).
         */
        private fun buildPopup(e: MouseEvent): JPopupMenu {
          val popup = buildGeneralPopup()
          val box = svgClassBoxes.firstOrNull { it.rect.contains(e.x, e.y) } ?: return popup
          val className = box.dataEntity?.let { classAliases[it] } ?: return popup
          popup.addSeparator()
          popup.add(
            JMenuItem(I18n.message("popup.menu.show.level3.diagram", box.text)).apply {
              addActionListener { Level3DiagramStarter.openForClass(project, className) }
            },
          )
          return popup
        }
      },
    )
  }

  fun showGeneralContextMenu(invoker: java.awt.Component, x: Int, y: Int) {
    buildGeneralPopup().show(invoker, x, y)
  }

  private fun buildGeneralPopup(): JPopupMenu =
    JPopupMenu().apply {
      add(
        JMenuItem(I18n.message("popup.menu.copy.png.image")).apply {
          addActionListener {
            CopyPasteManager.getInstance().setContents(ImageTransferable(image))
          }
        },
      )
      add(
        JMenuItem(I18n.message("popup.menu.copy.plantuml.source")).apply {
          addActionListener { CopyPasteManager.copyTextToClipboard(puml) }
        },
      )
      add(
        JMenuItem(I18n.message("popup.menu.copy.svg.image")).apply {
          addActionListener {
            CopyPasteManager.getInstance().setContents(Level0SvgTransferable(svg))
          }
        },
      )
      addSeparator()
      add(
        JMenuItem(I18n.message("popup.menu.show.side.menu")).apply {
          addActionListener { onShowSideMenu() }
        },
      )
    }
}

private class Level0SvgTransferable(private val svg: String) : java.awt.datatransfer.Transferable {
  override fun getTransferDataFlavors(): Array<java.awt.datatransfer.DataFlavor> =
    arrayOf(
      java.awt.datatransfer.DataFlavor(
        "image/svg+xml; class=java.io.InputStream",
        "SVG (stream)",
      ),
    )

  override fun isDataFlavorSupported(flavor: java.awt.datatransfer.DataFlavor): Boolean =
    getTransferDataFlavors().contains(flavor)

  override fun getTransferData(flavor: java.awt.datatransfer.DataFlavor): Any =
    if (!isDataFlavorSupported(flavor)) ""
    else ByteArrayInputStream(svg.toByteArray(StandardCharsets.UTF_8))
}

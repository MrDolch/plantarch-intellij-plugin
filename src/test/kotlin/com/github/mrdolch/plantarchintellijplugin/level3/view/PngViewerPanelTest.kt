package com.github.mrdolch.plantarchintellijplugin.level3.view

import com.github.mrdolch.plantarchintellijplugin.asm.ShowPackages
import com.github.mrdolch.plantarchintellijplugin.asm.UseByMethodNames
import com.github.mrdolch.plantarchintellijplugin.asm.toMd5
import com.intellij.mock.MockProject
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import java.awt.event.MouseEvent
import java.io.ByteArrayOutputStream
import net.sourceforge.plantuml.FileFormat
import net.sourceforge.plantuml.FileFormatOption
import net.sourceforge.plantuml.SourceStringReader

class PngViewerPanelTest :
  StringSpec(
    {
      val optionPanelState =
        OptionPanelState(
          projectName = "Test",
          libraryPaths = emptySet(),
          classPaths = emptySet(),
          classesToAnalyze = mutableSetOf("com.acme.Foo"),
          classesInDiagram = mutableSetOf("com.acme.Foo"),
          classesToHide = mutableSetOf("com.acme.Hidden"),
          targetPumlFile = "n/a",
          showPackages = ShowPackages.NONE,
          librariesToHide = mutableSetOf(),
          librariesDiscovered = mutableSetOf(),
          title = "Title",
          description = "Description",
          showUseByMethodNames = UseByMethodNames.NONE,
          plamtumlInlineOptions = "",
          markerClasses = mutableSetOf(),
        )
      val puml =
        """@startuml


class com.github.mrdolch.plantarchintellijplugin.level3.view.DiagramEditor #ccc
class com.github.mrdolch.plantarchintellijplugin.level3.view.PngViewerPanel
class com.github.mrdolch.plantarchintellijplugin.level3.view.PngViewerPanelKt #ccc



object "plantuml-1.2025.4.jar" as 2118180299 #ccc{
  net.sourceforge.plantuml.FileFormat
  net.sourceforge.plantuml.FileFormatOption
  net.sourceforge.plantuml.SourceStringReader
}

object "util-8.jar" as 465261062 #ccc{
  kotlin.jvm.internal.Intrinsics
  kotlin.text.Charsets
}
com.github.mrdolch.plantarchintellijplugin.level3.view.DiagramEditor ..> com.github.mrdolch.plantarchintellijplugin.level3.view.PngViewerPanel  
com.github.mrdolch.plantarchintellijplugin.level3.view.PngViewerPanel ..> 2118180299
com.github.mrdolch.plantarchintellijplugin.level3.view.PngViewerPanel ..> 465261062
com.github.mrdolch.plantarchintellijplugin.level3.view.PngViewerPanel ..> com.github.mrdolch.plantarchintellijplugin.level3.view.PngViewerPanelKt  

title
Dependencies of PngViewerPanel
endtitle

caption

endcaption

skinparam linetype polyline
!pragma layout smetana

@enduml"""
      val history = StateHistory(optionPanelState)
      val testee =
        PngViewerPanel(
          puml,
          MockProject(null) {},
          OptionPanel(optionPanelState, history) {},
          history,
          {},
          {},
        ) {}

      "should build panel based on puml" {
        testee.svg shouldNotContain "Dot executable does not exist"
        testee.svg shouldContain "PngViewerPanelKt"
      }

      "should show hand cursor over clickable class boxes and default cursor elsewhere" {
        fun moveTo(point: java.awt.Point) {
          testee.dispatchEvent(
            MouseEvent(
              testee,
              MouseEvent.MOUSE_MOVED,
              System.currentTimeMillis(),
              0,
              point.x,
              point.y,
              0,
              false,
            ),
          )
        }

        val box = collectSvgClassBoxes(testee.svg).first()
        moveTo(java.awt.Point(box.rect.x + box.rect.width / 2, box.rect.y + box.rect.height / 2))
        testee.cursor.type shouldBe java.awt.Cursor.HAND_CURSOR

        moveTo(java.awt.Point(-1, -1))
        testee.cursor.type shouldBe java.awt.Cursor.DEFAULT_CURSOR
      }

      "should show shift-aware tooltips over clickable class boxes" {
        fun tooltipAt(point: java.awt.Point, shiftDown: Boolean): String? =
          testee.getToolTipText(
            MouseEvent(
              testee,
              MouseEvent.MOUSE_MOVED,
              System.currentTimeMillis(),
              if (shiftDown) java.awt.event.InputEvent.SHIFT_DOWN_MASK else 0,
              point.x,
              point.y,
              0,
              false,
            ),
          )

        val box = collectSvgClassBoxes(testee.svg).first { !it.text.endsWith(".jar") }
        val center =
          java.awt.Point(box.rect.x + box.rect.width / 2, box.rect.y + box.rect.height / 2)

        tooltipAt(center, false) shouldBe
          com.github.mrdolch.plantarchintellijplugin.I18n.message(
            "editor.tooltip.class.toggle",
            box.text,
          )
        tooltipAt(center, true) shouldBe
          com.github.mrdolch.plantarchintellijplugin.I18n.message(
            "editor.tooltip.class.focus",
            box.text,
          )
        tooltipAt(java.awt.Point(-1, -1), false) shouldBe null
      }

      "should toggle exactly the clicked class when simple names are ambiguous" {
        // Aktueller Generator-Output in allen drei Modi: "<Kurzname>" as <md5> —
        // FLAT/NESTED zusätzlich in manuellen Paket-Clustern. Beide Foo-Boxen haben
        // dasselbe Label, aber eindeutige Entity-IDs; der Klick muss immer genau
        // eine Klasse toggeln.
        val md5A = "com.a.Foo".toMd5()
        val md5B = "com.b.Foo".toMd5()
        val pumls =
          listOf(
            // NONE: ohne Paket-Cluster
            """@startuml
class "Foo" as $md5A
interface "Foo" as $md5B
@enduml""",
            // FLAT: Cluster mit vollem Paketpfad
            """@startuml
set namespaceSeparator ::
package "com.a" {
class "Foo" as $md5A
}
package "com.b" {
interface "Foo" as $md5B
}
@enduml""",
            // NESTED: Cluster mit vollem Paketnamen
            """@startuml
!pragma useIntermediatePackages false
package "com.a" {
class "Foo" as $md5A
}
package "com.b" {
interface "Foo" as $md5B
}
@enduml""",
          )

        pumls.forEach { puml ->
          val state =
            OptionPanelState(
              projectName = "Test",
              libraryPaths = emptySet(),
              classPaths = emptySet(),
              classesToAnalyze = mutableSetOf(),
              classesInDiagram = mutableSetOf("com.a.Foo", "com.b.Foo"),
              classesToHide = mutableSetOf(),
              targetPumlFile = "n/a",
              showPackages = ShowPackages.FLAT,
              librariesToHide = mutableSetOf(),
              librariesDiscovered = mutableSetOf(),
              title = "",
              description = "",
              showUseByMethodNames = UseByMethodNames.NONE,
              plamtumlInlineOptions = "",
              markerClasses = mutableSetOf(),
            )
          val history = StateHistory(state)
          val panel =
            PngViewerPanel(
              puml,
              MockProject(null) {},
              OptionPanel(state, history) {},
              history,
              {},
              {},
              {},
              {},
            )

          // Boxes unabhängig nachrechnen (gleiches puml -> gleiches SVG -> gleiche Rects)
          val out = ByteArrayOutputStream()
          SourceStringReader(puml).outputImage(out, 0, FileFormatOption(FileFormat.SVG))
          val fooBoxes =
            collectSvgClassBoxes(out.toString(Charsets.UTF_8)).filter { it.text == "Foo" }
          fooBoxes.size shouldBe 2

          fooBoxes.forEach { box ->
            state.classesToAnalyze.clear()
            val expected = resolveSvgClassBox(box, state.classesInDiagram, puml)
            expected shouldNotBe null
            val event =
              MouseEvent(
                panel,
                MouseEvent.MOUSE_CLICKED,
                System.currentTimeMillis(),
                java.awt.event.InputEvent.BUTTON1_DOWN_MASK,
                box.rect.x + box.rect.width / 2,
                box.rect.y + box.rect.height / 2,
                1,
                false,
                MouseEvent.BUTTON1,
              )
            panel.dispatchEvent(event)
            state.classesToAnalyze shouldBe setOf(expected)
          }
        }
      }
    },
  )

package com.github.mrdolch.plantarchintellijplugin.diagram.view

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
    StringSpec({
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


class com.github.mrdolch.plantarchintellijplugin.diagram.view.DiagramEditor #ccc
class com.github.mrdolch.plantarchintellijplugin.diagram.view.PngViewerPanel
class com.github.mrdolch.plantarchintellijplugin.diagram.view.PngViewerPanelKt #ccc



object "plantuml-1.2025.4.jar" as 2118180299 #ccc{
  net.sourceforge.plantuml.FileFormat
  net.sourceforge.plantuml.FileFormatOption
  net.sourceforge.plantuml.SourceStringReader
}

object "util-8.jar" as 465261062 #ccc{
  kotlin.jvm.internal.Intrinsics
  kotlin.text.Charsets
}
com.github.mrdolch.plantarchintellijplugin.diagram.view.DiagramEditor ..> com.github.mrdolch.plantarchintellijplugin.diagram.view.PngViewerPanel  
com.github.mrdolch.plantarchintellijplugin.diagram.view.PngViewerPanel ..> 2118180299
com.github.mrdolch.plantarchintellijplugin.diagram.view.PngViewerPanel ..> 465261062
com.github.mrdolch.plantarchintellijplugin.diagram.view.PngViewerPanel ..> com.github.mrdolch.plantarchintellijplugin.diagram.view.PngViewerPanelKt  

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
                    0,
                    box.rect.x + box.rect.width / 2,
                    box.rect.y + box.rect.height / 2,
                    1,
                    false,
                )
            panel.dispatchEvent(event)
            state.classesToAnalyze shouldBe setOf(expected)
          }
        }
      }
    })

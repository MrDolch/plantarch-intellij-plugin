package com.github.mrdolch.plantarchintellijplugin.level0.view

import com.github.mrdolch.plantarchintellijplugin.level3.view.collectSvgClassBoxes
import com.intellij.mock.MockProject
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.awt.Cursor
import java.awt.Point
import java.awt.event.MouseEvent

class Level0ViewerPanelTest :
  StringSpec(
    {
      "should show hand cursor over clickable elements and default cursor elsewhere" {
        val puml =
          """
          @startuml
          ' plantarch-class el_abc=com.example.Foo
          interface "Foo" as el_abc
          @enduml
          """
            .trimIndent()
        val panel = Level0ViewerPanel(puml, MockProject(null) {})

        fun moveTo(point: Point) {
          panel.dispatchEvent(
            MouseEvent(
              panel,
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

        val box = collectSvgClassBoxes(panel.svg).first()
        moveTo(Point(box.rect.x + box.rect.width / 2, box.rect.y + box.rect.height / 2))
        panel.cursor.type shouldBe Cursor.HAND_CURSOR

        moveTo(Point(-1, -1))
        panel.cursor.type shouldBe Cursor.DEFAULT_CURSOR
      }

      "should show a drill-down tooltip over clickable elements" {
        val puml =
          """
          @startuml
          ' plantarch-class el_abc=com.example.Foo
          interface "Foo" as el_abc
          @enduml
          """
            .trimIndent()
        val panel = Level0ViewerPanel(puml, MockProject(null) {})

        fun tooltipAt(point: Point): String? =
          panel.getToolTipText(
            MouseEvent(
              panel,
              MouseEvent.MOUSE_MOVED,
              System.currentTimeMillis(),
              0,
              point.x,
              point.y,
              0,
              false,
            ),
          )

        val box = collectSvgClassBoxes(panel.svg).first { it.text == "Foo" }
        tooltipAt(Point(box.rect.x + box.rect.width / 2, box.rect.y + box.rect.height / 2)) shouldBe
          com.github.mrdolch.plantarchintellijplugin.I18n.message(
            "level0.tooltip.drilldown",
            "Foo",
          )
        tooltipAt(Point(-1, -1)) shouldBe null
      }
    },
  )

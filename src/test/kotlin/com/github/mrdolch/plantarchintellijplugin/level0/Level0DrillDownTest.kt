package com.github.mrdolch.plantarchintellijplugin.level0

import com.github.mrdolch.plantarchintellijplugin.asm.toMd5
import com.github.mrdolch.plantarchintellijplugin.level3.view.collectSvgClassBoxes
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import java.io.ByteArrayOutputStream
import net.sourceforge.plantuml.FileFormat
import net.sourceforge.plantuml.FileFormatOption
import net.sourceforge.plantuml.SourceStringReader

/**
 * Die Drill-down-Kette Level-0 → Level-3 ohne IDE: Der Generator schreibt die Klassen-Zuordnung als
 * PUML-Kommentare, der Parser liest sie wieder, und das gerenderte SVG macht die Interfaces als
 * anklickbare Boxes mit passendem Alias sichtbar.
 */
class Level0DrillDownTest :
  StringSpec(
    {
      val serviceId = "service:com.example.FooService"
      val extensionId = "extension:notificationGroup:PlantArch"
      val libraryId = "gradle:com.example:core"

      fun model() =
        Level0Model(
          systemUnderTest = SystemUnderTest("demo"),
          elements =
            listOf(
              ModelElement(
                serviceId,
                "FooService",
                ElementType.INTERFACE,
                Direction.OUTGOING,
                mapOf("className" to "com.example.FooService"),
              ),
              ModelElement(extensionId, "PlantArch", ElementType.INTERFACE, Direction.OUTGOING),
              ModelElement(libraryId, "com.example:core", ElementType.LIBRARY, Direction.INCOMING),
            ),
        )

      "render writes drill-down comments only for elements with className" {
        val puml = Level0DiagramGenerator().render(model())

        puml shouldContain
          "' ${LEVEL0_CLASS_COMMENT_PREFIX} el_${serviceId.toMd5()}=com.example.FooService"
        puml shouldNotContain "' ${LEVEL0_CLASS_COMMENT_PREFIX} el_${extensionId.toMd5()}"
        puml shouldNotContain "' ${LEVEL0_CLASS_COMMENT_PREFIX} el_${libraryId.toMd5()}"
      }

      "parseLevel0ClassAliases reads the alias to class name mapping" {
        val puml =
          "@startuml\n" +
            "' ${LEVEL0_CLASS_COMMENT_PREFIX} el_abc=com.example.Foo\n" +
            "interface \"Foo\" as el_abc\n" +
            "@enduml"

        parseLevel0ClassAliases(puml) shouldBe mapOf("el_abc" to "com.example.Foo")
        parseLevel0ClassAliases("@startuml\ninterface \"Foo\" as el_abc\n@enduml") shouldBe
          emptyMap()
      }

      "rendered SVG exposes interface boxes resolvable to their class name" {
        val puml = Level0DiagramGenerator().render(model())
        val aliases = parseLevel0ClassAliases(puml)
        aliases.keys shouldBe setOf("el_${serviceId.toMd5()}")

        val out = ByteArrayOutputStream()
        SourceStringReader(puml).outputImage(out, 0, FileFormatOption(FileFormat.SVG))
        val boxes = collectSvgClassBoxes(out.toString(Charsets.UTF_8))

        // Alle drei Elemente sind anklickbar (Lollipop-Region für die Interfaces).
        boxes.map { it.text } shouldContainAll listOf("FooService", "PlantArch", "com.example:core")

        val fooBox = boxes.first { it.text == "FooService" }
        aliases[fooBox.dataEntity] shouldBe "com.example.FooService"

        // Interfaces ohne className und Libraries haben keinen Drill-down.
        aliases.containsKey(boxes.first { it.text == "PlantArch" }.dataEntity) shouldBe false
        aliases.containsKey(boxes.first { it.text == "com.example:core" }.dataEntity) shouldBe false
      }
    },
  )

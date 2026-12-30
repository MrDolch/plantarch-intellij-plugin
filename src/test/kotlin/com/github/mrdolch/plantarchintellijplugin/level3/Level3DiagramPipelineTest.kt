package com.github.mrdolch.plantarchintellijplugin.level3

import com.github.mrdolch.plantarchintellijplugin.asm.Asm
import com.github.mrdolch.plantarchintellijplugin.asm.DepKind
import com.github.mrdolch.plantarchintellijplugin.asm.Parameters
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.string.shouldContain
import java.nio.file.Files
import java.nio.file.Path
import org.objectweb.asm.ClassWriter
import org.objectweb.asm.Opcodes

/**
 * End-to-End-Tests der Level-3-Pipeline über [Asm.renderDiagram] mit
 * per ASM erzeugten Class-Dateien in einem temporären Verzeichnis.
 */
class Level3DiagramPipelineTest :
    StringSpec({

      /** Erzeugt eine leere Klasse (kein Member) und legt sie als .class ab. */
      fun emptyClassDir(className: String, access: Int): Path {
        val dir = Files.createTempDirectory("plantarch-pipeline")
        val cw = ClassWriter(0)
        cw.visit(Opcodes.V17, access, className, null, "java/lang/Object", null)
        cw.visitEnd()
        val classFile = dir.resolve("$className.class").toFile()
        classFile.writeBytes(cw.toByteArray())
        classFile.deleteOnExit()
        dir.toFile().deleteOnExit()
        return dir
      }

      "rendert eine fokussierte Klasse ohne eigene Abhängigkeiten" {
        // User-Szenario: Fokus auf ein leeres Marker-Interface (wie
        // DemoMarker im Demo-Projekt). Klassen ohne ausgehende Kanten
        // fehlten bisher komplett im Scan — das Diagramm wurde leer.
        val dir = emptyClassDir("EdgelessMarker", Opcodes.ACC_PUBLIC or Opcodes.ACC_INTERFACE)

        val parameters =
            Parameters(
                title = null,
                caption = null,
                classesToAnalyze = setOf("EdgelessMarker"),
                libraryPaths = emptySet(),
                classPaths = setOf(dir),
                targetPumlFile = "",
                plantumlInlineOptions = "",
                dependencyTypes = DepKind.entries.toSet(),
            )

        val result = Asm.renderDiagram(parameters)

        result.classesInDiagram shouldContain "EdgelessMarker"
        result.plantUml shouldContain "interface \"EdgelessMarker\""
      }
    })
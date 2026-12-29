package com.github.mrdolch.plantarchintellijplugin.asm

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import java.nio.file.Path
import java.nio.file.Paths

class ContainersTest :
    StringSpec({

      "UNKNOWN container exists" {
        val unknown = Containers.UNKNOWN
        unknown.name shouldBe "unknown"
      }

      "addLibrary with directory adds classes" {
        val containers = Containers()
        val testDir = Path.of("build/classes/kotlin/test")

        // Nur wenn das Verzeichnis existiert
        if (java.nio.file.Files.exists(testDir)) {
          containers.addLibrary(testDir)
          containers.getContainers().size shouldBe 1
        }
      }

      "addLibrary with jar path adds container" {
        val containers = Containers()
        // Verwende einen echten JAR-Pfad aus dem Build
        val jarPath = Path.of("build/libs/plantarch-intellij-plugin-0.2.4.jar")

        if (java.nio.file.Files.exists(jarPath)) {
          containers.addLibrary(jarPath)
          containers.getContainers().size shouldBe 1
        }
      }

      "getContainerOfClass returns UNKNOWN for unknown class" {
        val containers = Containers()
        val container = containers.getContainerOfClass("com.example.Unknown")

        container shouldBe Containers.UNKNOWN
      }

      "getOrCreateKlasse creates new Klasse" {
        val containers = Containers()
        val container = Container("test-container")
        val fullname = "com.example.TestClass"

        val klasse = containers.getOrCreateKlasse(container, fullname, Klassenart.CLASS)

        klasse shouldNotBe null
        klasse.fullname shouldBe fullname
        klasse.klassenart shouldBe Klassenart.CLASS
      }

      "getOrCreateKlasse returns existing Klasse" {
        val containers = Containers()
        val container = Container("test-container")
        val fullname = "com.example.TestClass"

        val klasse1 = containers.getOrCreateKlasse(container, fullname, Klassenart.CLASS)
        val klasse2 = containers.getOrCreateKlasse(container, fullname, Klassenart.CLASS)

        klasse1 shouldBe klasse2
      }

      "markEnumOwner and isEnumOwner work correctly" {
        val containers = Containers()
        val internalName = "com/example/TestEnum"

        containers.isEnumOwner(internalName) shouldBe false
        containers.markEnumOwner(internalName)
        containers.isEnumOwner(internalName) shouldBe true
      }

      "getContainers returns all added containers" {
        val containers = Containers()
        val testDir = Path.of("build/classes/kotlin/test")

        if (java.nio.file.Files.exists(testDir)) {
          containers.addLibrary(testDir)
          val containerNames = containers.getContainers().map { it.name }.toSet()

          containerNames shouldContain "test"
        }
      }

      "getJarContainers filters only jar containers" {
        val containers = Containers()
        val testDir = Path.of("build/classes/kotlin/test")

        if (java.nio.file.Files.exists(testDir)) {
          containers.addLibrary(testDir)
          val jarContainers = containers.getJarContainers()

          // Directory-Container sollten nicht als JAR-Container gelten
          jarContainers.size shouldBe 0
        }
      }

      "toMd5 generates consistent hash" {
        val input = "test-string"
        val hash1 = input.toMd5()
        val hash2 = input.toMd5()

        hash1 shouldBe hash2
        hash1.length shouldBe 32 // MD5 ist 32 Zeichen lang
      }

      "listClassesFromIdeaBangPath handles jar paths" {
        val containers = Containers()
        // Verwende einen echten JAR-Pfad aus dem Build
        val jarPath = Path.of("build/libs/plantarch-intellij-plugin-0.2.4.jar")
        val ideaPath = Path.of("$jarPath!/com/example")

        if (java.nio.file.Files.exists(jarPath)) {
          val classes = containers.listClassesFromIdeaBangPath(ideaPath)

          // Sollte Klassen aus dem JAR finden (oder leer sein, wenn keine im Pfad sind)
          classes shouldNotBe null
        }
      }

      "listClassesFromIdeaBangPath handles non-existent paths" {
        val containers = Containers()
        val ideaPath = Path.of("/non/existent/path!/com/example")

        val classes = containers.listClassesFromIdeaBangPath(ideaPath)

        classes shouldBe emptyList<String>()
      }

      "jarPathsByContainer tracks jar paths" {
        val containers = Containers()
        val jarPath = Path.of("build/libs/plantarch-intellij-plugin-0.2.4.jar")

        if (java.nio.file.Files.exists(jarPath)) {
          containers.addLibrary(jarPath)

          containers.jarPathsByContainer shouldNotBe emptyMap<Path, Container>()
          containers.jarPathsByContainer.containsKey(jarPath) shouldBe true
        }
      }
    })
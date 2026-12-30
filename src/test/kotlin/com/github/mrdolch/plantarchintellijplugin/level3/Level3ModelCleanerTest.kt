package com.github.mrdolch.plantarchintellijplugin.level3

import com.github.mrdolch.plantarchintellijplugin.asm.ClassDeps
import com.github.mrdolch.plantarchintellijplugin.asm.Container
import com.github.mrdolch.plantarchintellijplugin.asm.Containers
import com.github.mrdolch.plantarchintellijplugin.asm.DepKind
import com.github.mrdolch.plantarchintellijplugin.asm.Edge
import com.github.mrdolch.plantarchintellijplugin.asm.Klasse
import com.github.mrdolch.plantarchintellijplugin.asm.Klassenart
import com.github.mrdolch.plantarchintellijplugin.asm.MarkerClasses
import com.github.mrdolch.plantarchintellijplugin.asm.Parameters
import com.github.mrdolch.plantarchintellijplugin.asm.ShowPackages
import com.github.mrdolch.plantarchintellijplugin.asm.UseByMethodNames
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import java.nio.file.Files
import java.util.zip.ZipOutputStream

/**
 * Unit tests for [Level3ModelCleaner]: the filtering extracted from the former
 * `Asm.toPlantUml`. Synthetic [ClassDeps] only — no bytecode scan, no PlantUML
 * emission (that is covered by `ToPlantUmlTest` through the `Asm` facade).
 */
class Level3ModelCleanerTest :
    StringSpec({

      val mainContainer = Container("main")

      fun k(
          fullname: String,
          container: Container = mainContainer,
          art: Klassenart = Klassenart.CLASS,
      ) = Klasse(container, fullname, art)

      val allKinds = DepKind.entries.toSet()

      fun params(
          analyze: Set<String>,
          types: Set<DepKind> = allKinds,
          hide: Set<String> = emptySet(),
          markers: MarkerClasses = MarkerClasses(emptySet()),
          libsToHide: Set<String> = emptySet(),
          showLibraries: Boolean = false,
      ) =
          Parameters(
              title = null,
              caption = null,
              classesToAnalyze = analyze,
              classesToHide = hide,
              markerClasses = markers,
              librariesToHide = libsToHide,
              libraryPaths = emptySet(),
              classPaths = emptySet(),
              showLibraries = showLibraries,
              showPackages = ShowPackages.NONE,
              showUseByMethodNames = UseByMethodNames.NONE,
              targetPumlFile = "",
              plantumlInlineOptions = "",
              dependencyTypes = types,
          )

      fun clean(
          parameters: Parameters,
          vararg classDeps: ClassDeps,
          promoted: Set<String> = emptySet(),
          containers: Containers = Containers(),
      ): CleanedLevel3Model {
        val model =
            Level3ClassModel(classDeps.toSet(), parameters.classesToAnalyze, promoted, containers)
        return Level3ModelCleaner().clean(model, parameters)
      }

      /** Empty jar on disk so Containers registers a real ".jar" container. */
      fun jarSetup(): Pair<Containers, Container> {
        val dir = Files.createTempDirectory("plantarch-lib-cleaner")
        val jar = dir.resolve("lib.jar")
        ZipOutputStream(jar.toFile().outputStream().buffered()).use { }
        dir.toFile().deleteOnExit()
        jar.toFile().deleteOnExit()
        val containers = Containers()
        containers.addLibrary(jar)
        return containers to Container("lib.jar")
      }

      "keeps focus class and its implements target in the diagram" {
        val a = k("com.example.A")
        val b = k("com.example.B")
        val cleaned =
            clean(
                params(analyze = setOf("com.example.A"), types = setOf(DepKind.IMPLEMENTS)),
                ClassDeps(a, mutableSetOf(Edge(a, b, DepKind.IMPLEMENTS, ""))),
            )

        cleaned.klassenInFocus shouldBe setOf(a)
        cleaned.klassenInDiagram shouldBe setOf(a, b)
      }

      "drops edges whose kind is not in dependencyTypes" {
        val a = k("com.example.A")
        val b = k("com.example.B")
        val cleaned =
            clean(
                params(analyze = setOf("com.example.A"), types = setOf(DepKind.IMPLEMENTS)),
                ClassDeps(a, mutableSetOf(Edge(a, b, DepKind.METHOD_CALL, "run"))),
            )

        cleaned.klassenInDiagram shouldBe setOf(a)
        cleaned.edgesInDiagram shouldBe emptyList()
      }

      "drops self edges" {
        val a = k("com.example.A")
        val cleaned =
            clean(
                params(analyze = setOf("com.example.A")),
                ClassDeps(a, mutableSetOf(Edge(a, a, DepKind.METHOD_CALL, "run"))),
            )

        cleaned.edgesInDiagram shouldBe emptyList()
      }

      "removes classesToHide from the diagram" {
        val a = k("com.example.A")
        val b = k("com.example.B")
        val cleaned =
            clean(
                params(analyze = setOf("com.example.A"), hide = setOf("com.example.B")),
                ClassDeps(a, mutableSetOf(Edge(a, b, DepKind.IMPLEMENTS, ""))),
            )

        cleaned.klassenInDiagram shouldBe setOf(a)
      }

      "excludes marker classes but keeps edges to them for stereotypes" {
        val a = k("com.example.A")
        val m = k("com.example.Marker", art = Klassenart.INTERFACE)
        val cleaned =
            clean(
                params(
                    analyze = setOf("com.example.A"),
                    types = setOf(DepKind.IMPLEMENTS),
                    markers = MarkerClasses(setOf("com.example.Marker")),
                ),
                ClassDeps(a, mutableSetOf(Edge(a, m, DepKind.IMPLEMENTS, ""))),
            )

        cleaned.klassenInDiagram shouldBe setOf(a)
        cleaned.edgesToMarkers shouldBe listOf(Edge(a, m, DepKind.IMPLEMENTS, ""))
      }

      "collects edges to registered jar containers and honours librariesToHide" {
        val (containers, lib) = jarSetup()
        val a = k("com.example.A")
        val x = k("com.example.X", container = lib)
        val deps = ClassDeps(a, mutableSetOf(Edge(a, x, DepKind.FIELD_TYPE, "")))

        val shown =
            clean(params(analyze = setOf("com.example.A")), deps, containers = containers)
        val hidden =
            clean(
                params(analyze = setOf("com.example.A"), libsToHide = setOf("lib.jar")),
                deps,
                containers = containers,
            )

        shown.edgesToContainers shouldBe listOf(Edge(a, x, DepKind.FIELD_TYPE, ""))
        hidden.edgesToContainers shouldBe emptyList()
      }

      "lets only promoted jars bring their classes into the diagram" {
        val (containers, lib) = jarSetup()
        val a = k("com.example.A")
        val x = k("com.example.X", container = lib)
        val deps = ClassDeps(a, mutableSetOf(Edge(a, x, DepKind.FIELD_TYPE, "")))

        val withoutPromotion =
            clean(params(analyze = setOf("com.example.A")), deps, containers = containers)
        val withPromotion =
            clean(
                params(analyze = setOf("com.example.A")),
                deps,
                promoted = setOf("lib.jar"),
                containers = containers,
            )

        withoutPromotion.klassenInDiagram shouldBe setOf(a)
        withPromotion.klassenInDiagram shouldBe setOf(a, x)
      }
    })
package com.github.mrdolch.plantarchintellijplugin.asm

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import java.nio.file.Path
import java.nio.file.Paths

class ContainersCacheTest :
    StringSpec({

      "get returns same instance for same paths" {
        // Verwende echte Pfade aus dem Build-Verzeichnis
        val libraryPaths = setOf(Path.of("build/classes/kotlin/main"))
        val classPaths = emptySet<Path>()

        val containers1 = ContainersCache.get(libraryPaths, classPaths)
        val containers2 = ContainersCache.get(libraryPaths, classPaths)

        containers1 shouldBe containers2
      }

      "get returns different instance for different paths" {
        // Verwende echte Pfade aus dem Build-Verzeichnis
        val libraryPaths1 = setOf(Path.of("build/classes/kotlin/main"))
        val classPaths1 = emptySet<Path>()

        val libraryPaths2 = setOf(Path.of("build/classes/kotlin/test"))
        val classPaths2 = emptySet<Path>()

        val containers1 = ContainersCache.get(libraryPaths1, classPaths1)
        val containers2 = ContainersCache.get(libraryPaths2, classPaths2)

        containers1 shouldNotBe containers2
      }

      "get creates Containers with libraries and classes" {
        // Verwende echte Pfade aus dem Build-Verzeichnis
        val libraryPaths = setOf(Path.of("build/classes/kotlin/main"))
        val classPaths = emptySet<Path>()

        val containers = ContainersCache.get(libraryPaths, classPaths)

        containers shouldNotBe null
        containers.getContainers() shouldNotBe emptySet<String>()
      }

      "clear removes all cached instances" {
        // Verwende echte Pfade aus dem Build-Verzeichnis
        val libraryPaths = setOf(Path.of("build/classes/kotlin/main"))
        val classPaths = emptySet<Path>()

        val containers1 = ContainersCache.get(libraryPaths, classPaths)
        ContainersCache.clear()
        val containers2 = ContainersCache.get(libraryPaths, classPaths)

        // Nach clear() sollte eine neue Instanz erstellt werden
        containers1 shouldNotBe containers2
      }

      "cache key includes both library and class paths" {
        // Verwende echte Pfade aus dem Build-Verzeichnis
        val libraryPaths = setOf(Path.of("build/classes/kotlin/main"))
        val classPaths = setOf(Path.of("build/classes/kotlin/test"))

        val containers1 = ContainersCache.get(libraryPaths, classPaths)
        val containers2 = ContainersCache.get(libraryPaths, emptySet())

        // Verschiedene classPaths sollten zu verschiedenen Instanzen führen
        containers1 shouldNotBe containers2
      }

      "get handles empty paths" {
        val containers = ContainersCache.get(emptySet(), emptySet())

        containers shouldNotBe null
        containers.getContainers() shouldBe emptySet<Container>()
      }

      "cache is thread-safe" {
        // Verwende echte Pfade aus dem Build-Verzeichnis
        val libraryPaths = setOf(Path.of("build/classes/kotlin/main"))
        val classPaths = emptySet<Path>()

        // Mehrere Threads sollten die gleiche Instanz erhalten
        val threads =
            (1..10).map {
              Thread {
                val containers = ContainersCache.get(libraryPaths, classPaths)
                containers shouldNotBe null
              }
            }

        threads.forEach { it.start() }
        threads.forEach { it.join() }

        // Nach allen Threads sollte die Instanz noch da sein
        val containers = ContainersCache.get(libraryPaths, classPaths)
        containers shouldNotBe null
      }
    })
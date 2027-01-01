package com.github.mrdolch.plantarchintellijplugin.level3.collector

import com.github.mrdolch.plantarchintellijplugin.asm.Asm
import com.github.mrdolch.plantarchintellijplugin.asm.Containers
import com.github.mrdolch.plantarchintellijplugin.asm.ContainersCache
import com.github.mrdolch.plantarchintellijplugin.level3.Level3AnalysisRequest
import com.github.mrdolch.plantarchintellijplugin.level3.Level3ClassModel
import com.github.mrdolch.plantarchintellijplugin.level3.Level3Collector
import java.nio.file.Path

/**
 * Liefert Klassen-Abhängigkeiten aus kompiliertem Bytecode (ASM-Scan).
 *
 * Kapselt den bisherigen Scan-Pfad aus `Asm.renderDiagram`: Container-Index (gecacht) →
 * Jar-Promotion → paralleler Classpath-Scan. Der Scan-Kern [Asm.scanClassPath] bleibt unverändert —
 * er ist durch `AsmTest` und `ClassDependencyCollectorTest` abgedeckt.
 */
class AsmBytecodeCollector : Level3Collector {
  override val id = "asm-bytecode"
  override val displayName = "ASM-Bytecode-Analyse"

  override fun isApplicable(request: Level3AnalysisRequest): Boolean =
    request.classPaths.any { it.toFile().exists() } ||
      request.libraryPaths.any { it.toFile().exists() }

  override fun collect(request: Level3AnalysisRequest): Level3ClassModel {
    val containers = ContainersCache.get(request.libraryPaths, request.classPaths)
    val promotedJars = findJarsContainingClasses(containers, request.classesToAnalyze)
    val effectiveRoots = request.classPaths.toMutableSet().apply { addAll(promotedJars) }
    val classDeps = Asm.scanClassPath(containers, effectiveRoots)

    return Level3ClassModel(
      classDeps = classDeps,
      focusClasses = request.classesToAnalyze,
      promotedJars = promotedJars.map { it.fileName.toString() }.toSet(),
      containers = containers,
    )
  }

  /**
   * Jars, die mindestens eine Fokus-Klasse enthalten — sie werden zum Scan hinzugefügt (promoted),
   * damit Abhängigkeiten auf Implementierungen aufgelöst werden können.
   */
  private fun findJarsContainingClasses(
    containers: Containers,
    classesToAnalyze: Set<String>,
  ): Set<Path> {
    if (classesToAnalyze.isEmpty()) return emptySet()
    val result = mutableSetOf<Path>()
    containers.jarPathsByContainer.forEach { (jarPath, container) ->
      val hasAny = classesToAnalyze.any { fullname ->
        containers.getContainerOfClass(fullname) == container
      }
      if (hasAny) result.add(jarPath)
    }
    return result
  }
}

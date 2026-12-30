package com.github.mrdolch.plantarchintellijplugin.level3

import com.github.mrdolch.plantarchintellijplugin.asm.DepKind
import com.github.mrdolch.plantarchintellijplugin.asm.Parameters
import java.nio.file.Path

/**
 * Kapselt die analyserelevanten Angaben aus [Parameters].
 *
 * Collectors brauchen nur die Scan-Eingaben (Fokus-Klassen, Classpath,
 * Dependency-Typen); Anzeige-Optionen (title, showPackages, ...) trägt das
 * [Parameters] und wird Cleaner/Renderer separat übergeben.
 */
data class Level3AnalysisRequest(
    val classesToAnalyze: Set<String>,
    val libraryPaths: Set<Path>,
    val classPaths: Set<Path>,
    val dependencyTypes: Set<DepKind>,
) {
  companion object {
    fun from(parameters: Parameters): Level3AnalysisRequest =
        Level3AnalysisRequest(
            classesToAnalyze = parameters.classesToAnalyze,
            libraryPaths = parameters.libraryPaths,
            classPaths = parameters.classPaths,
            dependencyTypes = parameters.dependencyTypes,
        )
  }
}
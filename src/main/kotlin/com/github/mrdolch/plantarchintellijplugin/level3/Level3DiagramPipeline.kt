package com.github.mrdolch.plantarchintellijplugin.level3

import com.github.mrdolch.plantarchintellijplugin.asm.ClassDeps
import com.github.mrdolch.plantarchintellijplugin.asm.Containers
import com.github.mrdolch.plantarchintellijplugin.asm.Parameters
import com.github.mrdolch.plantarchintellijplugin.asm.Result

/**
 * Orchestriert die Level-3-Pipeline:
 *
 * ```
 * Collectors → Internes Modell → Reinigung → Renderer → PlantUML (Result)
 * ```
 *
 * Bisher war dieser Pfad in `Asm.renderDiagram`/`Asm.toPlantUml` fest
 * verdrahtet; `Asm` bleibt als Fassade erhalten und delegiert hierher.
 */
class Level3DiagramPipeline(
    private val registry: Level3CollectorRegistry,
    private val cleaner: Level3ModelCleaner = Level3ModelCleaner(),
    private val renderer: Level3PlantUmlRenderer = Level3PlantUmlRenderer(),
) {
  /**
   * Vollständiger Lauf: Collectors sammeln, Modell mergen, reinigen, rendern.
   */
  fun generate(parameters: Parameters): Result {
    parameters.compileError?.let { return errorResult(parameters, it) }

    val request = Level3AnalysisRequest.from(parameters)
    val models = registry.getApplicableCollectors(request).map { it.collect(request) }
    val model =
        models.reduceOrNull { acc, next -> merge(acc, next) }
            ?: Level3ClassModel(
                classDeps = emptySet(),
                focusClasses = request.classesToAnalyze,
                promotedJars = emptySet(),
                containers = Containers(),
            )
    return renderFromModel(model, parameters)
  }

  /**
   * Rendert ein bereits geliefertes Modell (ohne Collectors). Wird von
   * `Asm.toPlantUml` für Tests und Direktaufrufe verwendet.
   */
  fun renderFromModel(model: Level3ClassModel, parameters: Parameters): Result {
    parameters.compileError?.let { return errorResult(parameters, it) }

    val cleaned = cleaner.clean(model, parameters)
    val rendered = renderer.render(cleaned, parameters)

    return Result(
        model.classDeps,
        cleaned.klassenInDiagram.map { it.fullname }.toSet(),
        cleaned.edgesToContainers.map { it.to.container.name }.toSet(),
        rendered.plantUml,
        rendered.usedLibraryPaths.map { it.name }.toSet(),
        parameters.classPaths,
    )
  }

  private fun errorResult(parameters: Parameters, messages: List<String>): Result =
      Result(
          emptySet(),
          emptySet(),
          emptySet(),
          renderer.renderCompileError(parameters, messages),
          emptySet(),
          parameters.classPaths,
      )

  /**
   * Fasst Modelle mehrerer Collectors zusammen: ClassDeps werden pro Owner
   * vereinigt. Bei mehreren Bytecode-Quellen ist `containers` die erste
   * Quelle — gemeinsame Container-Identität ist Voraussetzung für künftige
   * Multi-Collector-Läufe.
   */
  private fun merge(a: Level3ClassModel, b: Level3ClassModel): Level3ClassModel {
    val classDeps =
        (a.classDeps + b.classDeps)
            .groupBy { it.owner.fullname }
            .values
            .map { group ->
              ClassDeps(group.first().owner, group.flatMap { it.deps }.toMutableSet())
            }
            .toSet()
    return Level3ClassModel(
        classDeps = classDeps,
        focusClasses = a.focusClasses,
        promotedJars = a.promotedJars + b.promotedJars,
        containers = a.containers,
    )
  }
}
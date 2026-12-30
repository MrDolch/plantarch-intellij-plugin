package com.github.mrdolch.plantarchintellijplugin.level0

import com.intellij.openapi.project.Project

interface Level0Collector {
  val id: String
  val displayName: String

  /**
   * Collects elements and relationships from the project structure.
   *
   * @param project The project to analyze.
   * @param cache Shared cache populated and read by collectors.
   * @return Level-0 model (elements + relationships + updated cache).
   */
  fun collect(project: Project, cache: AnalysisCache): Level0Model

  /** Whether this collector is relevant for the given project. */
  fun isApplicable(project: Project): Boolean
}

/**
 * Optional extension for collectors that can work on a [Level0ProjectContext]
 * directly. This keeps collectors independent from the IntelliJ [Project] API
 * and makes them easy to test and reuse.
 */
interface ContextLevel0Collector : Level0Collector {
  fun collect(context: Level0ProjectContext, cache: AnalysisCache): Level0Model

  fun isApplicable(context: Level0ProjectContext): Boolean

  override fun collect(project: Project, cache: AnalysisCache): Level0Model =
      collect(project.toLevel0Context(), cache)

  override fun isApplicable(project: Project): Boolean =
      isApplicable(project.toLevel0Context())
}

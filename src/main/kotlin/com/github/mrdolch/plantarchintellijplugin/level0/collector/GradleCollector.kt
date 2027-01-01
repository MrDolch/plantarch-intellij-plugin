package com.github.mrdolch.plantarchintellijplugin.level0.collector

import com.github.mrdolch.plantarchintellijplugin.I18n
import com.github.mrdolch.plantarchintellijplugin.level0.AnalysisCache
import com.github.mrdolch.plantarchintellijplugin.level0.ContextLevel0Collector
import com.github.mrdolch.plantarchintellijplugin.level0.Direction
import com.github.mrdolch.plantarchintellijplugin.level0.ElementType
import com.github.mrdolch.plantarchintellijplugin.level0.Level0Model
import com.github.mrdolch.plantarchintellijplugin.level0.Level0ProjectContext
import com.github.mrdolch.plantarchintellijplugin.level0.LibraryInfo
import com.github.mrdolch.plantarchintellijplugin.level0.ModelElement
import com.github.mrdolch.plantarchintellijplugin.level0.ModelRelationship
import com.github.mrdolch.plantarchintellijplugin.level0.RelationshipType
import com.github.mrdolch.plantarchintellijplugin.level0.SYSTEM_ELEMENT_ID
import com.github.mrdolch.plantarchintellijplugin.level0.SystemUnderTest
import java.nio.file.Files

/** Collects external libraries declared in Gradle build files. */
class GradleCollector : ContextLevel0Collector {
  override val id = "gradle"
  override val displayName: String
    get() = I18n.message("level0.collector.gradle")

  override fun isApplicable(context: Level0ProjectContext): Boolean =
    Files.exists(context.baseDir.resolve("build.gradle.kts")) ||
      Files.exists(context.baseDir.resolve("build.gradle"))

  override fun collect(context: Level0ProjectContext, cache: AnalysisCache): Level0Model {
    val buildFiles =
      listOf("build.gradle.kts", "build.gradle")
        .map { context.baseDir.resolve(it) }
        .filter { Files.isRegularFile(it) }

    val elements = linkedMapOf<String, ModelElement>()
    val relationships = linkedSetOf<ModelRelationship>()
    val libraries = cache.libraries.toMutableMap()

    buildFiles.forEach { file ->
      val content = Files.readString(file)
      dependencyRegex.findAll(content).forEach { match ->
        val configuration = match.groupValues[1]
        if (isTestConfiguration(configuration)) return@forEach
        val group = match.groupValues[2]
        val artifact = match.groupValues[3]
        val version = match.groupValues[4].takeIf { it.isNotBlank() }
        val elementId = "$group:$artifact"
        if (elements.containsKey(elementId)) return@forEach

        elements[elementId] =
          ModelElement(
            id = elementId,
            name = artifact,
            type = ElementType.LIBRARY,
            direction = Direction.INCOMING,
            metadata =
              buildMap {
                put("group", group)
                version?.let { put("version", it) }
                put("source", "gradle")
              },
          )
        libraries[elementId] =
          LibraryInfo(
            id = elementId,
            name = artifact,
            version = version,
            group = group,
          )
        relationships +=
          ModelRelationship(
            from = SYSTEM_ELEMENT_ID,
            to = elementId,
            type = RelationshipType.USES,
            label = "nutzt",
          )
      }
    }

    return Level0Model(
      systemUnderTest = SystemUnderTest(context.name),
      elements = elements.values.toList(),
      relationships = relationships.toList(),
      cache = cache.copy(libraries = libraries),
    )
  }

  companion object {
    private val dependencyRegex =
      Regex(
        """\b([A-Za-z_][A-Za-z0-9_]*)\s*\(?\s*(?:(?:enforced)?[Pp]latform\s*\(\s*)?["']([^:"']+):([^:"']+):([^"']+)["']""",
      )

    private val productionConfigurationSuffixes =
      listOf(
        "implementation",
        "api",
        "compileOnly",
        "runtimeOnly",
        "annotationProcessor",
        "kapt",
        "ksp",
        "compile",
        "runtime",
      )

    internal fun isTestConfiguration(configuration: String): Boolean {
      val lower = configuration.lowercase()
      return lower.contains("test") ||
        productionConfigurationSuffixes.none { suffix -> lower.endsWith(suffix.lowercase()) }
    }
  }
}

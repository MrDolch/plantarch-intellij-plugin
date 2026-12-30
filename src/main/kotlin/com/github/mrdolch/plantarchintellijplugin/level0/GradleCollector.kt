package com.github.mrdolch.plantarchintellijplugin.level0

import com.github.mrdolch.plantarchintellijplugin.I18n
import java.nio.file.Files

/** Collects external libraries declared in Gradle build files. */
class GradleCollector : ContextLevel0Collector {
  override val id = "gradle"
  override val displayName: String get() = I18n.message("level0.collector.gradle")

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
        val group = match.groupValues[1]
        val artifact = match.groupValues[2]
        val version = match.groupValues[3].takeIf { it.isNotBlank() }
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
            """\b(?:implementation|api|compileOnly|runtimeOnly|annotationProcessor|kapt|ksp|compile|runtime)\s*\(?\s*(?:(?:enforced)?[Pp]latform\s*\(\s*)?["']([^:"']+):([^:"']+):([^"']+)["']"""
        )
  }
}

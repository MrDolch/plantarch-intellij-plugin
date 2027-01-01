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

/** Collects external libraries declared in Maven pom.xml files. */
class MavenCollector : ContextLevel0Collector {
  override val id = "maven"
  override val displayName: String
    get() = I18n.message("level0.collector.maven")

  override fun isApplicable(context: Level0ProjectContext): Boolean =
    Files.exists(context.baseDir.resolve("pom.xml"))

  override fun collect(context: Level0ProjectContext, cache: AnalysisCache): Level0Model {
    val pom = context.baseDir.resolve("pom.xml")
    if (!Files.isRegularFile(pom)) {
      return Level0Model(systemUnderTest = SystemUnderTest(context.name), cache = cache)
    }

    val elements = linkedMapOf<String, ModelElement>()
    val relationships = linkedSetOf<ModelRelationship>()
    val libraries = cache.libraries.toMutableMap()

    val content = Files.readString(pom)
    dependencyBlockRegex.findAll(content).forEach { blockMatch ->
      val block = blockMatch.groupValues[1]
      val group = tagValue(block, "groupId") ?: return@forEach
      val artifact = tagValue(block, "artifactId") ?: return@forEach
      val version = tagValue(block, "version")?.takeIf { it.isNotBlank() }
      val scope = tagValue(block, "scope")
      if (scope.equals("test", ignoreCase = true)) return@forEach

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
              put("source", "maven")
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

    return Level0Model(
      systemUnderTest = SystemUnderTest(context.name),
      elements = elements.values.toList(),
      relationships = relationships.toList(),
      cache = cache.copy(libraries = libraries),
    )
  }

  companion object {
    private val dependencyBlockRegex = Regex("""<dependency>([\s\S]*?)</dependency>""")

    private fun tagValue(xml: String, tag: String): String? =
      Regex("""<$tag>\s*([^<]+?)\s*</$tag>""").find(xml)?.groupValues?.get(1)?.trim()
  }
}

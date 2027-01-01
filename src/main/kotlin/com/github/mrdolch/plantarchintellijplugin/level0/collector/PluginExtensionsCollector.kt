package com.github.mrdolch.plantarchintellijplugin.level0.collector

import com.github.mrdolch.plantarchintellijplugin.I18n
import com.github.mrdolch.plantarchintellijplugin.level0.AnalysisCache
import com.github.mrdolch.plantarchintellijplugin.level0.ContextLevel0Collector
import com.github.mrdolch.plantarchintellijplugin.level0.Direction
import com.github.mrdolch.plantarchintellijplugin.level0.ElementType
import com.github.mrdolch.plantarchintellijplugin.level0.Level0Model
import com.github.mrdolch.plantarchintellijplugin.level0.Level0ProjectContext
import com.github.mrdolch.plantarchintellijplugin.level0.ModelElement
import com.github.mrdolch.plantarchintellijplugin.level0.ModelRelationship
import com.github.mrdolch.plantarchintellijplugin.level0.RelationshipType
import com.github.mrdolch.plantarchintellijplugin.level0.SYSTEM_ELEMENT_ID
import com.github.mrdolch.plantarchintellijplugin.level0.SystemUnderTest
import java.nio.file.Files
import java.nio.file.Path
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Document
import org.w3c.dom.Element

/**
 * Detects the interfaces the plugin contributes through its `plugin.xml` manifest: the registered
 * actions plus the IntelliJ extension points (file editor providers, configurables, notification
 * groups, ...). These are what the system actually offers to the IDE and its users — the
 * ServiceCollector, by contrast, only sees classes that carry a service annotation.
 */
class PluginExtensionsCollector : ContextLevel0Collector {
  override val id = "plugin-extensions"
  override val displayName: String
    get() = I18n.message("level0.collector.plugin-extensions")

  override fun isApplicable(context: Level0ProjectContext): Boolean =
    pluginManifest(context.baseDir) != null

  override fun collect(context: Level0ProjectContext, cache: AnalysisCache): Level0Model {
    val manifest = pluginManifest(context.baseDir) ?: return emptyModel(context, cache)
    val document = parseManifest(manifest) ?: return emptyModel(context, cache)

    val elements = linkedMapOf<String, ModelElement>()
    val relationships = linkedSetOf<ModelRelationship>()

    val actions = document.getElementsByTagName("action")
    for (i in 0 until actions.length) {
      val action = actions.item(i) as? Element ?: continue
      val actionId = attr(action, "id").ifBlank { attr(action, "class").substringAfterLast('.') }
      if (actionId.isBlank()) continue
      val elementId = "action:$actionId"
      elements.putIfAbsent(
        elementId,
        ModelElement(
          id = elementId,
          name = actionId,
          type = ElementType.INTERFACE,
          direction = Direction.OUTGOING,
          metadata =
            mapOf("kind" to "action", "className" to attr(action, "class")).filterValues {
              it.isNotBlank()
            },
        ),
      )
      relationships += provides(elementId)
    }

    val extensionRoots = document.getElementsByTagName("extensions")
    for (i in 0 until extensionRoots.length) {
      val root = extensionRoots.item(i) as? Element ?: continue
      val children = root.childNodes
      for (j in 0 until children.length) {
        val extension = children.item(j) as? Element ?: continue
        val point = extension.tagName
        val implementation =
          sequenceOf("implementation", "instance", "class")
            .map { attr(extension, it) }
            .firstOrNull { it.isNotBlank() }
            .orEmpty()
        val extensionId = attr(extension, "id")
        val elementId = "extension:$point:${implementation.ifBlank { extensionId }}"
        elements.putIfAbsent(
          elementId,
          ModelElement(
            id = elementId,
            name = point,
            type = ElementType.INTERFACE,
            direction = Direction.OUTGOING,
            metadata =
              mapOf(
                  "kind" to point,
                  "className" to implementation,
                  "extensionId" to extensionId,
                )
                .filterValues { it.isNotBlank() },
          ),
        )
        relationships += provides(elementId)
      }
    }

    return Level0Model(
      systemUnderTest = SystemUnderTest(context.name),
      elements = elements.values.toList(),
      relationships = relationships.toList(),
      cache = cache,
    )
  }

  private fun parseManifest(file: Path): Document? = runCatching {
    val factory = DocumentBuilderFactory.newInstance()
    // plugin.xml is a trusted local file; still refuse DTDs to keep parsing safe.
    runCatching {
      factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
    }
    factory.newDocumentBuilder().parse(file.toFile())
  }
    .getOrNull()

  private fun provides(elementId: String) =
    ModelRelationship(
      from = SYSTEM_ELEMENT_ID,
      to = elementId,
      type = RelationshipType.PROVIDES,
      label = "bietet an",
    )

  private fun emptyModel(context: Level0ProjectContext, cache: AnalysisCache) =
    Level0Model(systemUnderTest = SystemUnderTest(context.name), cache = cache)

  private fun attr(element: Element, name: String): String = element.getAttribute(name).trim()

  companion object {
    /** Standard location of the plugin descriptor in a Gradle-based IntelliJ plugin. */
    fun pluginManifest(baseDir: Path): Path? =
      baseDir.resolve("src/main/resources/META-INF/plugin.xml").takeIf { Files.isRegularFile(it) }
  }
}

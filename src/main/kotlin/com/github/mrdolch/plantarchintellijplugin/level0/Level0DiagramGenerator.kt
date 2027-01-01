package com.github.mrdolch.plantarchintellijplugin.level0

import com.github.mrdolch.plantarchintellijplugin.asm.toMd5
import com.intellij.openapi.project.Project
import java.nio.file.Path

/** Options supplied by the Level-0 editor/options panel when rendering a diagram. */
data class Level0RenderOptions(
  val title: String? = null,
  val caption: String? = null,
  val plantumlInlineOptions: String = "",
  /** When null, `plantarch-level0.yml` from the project directory is used. */
  val configuration: Level0Configuration? = null,
)

/** Executes all applicable collectors and renders a Level-0 PlantUML diagram. */
class Level0DiagramGenerator(
  private val registry: Level0CollectorRegistry = Level0CollectorRegistry.default(),
) {

  fun generate(project: Project, options: Level0RenderOptions = Level0RenderOptions()): String {
    val config =
      options.configuration
        ?: Level0Configuration.load(project.basePath?.let(Path::of) ?: Path.of(""))
    return render(generateModel(project, config), options)
  }

  fun generate(
    context: Level0ProjectContext,
    options: Level0RenderOptions = Level0RenderOptions(),
  ): String {
    val config = options.configuration ?: Level0Configuration.load(context.baseDir)
    return render(generateModel(context, config), options)
  }

  fun generateModel(project: Project): Level0Model {
    val config = Level0Configuration.load(project.basePath?.let(Path::of) ?: Path.of(""))
    return generateModel(project, config)
  }

  fun generateModel(project: Project, config: Level0Configuration): Level0Model {
    val collectors = registry.getApplicableCollectors(project).filter { config.isEnabled(it.id) }
    return collectAll(collectors, SystemUnderTest(project.name), config) { collector, cache ->
      collector.collect(project, cache)
    }
  }

  fun generateModel(context: Level0ProjectContext): Level0Model {
    val config = Level0Configuration.load(context.baseDir)
    return generateModel(context, config)
  }

  fun generateModel(context: Level0ProjectContext, config: Level0Configuration): Level0Model {
    val collectors = registry.getApplicableCollectors(context).filter { config.isEnabled(it.id) }
    return collectAll(collectors, SystemUnderTest(context.name), config) { collector, cache ->
      (collector as ContextLevel0Collector).collect(context, cache)
    }
  }

  private fun collectAll(
    collectors: List<Level0Collector>,
    systemUnderTest: SystemUnderTest,
    config: Level0Configuration,
    collect: (Level0Collector, AnalysisCache) -> Level0Model,
  ): Level0Model {
    val elements = linkedMapOf<String, ModelElement>()
    val relationships = linkedSetOf<ModelRelationship>()
    var cache = AnalysisCache()

    collectors.forEach { collector ->
      val model = collect(collector, cache)
      cache = model.cache
      val allowedElements =
        model.elements.filterNot { element -> config.isExcluded(collector.id, element) }
      val allowedIds = allowedElements.map { it.id }.toSet() + SYSTEM_ELEMENT_ID
      allowedElements.forEach { element -> elements.putIfAbsent(element.id, element) }
      relationships += model.relationships.filter { it.from in allowedIds && it.to in allowedIds }
    }

    return Level0Model(
      systemUnderTest = systemUnderTest,
      elements = elements.values.toList(),
      relationships = relationships.toList(),
      cache = cache,
    )
  }

  fun render(model: Level0Model, options: Level0RenderOptions = Level0RenderOptions()): String {
    val elementsById = model.elements.associateBy { it.id }
    val aliasOf = { id: String ->
      if (id == SYSTEM_ELEMENT_ID) "sud" else "el_${id.toMd5()}"
    }

    val explicitRelationships =
      model.relationships.filter { rel ->
        (rel.from == SYSTEM_ELEMENT_ID || elementsById.containsKey(rel.from)) &&
          (rel.to == SYSTEM_ELEMENT_ID || elementsById.containsKey(rel.to))
      }
    val relatedIds =
      explicitRelationships
        .flatMap { listOf(it.from, it.to) }
        .filter { it != SYSTEM_ELEMENT_ID }
        .toSet()

    val renderedRelationships =
      linkedSetOf<String>().apply {
        explicitRelationships.forEach { add(renderRelationship(it, aliasOf)) }
        model.elements.forEach { element ->
          if (element.id !in relatedIds) {
            val fallback =
              when (element.direction) {
                Direction.INCOMING ->
                  ModelRelationship(
                    SYSTEM_ELEMENT_ID,
                    element.id,
                    RelationshipType.USES,
                    "nutzt",
                  )
                Direction.OUTGOING ->
                  ModelRelationship(
                    SYSTEM_ELEMENT_ID,
                    element.id,
                    RelationshipType.PROVIDES,
                    "bietet an",
                  )
              }
            add(renderRelationship(fallback, aliasOf))
          }
        }
      }

    return buildString {
      appendLine("@startuml")
      appendLine("!pragma layout smetana")
      appendLine("left to right direction")
      appendLine("!theme plain")
      appendLine()
      val sutLabel =
        "${escape(model.systemUnderTest.name)}\\n(${escape(model.systemUnderTest.description)})"
      appendLine("component \"$sutLabel\" as sud #LightBlue {")
      appendLine("}")
      appendLine()

      model.elements.forEach { element ->
        val keyword =
          when (element.type) {
            ElementType.SYSTEM ->
              when (element.metadata["kind"]) {
                "database" -> "database"
                "message-queue" -> "queue"
                else -> "cloud"
              }
            // PlantUML renders `package "label" as alias` with the alias as title and the
            // label as an inner element, so libraries use component declarations instead.
            ElementType.LIBRARY -> "component"
            ElementType.INTERFACE -> "interface"
            ElementType.COMPONENT -> "component"
          }
        val color =
          when (element.type) {
            ElementType.SYSTEM -> "#LightYellow"
            ElementType.LIBRARY -> "#LightGray"
            ElementType.INTERFACE -> "#Wheat"
            ElementType.COMPONENT -> "#LightGreen"
          }
        appendLine("$keyword \"${escape(element.name)}\" as ${aliasOf(element.id)} $color")
        // Drill-down-Metadaten: vollen Klassennamen als PUML-Kommentar mitgeben, damit der
        // Viewer auch an gespeicherten Diagrammen Rechts-Klick → Level-3-Diagramm anbieten
        // kann (Kommentare sind für PlantUML unsichtbar, das Rendering ändert sich nicht).
        val className = (element.metadata["className"] as? String)?.takeIf { it.isNotBlank() }
        if (className != null) {
          appendLine("' $LEVEL0_CLASS_COMMENT_PREFIX ${aliasOf(element.id)}=$className")
        }
      }
      if (model.elements.isNotEmpty()) appendLine()

      renderedRelationships.forEach { appendLine(it) }

      options.title
        ?.takeIf { it.isNotBlank() }
        ?.let {
          appendLine("title")
          appendLine(it)
          appendLine("endtitle")
        }
      options.caption
        ?.takeIf { it.isNotBlank() }
        ?.let {
          appendLine("caption")
          appendLine(it)
          appendLine("endcaption")
        }
      options.plantumlInlineOptions.takeIf { it.isNotBlank() }?.let { appendLine(it) }

      appendLine()
      appendLine("@enduml")
    }
  }

  private fun renderRelationship(
    relationship: ModelRelationship,
    aliasOf: (String) -> String,
  ): String {
    val from = aliasOf(relationship.from)
    val to = aliasOf(relationship.to)
    val arrow =
      when (relationship.type) {
        RelationshipType.USES -> "-->"
        RelationshipType.PROVIDES -> ".up.>"
        RelationshipType.DEPENDS_ON -> "..>"
      }
    val label = relationship.label?.takeIf { it.isNotBlank() }
    return if (label == null) "$from $arrow $to" else "$from $arrow $to : ${escape(label)}"
  }

  private fun escape(text: String): String =
    text
      .replace("\\", "\\\\")
      .replace("\"", "\\\"")
      .replace("\r\n", "\\n")
      .replace("\n", "\\n")
      .replace("\r", "\\n")
}

/**
 * Präfix des unsichtbaren PUML-Kommentars, mit dem [Level0DiagramGenerator.render] die
 * Drill-down-Zuordnung (`' plantarch-class <alias>=<vollqualifizierter-Klassenname>`) mitschreibt.
 * PlantUML ignoriert Kommentare — das gerenderte Diagramm bleibt unverändert.
 */
const val LEVEL0_CLASS_COMMENT_PREFIX = "plantarch-class"

/**
 * Liest die Drill-down-Zuordnung (Alias → vollqualifizierter Klassenname) aus einem gerenderten
 * Level-0-PUML. Der Level-0-Viewer verknüpft damit den Rechts-Klick auf ein Interface mit dem
 * Level-3-Diagramm dieser Klasse.
 */
fun parseLevel0ClassAliases(puml: String): Map<String, String> {
  val pattern =
    Regex("^'\\s*${LEVEL0_CLASS_COMMENT_PREFIX}\\s+(\\S+)=(\\S+)\\s*$", RegexOption.MULTILINE)
  return pattern.findAll(puml).associate { it.groupValues[1] to it.groupValues[2] }
}

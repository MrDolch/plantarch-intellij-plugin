package com.github.mrdolch.plantarchintellijplugin.level0.view

import com.charleskorn.kaml.Yaml
import com.github.mrdolch.plantarchintellijplugin.I18n
import com.github.mrdolch.plantarchintellijplugin.level0.Level0CollectorRegistry
import com.github.mrdolch.plantarchintellijplugin.level0.Level0Configuration
import com.github.mrdolch.plantarchintellijplugin.level0.Level0RenderOptions
import kotlinx.serialization.Serializable

const val DEFAULT_LEVEL0_PLANTUML_OPTIONS = "skinparam linetype polyline"

private fun defaultCollectorIds(): MutableSet<String> =
  Level0CollectorRegistry.default().getCollectors().map { it.id }.toMutableSet()

@Serializable
data class Level0OptionPanelState(
  val projectName: String,
  val targetPlantarchFile: String,
  var title: String = "",
  var caption: String = "",
  var plantumlInlineOptions: String = DEFAULT_LEVEL0_PLANTUML_OPTIONS,
  var enabledCollectors: MutableSet<String> = defaultCollectorIds(),
  /** Collector id -> comma/newline separated exclude patterns. */
  var collectorExcludes: MutableMap<String, String> = mutableMapOf(),
  /**
   * Collector ids that existed when this state was saved. States serialized by older plugin
   * versions lack this field; collectors missing from it are treated as new and enabled on load.
   */
  var knownCollectorIds: MutableSet<String> = mutableSetOf(),
) {
  fun toYaml(): String = Yaml.default.encodeToString(serializer(), this)

  fun toConfiguration(): Level0Configuration {
    val ids =
      (Level0CollectorRegistry.default().getCollectors().map { it.id } +
          enabledCollectors +
          collectorExcludes.keys)
        .distinct()
    return Level0Configuration(
      collectors =
        ids.associateWith { id ->
          val excludes =
            collectorExcludes[id]
              .orEmpty()
              .split(',', '\n')
              .map { it.trim() }
              .filter { it.isNotEmpty() }
          Level0Configuration.CollectorConfig(
            enabled = id in enabledCollectors,
            exclude = excludes,
          )
        },
    )
  }

  fun toRenderOptions(): Level0RenderOptions =
    Level0RenderOptions(
      title = title,
      caption = caption,
      plantumlInlineOptions = plantumlInlineOptions,
      configuration = toConfiguration(),
    )

  private fun migrateCollectors(): Level0OptionPanelState {
    val registryIds = Level0CollectorRegistry.default().getCollectors().map { it.id }
    val known =
      if (knownCollectorIds.isEmpty()) enabledCollectors + collectorExcludes.keys
      else knownCollectorIds
    enabledCollectors.addAll(registryIds - known)
    knownCollectorIds = registryIds.toMutableSet()
    return this
  }

  companion object {
    const val MARKER_STARTCONFIG = "@startOptionPanelState"
    const val MARKER_ENDCONFIG = "@endOptionPanelState"

    fun createDefault(
      projectName: String,
      targetPlantarchFile: String,
      configuration: Level0Configuration = Level0Configuration.EMPTY,
    ): Level0OptionPanelState {
      val collectorIds = Level0CollectorRegistry.default().getCollectors().map { it.id }
      return Level0OptionPanelState(
        projectName = projectName,
        targetPlantarchFile = targetPlantarchFile,
        title = I18n.message("level0.default.title", projectName),
        caption = I18n.message("level0.default.caption"),
        plantumlInlineOptions = DEFAULT_LEVEL0_PLANTUML_OPTIONS,
        enabledCollectors = collectorIds.filter { configuration.isEnabled(it) }.toMutableSet(),
        collectorExcludes =
          collectorIds
            .associateWith { configuration.excludes(it).joinToString(", ") }
            .filterValues { it.isNotBlank() }
            .toMutableMap(),
        knownCollectorIds = collectorIds.toMutableSet(),
      )
    }

    fun fromYaml(yaml: String): Level0OptionPanelState {
      val state =
        Yaml(configuration = Yaml.default.configuration.copy(strictMode = false))
          .decodeFromString(serializer(), yaml)
      return state.migrateCollectors()
    }

    fun buildPlantarchContent(puml: String, state: Level0OptionPanelState): String =
      "$puml\n$MARKER_STARTCONFIG\n${state.toYaml()}$MARKER_ENDCONFIG\n"
  }
}

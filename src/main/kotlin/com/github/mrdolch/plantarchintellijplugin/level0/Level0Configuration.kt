package com.github.mrdolch.plantarchintellijplugin.level0

import java.nio.file.Files
import java.nio.file.Path

/**
 * Optional configuration in `plantarch-level0.yml`:
 *
 * ```yaml
 * level0:
 *   collectors:
 *     gradle:
 *       enabled: true
 *     rest-api:
 *       enabled: true
 *       exclude:
 *         - "localhost"
 * ```
 */
data class Level0Configuration(
    val collectors: Map<String, CollectorConfig> = emptyMap(),
) {
  data class CollectorConfig(
      val enabled: Boolean = true,
      val exclude: List<String> = emptyList(),
  )

  fun isEnabled(collectorId: String): Boolean = collectors[collectorId]?.enabled ?: true

  fun excludes(collectorId: String): List<String> = collectors[collectorId]?.exclude.orEmpty()

  fun isExcluded(collectorId: String, element: ModelElement): Boolean {
    val patterns = excludes(collectorId).filter { it.isNotBlank() }
    if (patterns.isEmpty()) return false
    val values =
        buildList {
          add(element.id)
          add(element.name)
          element.metadata.values.forEach { value -> value?.toString()?.let(::add) }
        }
    return patterns.any { pattern ->
      values.any { value -> value.contains(pattern, ignoreCase = true) }
    }
  }

  companion object {
    val EMPTY = Level0Configuration()

    fun load(baseDir: Path): Level0Configuration {
      val file =
          listOf("plantarch-level0.yml", "plantarch-level0.yaml")
              .map { baseDir.resolve(it) }
              .firstOrNull { Files.isRegularFile(it) } ?: return EMPTY
      return parse(Files.readString(file))
    }

    internal fun parse(content: String): Level0Configuration {
      data class Builder(
          var enabled: Boolean = true,
          val exclude: MutableList<String> = mutableListOf(),
      )

      val builders = linkedMapOf<String, Builder>()
      var inLevel0 = false
      var inCollectors = false
      var collectorsIndent = -1
      var currentId: String? = null
      var currentIndent = -1
      var inExclude = false

      content.lineSequence().forEach { rawLine ->
        val line = rawLine.substringBefore(" #").trimEnd()
        if (line.isBlank()) return@forEach
        val indent = line.length - line.trimStart().length
        val text = line.trim()

        if (indent == 0) {
          inLevel0 = text == "level0:"
          inCollectors = false
          currentId = null
          inExclude = false
          return@forEach
        }
        if (!inLevel0) return@forEach

        if (!inCollectors) {
          if (text == "collectors:") {
            inCollectors = true
            collectorsIndent = indent
          }
          return@forEach
        }

        if (indent <= collectorsIndent) {
          inCollectors = false
          currentId = null
          inExclude = false
          return@forEach
        }

        if (text.startsWith("- ")) {
          val id = currentId
          val value = unquote(text.removePrefix("- ").trim())
          if (inExclude && id != null && value.isNotBlank()) {
            builders.getOrPut(id) { Builder() }.exclude += value
          }
          return@forEach
        }

        if (text.endsWith(":")) {
          val key = text.removeSuffix(":").trim()
          if (key == "exclude") {
            inExclude = true
          } else {
            currentId = key
            currentIndent = indent
            inExclude = false
            builders.getOrPut(key) { Builder() }
          }
          return@forEach
        }

        if (currentId != null && indent > currentIndent) {
          val key = text.substringBefore(':').trim()
          val value = text.substringAfter(':', "").trim()
          when (key) {
            "enabled" ->
                builders.getOrPut(currentId!!) { Builder() }.enabled =
                    !value.equals("false", ignoreCase = true)
            "exclude" -> {
              inExclude = true
              val inline = value.removePrefix("[").removeSuffix("]").trim()
              if (inline.isNotEmpty()) {
                inline
                    .split(',')
                    .map { unquote(it.trim()) }
                    .filter { it.isNotBlank() }
                    .forEach { builders.getOrPut(currentId!!) { Builder() }.exclude += it }
              }
            }
          }
        }
      }

      return Level0Configuration(
          builders.mapValues { (_, builder) ->
            CollectorConfig(enabled = builder.enabled, exclude = builder.exclude.toList())
          }
      )
    }

    private fun unquote(value: String): String =
        value.trim().removeSurrounding("\"").removeSurrounding("'")
  }
}

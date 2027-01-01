package com.github.mrdolch.plantarchintellijplugin.level0.collector

import com.github.mrdolch.plantarchintellijplugin.I18n
import com.github.mrdolch.plantarchintellijplugin.level0.AnalysisCache
import com.github.mrdolch.plantarchintellijplugin.level0.ContextLevel0Collector
import com.github.mrdolch.plantarchintellijplugin.level0.Direction
import com.github.mrdolch.plantarchintellijplugin.level0.ElementType
import com.github.mrdolch.plantarchintellijplugin.level0.Level0Bytecode
import com.github.mrdolch.plantarchintellijplugin.level0.Level0ConfigFiles
import com.github.mrdolch.plantarchintellijplugin.level0.Level0Model
import com.github.mrdolch.plantarchintellijplugin.level0.Level0ProjectContext
import com.github.mrdolch.plantarchintellijplugin.level0.ModelElement
import com.github.mrdolch.plantarchintellijplugin.level0.ModelRelationship
import com.github.mrdolch.plantarchintellijplugin.level0.RelationshipType
import com.github.mrdolch.plantarchintellijplugin.level0.SYSTEM_ELEMENT_ID
import com.github.mrdolch.plantarchintellijplugin.level0.SystemUnderTest
import java.nio.file.Files

/** Detects databases referenced in configuration files or bytecode. */
class DatabaseCollector : ContextLevel0Collector {
  override val id = "database"
  override val displayName: String
    get() = I18n.message("level0.collector.database")

  override fun isApplicable(context: Level0ProjectContext): Boolean =
    context.classpathNames().any { name ->
      val lower = name.lowercase()
      databaseDriverMarkers.any { lower.contains(it) }
    }

  override fun collect(context: Level0ProjectContext, cache: AnalysisCache): Level0Model {
    val elements = linkedMapOf<String, ModelElement>()
    val relationships = linkedSetOf<ModelRelationship>()

    fun addJdbcUrl(jdbcUrl: String) {
      val elementId = "db:$jdbcUrl"
      if (elements.containsKey(elementId)) return
      elements[elementId] =
        ModelElement(
          id = elementId,
          name = extractDbHost(jdbcUrl),
          type = ElementType.SYSTEM,
          direction = Direction.INCOMING,
          metadata =
            mapOf(
              "protocol" to "JDBC",
              "url" to jdbcUrl,
              "kind" to "database",
            ),
        )
      relationships +=
        ModelRelationship(
          from = SYSTEM_ELEMENT_ID,
          to = elementId,
          type = RelationshipType.USES,
          label = "nutzt",
        )
    }

    Level0ConfigFiles.applicationConfigFiles(context.baseDir).forEach { file ->
      val content = Files.readString(file)
      when (file.fileName.toString().substringAfterLast('.', "")) {
        "properties" ->
          parseProperties(content).forEach { (key, value) ->
            collectValue(key, value, ::addJdbcUrl)
          }
        "yml",
        "yaml" ->
          parseYaml(content).forEach { (key, value) -> collectValue(key, value, ::addJdbcUrl) }
      }
    }

    context.classFiles().forEach { classFile ->
      val parsed = Level0Bytecode.parse(classFile) ?: return@forEach
      parsed.stringConstants.forEach { constant ->
        jdbcUrlRegex.findAll(constant).forEach { match -> addJdbcUrl(match.value) }
      }
    }

    return Level0Model(
      systemUnderTest = SystemUnderTest(context.name),
      elements = elements.values.toList(),
      relationships = relationships.toList(),
      cache = cache,
    )
  }

  private fun collectValue(key: String, value: String, sink: (String) -> Unit) {
    val raw = value.trim().trim('"', '\'')
    val relevant =
      key.contains("datasource.url", ignoreCase = true) ||
        key.contains("jdbc", ignoreCase = true) ||
        raw.contains("jdbc:", ignoreCase = true)
    if (!relevant) return
    val match = jdbcUrlRegex.find(raw)
    if (match != null) {
      sink(match.value.trimEnd(';', ','))
    } else if (raw.startsWith("jdbc:", ignoreCase = true)) {
      sink(raw)
    }
  }

  companion object {
    private val databaseDriverMarkers =
      listOf(
        "postgresql",
        "mysql",
        "mariadb",
        "h2",
        "sqlite",
        "mssql",
        "oracle",
        "jdbc",
      )

    // Require a sub-protocol letter after "jdbc:" so this pattern's own source literal
    // (jdbc:[^\s"'<>]+) is not self-matched as a database when scanning compiled classes.
    private val jdbcUrlRegex = Regex("""jdbc:[a-zA-Z][^\s"'<>]*""", RegexOption.IGNORE_CASE)

    internal fun parseProperties(content: String): Map<String, String> =
      content
        .lineSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith("!") }
        .mapNotNull { line ->
          val separator = line.indexOfFirst { it == '=' || it == ':' }
          if (separator <= 0) return@mapNotNull null
          val key = line.substring(0, separator).trim()
          if (isTestProfileProperty(key)) return@mapNotNull null
          key to line.substring(separator + 1).trim()
        }
        .toMap()

    internal fun parseYaml(content: String): Map<String, String> =
      content
        .split(Regex("""(?m)^\s*---\s*$"""))
        .filterNot { document -> isTestProfileDocument(document) }
        .flatMap { document ->
          document
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") && it.contains(':') }
            .map { line ->
              val key = line.substringBefore(':').trim()
              val value = line.substringAfter(':').trim().substringBefore(" #").trim()
              key to value
            }
        }
        .toMap()

    private fun isTestProfileProperty(key: String): Boolean {
      if (!key.startsWith("%")) return false
      val profile = key.removePrefix("%").substringBefore('.')
      return Level0ConfigFiles.isTestProfile(profile)
    }

    private fun isTestProfileDocument(document: String): Boolean =
      document.lineSequence().any { rawLine ->
        val line = rawLine.trim()
        if (line.isEmpty() || line.startsWith("#") || !line.contains(':')) return@any false
        val key = line.substringBefore(':').trim()
        val profileKey = key == "profiles" || key == "spring.profiles" || key.endsWith("on-profile")
        if (!profileKey) return@any false
        val value = line.substringAfter(':').trim().substringBefore(" #").trim().trim('"', '\'')
        Level0ConfigFiles.isTestProfile(value)
      }

    internal fun extractDbHost(jdbcUrl: String): String {
      val afterScheme = jdbcUrl.substringAfter("jdbc:", jdbcUrl)
      val withoutEngine = afterScheme.substringAfter(':', afterScheme)
      if (withoutEngine.startsWith("//")) {
        val authority = withoutEngine.removePrefix("//").substringBefore('/')
        if (authority.isNotBlank()) return authority
      }
      return afterScheme.substringBefore('/').ifBlank { jdbcUrl }
    }
  }
}

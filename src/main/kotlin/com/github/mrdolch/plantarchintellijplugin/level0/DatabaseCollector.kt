package com.github.mrdolch.plantarchintellijplugin.level0

import com.github.mrdolch.plantarchintellijplugin.I18n
import java.nio.file.Files
import java.nio.file.Path

/** Detects databases referenced in configuration files or bytecode. */
class DatabaseCollector : ContextLevel0Collector {
  override val id = "database"
  override val displayName: String get() = I18n.message("level0.collector.database")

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

    configFiles(context.baseDir).forEach { file ->
      val content = Files.readString(file)
      when (file.fileName.toString().substringAfterLast('.', "")) {
        "properties" -> parseProperties(content).forEach { (key, value) -> collectValue(key, value, ::addJdbcUrl) }
        "yml", "yaml" -> parseYaml(content).forEach { (key, value) -> collectValue(key, value, ::addJdbcUrl) }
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

  private fun configFiles(baseDir: Path): List<Path> {
    val resources = baseDir.resolve("src/main/resources")
    if (!Files.isDirectory(resources)) return emptyList()
    return Files.walk(resources).use { stream ->
      stream
          .filter { Files.isRegularFile(it) }
          .filter { path ->
            val name = path.fileName.toString()
            name.startsWith("application") &&
                (name.endsWith(".properties") || name.endsWith(".yml") || name.endsWith(".yaml"))
          }
          .sorted()
          .toList()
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

    private val jdbcUrlRegex = Regex("""jdbc:[^\s"'<>]+""", RegexOption.IGNORE_CASE)

    internal fun parseProperties(content: String): Map<String, String> =
        content
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith("!") }
            .mapNotNull { line ->
              val separator = line.indexOfFirst { it == '=' || it == ':' }
              if (separator <= 0) null
              else line.substring(0, separator).trim() to line.substring(separator + 1).trim()
            }
            .toMap()

    internal fun parseYaml(content: String): Map<String, String> =
        content
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") && it.contains(':') }
            .associate { line ->
              val key = line.substringBefore(':').trim()
              val value = line.substringAfter(':').trim().substringBefore(" #").trim()
              key to value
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

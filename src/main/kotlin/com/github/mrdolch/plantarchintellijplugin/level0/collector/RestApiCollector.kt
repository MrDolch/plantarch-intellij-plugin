package com.github.mrdolch.plantarchintellijplugin.level0.collector

import com.github.mrdolch.plantarchintellijplugin.I18n
import com.github.mrdolch.plantarchintellijplugin.level0.AnalysisCache
import com.github.mrdolch.plantarchintellijplugin.level0.ClassInfo
import com.github.mrdolch.plantarchintellijplugin.level0.ContextLevel0Collector
import com.github.mrdolch.plantarchintellijplugin.level0.Direction
import com.github.mrdolch.plantarchintellijplugin.level0.ElementType
import com.github.mrdolch.plantarchintellijplugin.level0.Level0Bytecode
import com.github.mrdolch.plantarchintellijplugin.level0.Level0Model
import com.github.mrdolch.plantarchintellijplugin.level0.Level0ProjectContext
import com.github.mrdolch.plantarchintellijplugin.level0.ModelElement
import com.github.mrdolch.plantarchintellijplugin.level0.ModelRelationship
import com.github.mrdolch.plantarchintellijplugin.level0.RelationshipType
import com.github.mrdolch.plantarchintellijplugin.level0.SYSTEM_ELEMENT_ID
import com.github.mrdolch.plantarchintellijplugin.level0.SystemUnderTest
import java.net.URI

/** Detects external HTTP systems called from the project's bytecode. */
class RestApiCollector : ContextLevel0Collector {
  override val id = "rest-api"
  override val displayName: String
    get() = I18n.message("level0.collector.rest-api")

  override fun isApplicable(context: Level0ProjectContext): Boolean =
    context.classpathNames().any { name ->
      val lower = name.lowercase()
      httpClientMarkers.any { lower.contains(it) }
    }

  override fun collect(context: Level0ProjectContext, cache: AnalysisCache): Level0Model {
    val elements = linkedMapOf<String, ModelElement>()
    val relationships = linkedSetOf<ModelRelationship>()
    val classes = cache.classes.toMutableMap()

    context.classFiles().forEach { classFile ->
      val parsed = Level0Bytecode.parse(classFile) ?: return@forEach
      if (classes.none { it.key == parsed.name }) {
        classes[parsed.name] =
          ClassInfo(
            name = parsed.name,
            packageName = parsed.packageName,
            isInterface = parsed.isInterface,
            superClass = parsed.superClass,
            interfaces = parsed.interfaces,
            annotations = parsed.annotations,
          )
      }

      val callsHttpClient =
        parsed.referencedOwners.any { owner ->
          httpClientOwnerMarkers.any { marker -> owner.contains(marker) }
        }
      if (!callsHttpClient) return@forEach

      extractHttpUrls(parsed.stringConstants).forEach { url ->
        val elementId = "rest:$url"
        if (elements.containsKey(elementId)) return@forEach
        val host = hostOf(url)
        elements[elementId] =
          ModelElement(
            id = elementId,
            name = host,
            type = ElementType.SYSTEM,
            direction = Direction.INCOMING,
            metadata =
              mapOf(
                "protocol" to "HTTP",
                "url" to url,
                "kind" to "external-api",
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
    }

    return Level0Model(
      systemUnderTest = SystemUnderTest(context.name),
      elements = elements.values.toList(),
      relationships = relationships.toList(),
      cache = cache.copy(classes = classes),
    )
  }

  companion object {
    private val httpClientMarkers =
      listOf("okhttp", "httpclient", "resttemplate", "webclient", "feign")

    private val httpClientOwnerMarkers =
      listOf(
        "okhttp3.",
        "org.apache.http.",
        "org.springframework.web.client.RestTemplate",
        "org.springframework.web.reactive.function.client.WebClient",
        "feign.",
        "java.net.http.HttpClient",
      )

    private val urlRegex = Regex("""https?://[^\s"'<>]+""")

    internal fun extractHttpUrls(strings: Collection<String>): List<String> =
      strings
        .flatMap { urlRegex.findAll(it).map { match -> match.value } }
        .map { it.trimEnd('.', ',', ')', ';') }
        .filter { url ->
          runCatching {
              val uri = URI(url)
              !uri.host.isNullOrBlank()
            }
            .getOrDefault(false)
        }
        .distinct()

    internal fun hostOf(url: String): String =
      runCatching { URI(url).host }.getOrNull()?.takeIf { it.isNotBlank() } ?: url
  }
}

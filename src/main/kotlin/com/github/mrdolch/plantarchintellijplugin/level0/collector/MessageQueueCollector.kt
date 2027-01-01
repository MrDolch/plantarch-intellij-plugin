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

/** Detects message brokers (Kafka, RabbitMQ, JMS) from configuration and annotations. */
class MessageQueueCollector : ContextLevel0Collector {
  override val id = "message-queue"
  override val displayName: String
    get() = I18n.message("level0.collector.message-queue")

  override fun isApplicable(context: Level0ProjectContext): Boolean =
    context.classpathNames().any { name ->
      val lower = name.lowercase()
      queueMarkers.any { lower.contains(it) }
    } ||
      Level0ConfigFiles.applicationConfigFiles(context.baseDir).any { file ->
        val content = runCatching { Files.readString(file) }.getOrDefault("")
        queueConfigMarkers.any { content.contains(it, ignoreCase = true) }
      }

  override fun collect(context: Level0ProjectContext, cache: AnalysisCache): Level0Model {
    val elements = linkedMapOf<String, ModelElement>()
    val relationships = linkedSetOf<ModelRelationship>()

    fun addBroker(protocol: String, host: String) {
      val cleanHost = host.trim().trim('"', '\'').trimEnd(',')
      if (cleanHost.isBlank()) return
      val elementId = "mq:$protocol:$cleanHost"
      if (elements.containsKey(elementId)) return
      elements[elementId] =
        ModelElement(
          id = elementId,
          name = cleanHost,
          type = ElementType.SYSTEM,
          direction = Direction.INCOMING,
          metadata =
            mapOf(
              "protocol" to protocol,
              "host" to cleanHost,
              "kind" to "message-queue",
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
      val entries =
        when (file.fileName.toString().substringAfterLast('.', "")) {
          "properties" -> DatabaseCollector.parseProperties(content)
          "yml",
          "yaml" -> DatabaseCollector.parseYaml(content)
          else -> emptyMap()
        }
      entries.forEach { (key, value) ->
        when {
          key.contains("kafka", ignoreCase = true) &&
            (key.contains("bootstrap", ignoreCase = true) ||
              key.contains("servers", ignoreCase = true)) ->
            value.split(',').forEach { addBroker("Kafka", it) }
          key.contains("rabbitmq", ignoreCase = true) &&
            (key.contains("host", ignoreCase = true) ||
              key.contains("addresses", ignoreCase = true)) ->
            value.split(',').forEach { addBroker("AMQP", it) }
          key.contains("jms", ignoreCase = true) && key.contains("url", ignoreCase = true) ->
            addBroker("JMS", value)
        }
      }
    }

    context.classFiles().forEach { classFile ->
      val parsed = Level0Bytecode.parse(classFile) ?: return@forEach
      val listensToQueue =
        parsed.annotations.any { annotation ->
          annotation.endsWith("KafkaListener") ||
            annotation.endsWith("RabbitListener") ||
            annotation.endsWith("JmsListener")
        }
      if (!listensToQueue) return@forEach
      val elementId = "mq:listener:${parsed.name}"
      elements.putIfAbsent(
        elementId,
        ModelElement(
          id = elementId,
          name = parsed.simpleName,
          type = ElementType.INTERFACE,
          direction = Direction.OUTGOING,
          metadata = mapOf("kind" to "message-queue-listener"),
        ),
      )
      relationships +=
        ModelRelationship(
          from = SYSTEM_ELEMENT_ID,
          to = elementId,
          type = RelationshipType.PROVIDES,
          label = "bietet an",
        )
    }

    return Level0Model(
      systemUnderTest = SystemUnderTest(context.name),
      elements = elements.values.toList(),
      relationships = relationships.toList(),
      cache = cache,
    )
  }

  companion object {
    private val queueMarkers = listOf("kafka", "rabbit", "amqp", "jms", "artemis", "ibmmq")
    private val queueConfigMarkers = listOf("kafka", "rabbitmq", "amqp", "jms")
  }
}

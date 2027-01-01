package com.github.mrdolch.plantarchintellijplugin.level0.collector

import com.github.mrdolch.plantarchintellijplugin.I18n
import com.github.mrdolch.plantarchintellijplugin.level0.AnalysisCache
import com.github.mrdolch.plantarchintellijplugin.level0.ClassInfo
import com.github.mrdolch.plantarchintellijplugin.level0.ContainerInfo
import com.github.mrdolch.plantarchintellijplugin.level0.ContainerType
import com.github.mrdolch.plantarchintellijplugin.level0.ContextLevel0Collector
import com.github.mrdolch.plantarchintellijplugin.level0.Direction
import com.github.mrdolch.plantarchintellijplugin.level0.ElementType
import com.github.mrdolch.plantarchintellijplugin.level0.Level0Bytecode
import com.github.mrdolch.plantarchintellijplugin.level0.Level0Model
import com.github.mrdolch.plantarchintellijplugin.level0.Level0ProjectContext
import com.github.mrdolch.plantarchintellijplugin.level0.ModelElement
import com.github.mrdolch.plantarchintellijplugin.level0.ModelRelationship
import com.github.mrdolch.plantarchintellijplugin.level0.RelationshipType
import com.github.mrdolch.plantarchintellijplugin.level0.SystemUnderTest

/**
 * Analyzes the project's own classes via bytecode and caches their metadata.
 *
 * This collector is optional for the default Level-0 view, but demonstrates how a collector can
 * consume and extend the shared [AnalysisCache].
 */
class ClassAnalysisCollector : ContextLevel0Collector {
  override val id = "class-analysis"
  override val displayName: String
    get() = I18n.message("level0.collector.class-analysis")

  override fun isApplicable(context: Level0ProjectContext): Boolean =
    context.classFiles().isNotEmpty()

  override fun collect(context: Level0ProjectContext, cache: AnalysisCache): Level0Model {
    val elements = linkedMapOf<String, ModelElement>()
    val relationships = linkedSetOf<ModelRelationship>()
    val classes = cache.classes.toMutableMap()
    val containers = cache.containers.toMutableMap()

    context.classFiles().forEach { classFile ->
      val parsed = Level0Bytecode.parse(classFile) ?: return@forEach
      val classInfo =
        classes[parsed.name]
          ?: ClassInfo(
              name = parsed.name,
              packageName = parsed.packageName,
              isInterface = parsed.isInterface,
              superClass = parsed.superClass,
              interfaces = parsed.interfaces,
              annotations = parsed.annotations,
            )
            .also { classes[parsed.name] = it }

      elements.putIfAbsent(
        classInfo.name,
        ModelElement(
          id = classInfo.name,
          name = parsed.simpleName,
          type = if (classInfo.isInterface) ElementType.INTERFACE else ElementType.COMPONENT,
          direction = Direction.INCOMING,
          metadata = mapOf("packageName" to classInfo.packageName),
        ),
      )

      classInfo.superClass
        ?.takeIf { it != "java.lang.Object" }
        ?.let { superName ->
          relationships +=
            ModelRelationship(
              from = classInfo.name,
              to = superName,
              type = RelationshipType.DEPENDS_ON,
              label = "extends",
            )
        }
      classInfo.interfaces.forEach { interfaceName ->
        relationships +=
          ModelRelationship(
            from = classInfo.name,
            to = interfaceName,
            type = RelationshipType.DEPENDS_ON,
            label = "implements",
          )
      }

      val containerName = classInfo.packageName.ifBlank { "(default)" }
      val existing = containers[containerName]
      containers[containerName] =
        ContainerInfo(
          name = containerName,
          type = ContainerType.PACKAGE,
          contents = (existing?.contents.orEmpty() + classInfo.name).distinct(),
        )
    }

    return Level0Model(
      systemUnderTest = SystemUnderTest(context.name),
      elements = elements.values.toList(),
      relationships = relationships.toList(),
      cache = cache.copy(classes = classes, containers = containers),
    )
  }
}

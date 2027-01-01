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

/** Detects classes offering a `public static void main(String[])` entry point. */
class MainMethodCollector : ContextLevel0Collector {
  override val id = "main-method"
  override val displayName: String
    get() = I18n.message("level0.collector.main-method")

  override fun isApplicable(context: Level0ProjectContext): Boolean =
    context.classFiles().isNotEmpty()

  override fun collect(context: Level0ProjectContext, cache: AnalysisCache): Level0Model {
    val elements = linkedMapOf<String, ModelElement>()
    val relationships = linkedSetOf<ModelRelationship>()
    val classes = cache.classes.toMutableMap()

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

      if (!parsed.hasStaticMain) return@forEach

      val elementId = "main:${classInfo.name}"
      elements.putIfAbsent(
        elementId,
        ModelElement(
          id = elementId,
          name = parsed.simpleName,
          type = ElementType.INTERFACE,
          direction = Direction.OUTGOING,
          metadata =
            mapOf(
              "kind" to "main",
              "className" to classInfo.name,
              "packageName" to classInfo.packageName,
            ),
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
      cache = cache.copy(classes = classes),
    )
  }
}

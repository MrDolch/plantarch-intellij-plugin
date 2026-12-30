package com.github.mrdolch.plantarchintellijplugin.level0

import com.github.mrdolch.plantarchintellijplugin.I18n

/** Detects service classes offered by the system via common service annotations. */
class ServiceCollector : ContextLevel0Collector {
  override val id = "service"
  override val displayName: String get() = I18n.message("level0.collector.service")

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
              ).also { classes[parsed.name] = it }

      val serviceAnnotations =
          classInfo.annotations.filter { annotation ->
            annotation.substringAfterLast('.') in serviceAnnotations
          }
      if (serviceAnnotations.isEmpty()) return@forEach

      val elementId = "service:${classInfo.name}"
      elements.putIfAbsent(
          elementId,
          ModelElement(
              id = elementId,
              name = parsed.simpleName,
              type = ElementType.INTERFACE,
              direction = Direction.OUTGOING,
              metadata =
                  mapOf(
                      "kind" to "service",
                      "className" to classInfo.name,
                      "packageName" to classInfo.packageName,
                      "annotations" to serviceAnnotations.joinToString(", "),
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

  companion object {
    val serviceAnnotations =
        setOf(
            "Service",
            "Component",
            "RestController",
            "Controller",
            "Repository",
            "Stateless",
            "Singleton",
            "ApplicationScoped",
            "RequestScoped",
            "SessionScoped",
            "MessageDriven",
            "ManagedBean",
            "Path",
        )
  }
}

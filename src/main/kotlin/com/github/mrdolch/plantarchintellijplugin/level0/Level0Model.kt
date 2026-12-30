package com.github.mrdolch.plantarchintellijplugin.level0

/** Stable id of the system-under-development node in a Level-0 diagram. */
const val SYSTEM_ELEMENT_ID = "system"

/**
 * Internal model for Level-0 diagrams. Also carries the cache for reusable analysis data.
 */
data class Level0Model(
    val systemUnderTest: SystemUnderTest,
    val elements: List<ModelElement> = emptyList(),
    val relationships: List<ModelRelationship> = emptyList(),
    val cache: AnalysisCache = AnalysisCache(),
)

/** The system under development (SuD). */
data class SystemUnderTest(
    val name: String,
    val description: String = "System under Development",
)

/** An element in the internal Level-0 model. */
data class ModelElement(
    val id: String,
    val name: String,
    val type: ElementType,
    val direction: Direction,
    val metadata: Map<String, Any> = emptyMap(),
)

enum class ElementType {
  /** External system (database, cloud service, ...). */
  SYSTEM,
  /** Library / dependency. */
  LIBRARY,
  /** Interface offered by the system. */
  INTERFACE,
  /** Internal component. */
  COMPONENT,
}

enum class Direction {
  /** System -> element (dependency / incoming data). */
  INCOMING,
  /** Element -> system (offered interface / outgoing). */
  OUTGOING,
}

/** A relationship between two elements of the Level-0 model. */
data class ModelRelationship(
    val from: String,
    val to: String,
    val type: RelationshipType,
    val label: String? = null,
)

enum class RelationshipType {
  /** System uses an external system. */
  USES,
  /** System provides an interface. */
  PROVIDES,
  /** Dependency. */
  DEPENDS_ON,
}

/**
 * Cache for analysis data. Collectors populate it and reuse data from previous collectors.
 */
data class AnalysisCache(
    val classes: Map<String, ClassInfo> = emptyMap(),
    val containers: Map<String, ContainerInfo> = emptyMap(),
    val libraries: Map<String, LibraryInfo> = emptyMap(),
)

/** Information about a class. */
data class ClassInfo(
    val name: String,
    val packageName: String,
    val isInterface: Boolean,
    val superClass: String?,
    val interfaces: List<String>,
    val annotations: List<String> = emptyList(),
)

/** Information about a container (package, module, project). */
data class ContainerInfo(
    val name: String,
    val type: ContainerType,
    val contents: List<String>,
)

enum class ContainerType {
  PACKAGE,
  MODULE,
  PROJECT,
}

/** Information about a library. */
data class LibraryInfo(
    val id: String,
    val name: String,
    val version: String?,
    val group: String?,
)

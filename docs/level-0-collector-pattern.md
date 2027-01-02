# Konzept: Level-0-Collector-Pattern mit Cache

## Ziel

Ein erweiterbares System, um Level-0-Diagramme (System-Grenze) zu generieren. Statt festcodierter Logik für jede Dependency-Quelle wird ein **Collector-Pattern** verwendet, das es ermöglicht, beliebig viele Element-Lieferanten hinzuzufügen.

**Neu:** Ein gemeinsamer **Cache** für Klassen, Container und Libraries, der von allen Collectors genutzt wird.

## Architektur

```
Collectors → Internes Modell (mit Cache) → Reinigung → Renderer → PlantUML
```

```
Level-0-Konfiguration
├── System under Development (SuD) — fest definiert
└── Collector[] — erweiterbare Elemente-Lieferanten
    ├── GradleCollector
    ├── MavenCollector
    ├── RestApiCollector
    ├── DatabaseCollector
    └── ... (erweiterbar)
```

## Internes Modell

### Level0Model

```kotlin
/**
 * Internes Modell für Level-0-Diagramme.
 * Enthält auch den Cache für wiederverwendete Daten.
 */
data class Level0Model(
  val systemUnderTest: SystemUnderTest,
  val elements: List<ModelElement>,
  val relationships: List<ModelRelationship>,
  val cache: AnalysisCache = AnalysisCache() // Cache für Klassen, Container, Libraries
)

/**
 * Das System under Development.
 */
data class SystemUnderTest(
  val name: String,
  val description: String = "System under Development"
)
```

### ModelElement

```kotlin
/**
 * Ein Element im internen Modell.
 */
data class ModelElement(
  val id: String,
  val name: String,
  val type: ElementType,
  val direction: Direction,
  val metadata: Map<String, Any> = emptyMap()
)

enum class ElementType {
  SYSTEM,           // Externes System (DB, Cloud, etc.)
  LIBRARY,          // Library/Dependency
  INTERFACE,        // Angebotene Schnittstelle
  COMPONENT         // Component (intern)
}

enum class Direction {
  INCOMING,   // System → Element (Abhängigkeit)
  OUTGOING    // Element → System (Schnittstelle)
}
```

### ModelRelationship

```kotlin
/**
 * Eine Beziehung zwischen zwei Elementen.
 */
data class ModelRelationship(
  val from: String,  // ID des Quell-Elements
  val to: String,    // ID des Ziel-Elements
  val type: RelationshipType,
  val label: String? = null
)

enum class RelationshipType {
  USES,           // System nutzt externes System
  PROVIDES,       // System bietet Schnittstelle an
  DEPENDS_ON      // Abhängigkeit
}
```

### AnalysisCache

```kotlin
/**
 * Cache für Analysedaten.
 * Wird von Collectors gefüllt und wiederverwendet.
 */
data class AnalysisCache(
  val classes: Map<String, ClassInfo> = emptyMap(),           // Klassennamen → ClassInfo
  val containers: Map<String, ContainerInfo> = emptyMap(),    // Package/Modul → ContainerInfo
  val libraries: Map<String, LibraryInfo> = emptyMap()         // Library-ID → LibraryInfo
)

/**
 * Informationen über eine Klasse.
 */
data class ClassInfo(
  val name: String,
  val packageName: String,
  val isInterface: Boolean,
  val superClass: String?,
  val interfaces: List<String>,
  val annotations: List<String> = emptyList()
)

/**
 * Informationen über einen Container (Package, Modul).
 */
data class ContainerInfo(
  val name: String,
  val type: ContainerType,
  val contents: List<String> // IDs der enthaltenen Elemente
)

enum class ContainerType {
  PACKAGE, MODULE, PROJECT
}

/**
 * Informationen über eine Library.
 */
data class LibraryInfo(
  val id: String,
  val name: String,
  val version: String?,
  val group: String?
)
```

## Collector-Interface

```kotlin
interface Level0Collector {
  val id: String
  val displayName: String
  
  /**
   * Sammelt Elemente und Beziehungen aus der Projektstruktur.
   * @param project Das zu analysierende Projekt
   * @param cache Der gemeinsame Cache (wird von Collectors gefüllt und gelesen)
   * @return Level-0-Modell (Elemente + Beziehungen)
   */
  fun collect(project: Project, cache: AnalysisCache): Level0Model
  
  /**
   * Ist dieser Collector für das aktuelle Projekt relevant?
   * (z.B. GradleCollector nur wenn build.gradle.kts existiert)
   */
  fun isApplicable(project: Project): Boolean
}
```

## Beispiel-Implementierungen

### 1. ClassAnalysisCollector (nutzt Cache)

```kotlin
class ClassAnalysisCollector : Level0Collector {
  override val id = "class-analysis"
  override val displayName = "Klassen-Analyse"
  
  override fun isApplicable(project: Project): Boolean {
    // Immer anwendbar, wenn Bytecode vorhanden ist
    return project.allClasses.isNotEmpty()
  }
  
  override fun collect(project: Project, cache: AnalysisCache): Level0Model {
    val elements = mutableListOf<ModelElement>()
    val relationships = mutableListOf<ModelRelationship>()
    val updatedCache = cache.copy(
      classes = cache.classes.toMutableMap()
    )
    
    // Bytecode-Analyse: Alle Klassen scannen
    project.allClasses.forEach { classFile ->
      val className = classFile.name
      
      // Cache prüfen: Wurde diese Klasse bereits analysiert?
      if (updatedCache.classes.containsKey(className)) {
        return@forEach // Überspringen, bereits im Cache
      }
      
      // Klasse analysieren
      val classNode = parseClassFile(classFile)
      val classInfo = ClassInfo(
        name = classNode.name,
        packageName = classNode.packageName,
        isInterface = classNode.isInterface,
        superClass = classNode.superName,
        interfaces = classNode.interfaces.toList(),
        annotations = classNode.annotations.map { it.desc }.toList()
      )
      
      // Cache aktualisieren
      updatedCache.classes[className] = classInfo
      
      // Element zum Modell hinzufügen
      elements.add(
        ModelElement(
          id = className,
          name = classNode.simpleName,
          type = if (classNode.isInterface) ElementType.INTERFACE 
                 else ElementType.COMPONENT,
          direction = Direction.INCOMING,
          metadata = mapOf("packageName" to classNode.packageName)
        )
      )
      
      // Vererbungsbeziehungen hinzufügen
      classNode.superName?.let { superName ->
        relationships.add(
          ModelRelationship(
            from = className,
            to = superName,
            type = RelationshipType.DEPENDS_ON,
            label = "extends"
          )
        )
      }
      
      classNode.interfaces.forEach { interfaceName ->
        relationships.add(
          ModelRelationship(
            from = className,
            to = interfaceName,
            type = RelationshipType.DEPENDS_ON,
            label = "implements"
          )
        )
      }
    }
    
    return Level0Model(
      systemUnderTest = SystemUnderTest(project.name),
      elements = elements,
      relationships = relationships,
      cache = updatedCache
    )
  }
}
```

### 2. GradleCollector (nutzt Cache)

```kotlin
class GradleCollector : Level0Collector {
  override val id = "gradle"
  override val displayName = "Gradle Dependencies"
  
  override fun isApplicable(project: Project): Boolean {
    return project.baseDir.resolve("build.gradle.kts").exists() ||
           project.baseDir.resolve("build.gradle").exists()
  }
  
  override fun collect(project: Project): List<Level0Element> {
    val buildFile = project.baseDir.resolve("build.gradle.kts")
    if (!buildFile.exists()) return emptyList()
    
    val content = buildFile.readText()
    val elements = mutableListOf<Level0Element>()
    
    // Dependencies extrahieren
    val dependencyRegex = Regex("""implementation\(["']([^:]+):([^:]+):([^"']+)["']\)""")
    dependencyRegex.findAll(content).forEach { match ->
      val (group, artifact, version) = match.destructured
      elements.add(
        Level0Element(
          id = "$group:$artifact",
          name = artifact,
          type = Level0ElementType.LIBRARY,
          direction = Direction.INCOMING,
          metadata = mapOf("group" to group, "version" to version)
        )
      )
    }
    
    return elements
  }
}
```

### 2. RestApiCollector

```kotlin
class RestApiCollector : Level0Collector {
  override val id = "rest-api"
  override val displayName = "REST API Clients"
  
  override fun isApplicable(project: Project): Boolean {
    // Prüfen, ob REST-API-Clients im Classpath sind
    return project.classpath.any { 
      it.name.contains("okhttp") || 
      it.name.contains("httpclient") ||
      it.name.contains("resttemplate")
    }
  }
  
  override fun collect(project: Project): List<Level0Element> {
    val elements = mutableListOf<Level0Element>()
    
    // Bytecode-Analyse: Alle Klassen scannen, die REST-APIs aufrufen
    project.allClasses.forEach { clazz ->
      clazz.methods.forEach { method ->
        method.instructions.forEach { instruction ->
          when {
            // OkHttp
            instruction.owner?.contains("okhttp3/OkHttpClient") == true -> {
              val url = extractUrlFromInstruction(instruction)
              if (url != null) {
                elements.add(
                  Level0Element(
                    id = "rest:$url",
                    name = url.host,
                    type = Level0ElementType.SYSTEM,
                    direction = Direction.INCOMING,
                    metadata = mapOf("protocol" to "HTTP", "url" to url.toString())
                  )
                )
              }
            }
            // Apache HttpClient
            instruction.owner?.contains("org/apache/http/") == true -> {
              val url = extractUrlFromInstruction(instruction)
              if (url != null) {
                elements.add(
                  Level0Element(
                    id = "rest:$url",
                    name = url.host,
                    type = Level0ElementType.SYSTEM,
                    direction = Direction.INCOMING,
                    metadata = mapOf("protocol" to "HTTP", "url" to url.toString())
                  )
                )
              }
            }
          }
        }
      }
    }
    
    return elements.distinctBy { it.id } // Duplikate entfernen
  }
}
```

### 3. DatabaseCollector

```kotlin
class DatabaseCollector : Level0Collector {
  override val id = "database"
  override val displayName = "Datenbanken"
  
  override fun isApplicable(project: Project): Boolean {
    // Prüfen, ob JDBC-Treiber im Classpath sind
    return project.classpath.any { 
      it.name.contains("postgresql") || 
      it.name.contains("mysql") ||
      it.name.contains("h2")
    }
  }
  
  override fun collect(project: Project): List<Level0Element> {
    val elements = mutableListOf<Level0Element>()
    
    // Application-Properties/YAML parsen
    val configFiles = listOf(
      project.baseDir.resolve("src/main/resources/application.yml"),
      project.baseDir.resolve("src/main/resources/application.properties")
    )
    
    configFiles.filter { it.exists() }.forEach { configFile ->
      when (configFile.extension) {
        "yml", "yaml" -> parseYamlConfig(configFile).forEach { (key, value) ->
          if (key.contains("datasource.url") || key.contains("jdbc")) {
            val jdbcUrl = extractJdbcUrl(value)
            if (jdbcUrl != null) {
              elements.add(
                Level0Element(
                  id = "db:$jdbcUrl",
                  name = extractDbHost(jdbcUrl),
                  type = Level0ElementType.SYSTEM,
                  direction = Direction.INCOMING,
                  metadata = mapOf("protocol" to "JDBC", "url" to jdbcUrl)
                )
              )
            }
          }
        }
        "properties" -> parsePropertiesConfig(configFile).forEach { (key, value) ->
          if (key.contains("datasource.url") || key.contains("jdbc")) {
            val jdbcUrl = extractJdbcUrl(value)
            if (jdbcUrl != null) {
              elements.add(
                Level0Element(
                  id = "db:$jdbcUrl",
                  name = extractDbHost(jdbcUrl),
                  type = Level0ElementType.SYSTEM,
                  direction = Direction.INCOMING,
                  metadata = mapOf("protocol" to "JDBC", "url" to jdbcUrl)
                )
              )
            }
          }
        }
      }
    }
    
    return elements.distinctBy { it.id }
  }
}
```

## Collector-Registry

```kotlin
class Level0CollectorRegistry {
  private val collectors = mutableListOf<Level0Collector>()
  
  fun register(collector: Level0Collector) {
    collectors.add(collector)
  }
  
  fun unregister(collectorId: String) {
    collectors.removeAll { it.id == collectorId }
  }
  
  fun getCollectors(): List<Level0Collector> = collectors.toList()
  
  fun getApplicableCollectors(project: Project): List<Level0Collector> {
    return collectors.filter { it.isApplicable(project) }
  }
}

// Initialisierung
val registry = Level0CollectorRegistry().apply {
  register(GradleCollector())
  register(MavenCollector())
  register(RestApiCollector())
  register(DatabaseCollector())
  register(MessageQueueCollector())
  // ... weitere Collector
}
```

## Diagramm-Generator

```kotlin
class Level0DiagramGenerator(private val registry: Level0CollectorRegistry) {
  
  fun generate(project: Project): String {
    val sud = SystemUnderTest(
      name = project.name,
      description = "System under Development"
    )
    
    val elements = mutableListOf<Level0Element>()
    
    // Alle anwendbaren Collectors ausführen
    registry.getApplicableCollectors(project).forEach { collector ->
      elements.addAll(collector.collect(project))
    }
    
    // PlantUML generieren
    return buildString {
      appendLine("@startuml")
      appendLine("!theme plain")
      appendLine()
      appendLine("component \"${sud.name}\\n(${sud.description})\" as sud #LightBlue {")
      appendLine("}")
      appendLine()
      
      // Elemente gruppieren nach Typ
      elements.groupBy { it.type }.forEach { (type, typeElements) ->
        typeElements.forEach { element ->
          when (type) {
            Level0ElementType.SYSTEM -> 
              appendLine("cloud \"${element.name}\" as ${element.id} #LightYellow {")
            Level0ElementType.LIBRARY -> 
              appendLine("package \"${element.name}\" as ${element.id} #LightGray {")
            Level0ElementType.INTERFACE -> 
              appendLine("interface \"${element.name}\" as ${element.id} #Wheat {")
          }
          appendLine("}")
        }
        appendLine()
      }
      
      // Abhängigkeiten
      elements.forEach { element ->
        when (element.direction) {
          Direction.INCOMING -> 
            appendLine("sud --> ${element.id} : nutzt")
          Direction.OUTGOING -> 
            appendLine("sud ..> ${element.id} : bietet an")
        }
      }
      
      appendLine()
      appendLine("@enduml")
    }
  }
}
```

## Konfiguration (optional)

Der Nutzer kann Collectors ein-/ausschalten:

```yaml
# plantarch-level0.yml
level0:
  collectors:
    gradle:
      enabled: true
    maven:
      enabled: false  # Nicht Maven-Projekt
    rest-api:
      enabled: true
      exclude:
        - "localhost"  # Lokale Tests ausblenden
    database:
      enabled: true
```

## Vorteile dieses Ansatzes

1. **Erweiterbar:** Neue Collector können einfach hinzugefügt werden
2. **Modular:** Jeder Collector ist unabhängig und testbar
3. **Konfigurierbar:** Nutzer kann Collectors ein-/ausschalten
4. **Wiederverwendbar:** Collector können auch für andere Diagramm-Typen genutzt werden

## Nächste Schritte

1. **Interface definieren:** `Level0Collector`, `Level0Element`
2. **Erste Collector implementieren:** GradleCollector, MavenCollector
3. **Registry bauen:** `Level0CollectorRegistry`
4. **Diagramm-Generator:** PlantUML-Output
5. **UI-Integration:** Menupunkt "Level-0-Diagramm"

## Referenzen

- Konzept: `docs/level-zero-concept.md`
- Diagramm: `docs/level-0.puml`
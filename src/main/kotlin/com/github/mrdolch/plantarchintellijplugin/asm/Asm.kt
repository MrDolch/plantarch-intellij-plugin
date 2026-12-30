package com.github.mrdolch.plantarchintellijplugin.asm

import com.github.mrdolch.plantarchintellijplugin.level3.Level3ClassModel
import com.github.mrdolch.plantarchintellijplugin.level3.Level3CollectorRegistry
import com.github.mrdolch.plantarchintellijplugin.level3.Level3DiagramPipeline
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Path
import java.util.LinkedHashMap
import java.util.concurrent.ConcurrentHashMap
import java.util.jar.JarFile
import org.objectweb.asm.ClassReader

enum class DepKind {
  EXTENDS,
  IMPLEMENTS,
  FIELD_TYPE,
  METHOD_RET,
  METHOD_PARAM,
  ANNOTATION,
  METHOD_CALL,
  FIELD_ACCESS,
  INSN_TYPE,
  GENERIC,
}

data class Edge(val from: Klasse, val to: Klasse, val kind: DepKind, val name: String)

data class ClassDeps(val owner: Klasse, val deps: MutableSet<Edge> = linkedSetOf())

data class Klasse(
    val container: Container,
    val fullname: String,
    var klassenart: Klassenart,
    val fields: MutableSet<String> = mutableSetOf(),
    val methods: MutableSet<String> = mutableSetOf(),
    val simplename: String = fullname.substringAfterLast('.'),
    val packagename: String = fullname.substringBeforeLast('.', ""),
    val id: String = fullname.toMd5(),
) {
  /**
   * PlantUML-Deklaration dieser Klasse: Angezeigter Name ist der Kurzname, die
   * Entity-ID immer der md5-Alias — in allen ShowPackages-Modi. Dadurch ist
   * `data-entity` im SVG überall eindeutig und resolveSvgClassBox kann Klicks
   * modiunabhängig über den Alias auflösen.
   */
  fun toNameAsId() = "\"$simplename\" as $id"
}

enum class Klassenart(val umlTyp: String, val stereotyp: String = "<<$umlTyp>>") {
  ANNOTATION("annotation"),
  INTERFACE("interface"),
  ABSTRACT_CLASS("abstract class", "<<abstract>>"),
  CLASS("class"),
  ENUM("enum"),
  RECORD("record"),
}

data class Parameters(
    val title: String?,
    val caption: String?,
    val classesToAnalyze: Set<String> = emptySet(),
    val classesToHide: Set<String> = emptySet(),
    val markerClasses: MarkerClasses = MarkerClasses(emptySet()),
    val librariesToHide: Set<String> = emptySet(),
    val libraryPaths: Set<Path>,
    val classPaths: Set<Path>,
    val showLibraries: Boolean = false,
    val showPackages: ShowPackages = ShowPackages.NONE,
    val showUseByMethodNames: UseByMethodNames = UseByMethodNames.NONE,
    val targetPumlFile: String,
    val plantumlInlineOptions: String,
    val dependencyTypes: Set<DepKind>,
    /**
     * Set when the project failed to compile: the diagram then shows the compiler
     * errors as a note (between title and caption) instead of analyzed classes.
     * A non-null value means "build failed"; the list holds the captured compiler
     * messages and may be empty (e.g. when the build was aborted without messages).
     */
    val compileError: List<String>? = null,
    val buildErrorTitle: String = "<b>Build failed</b>",
    val buildErrorText: String =
        "The project could not be compiled, so no diagram could be generated.",
)

data class MarkerClasses(val values: Set<String>) {
  private val markerClasses = values.filter { !it.contains("*") }

  fun contains(klasse: Klasse): Boolean =
      markerClasses.contains(klasse.fullname) || markerClasses.contains(klasse.simplename)

  private val startsWith = values.filter { it.endsWith("*") }.map { it.removeSuffix("*") }
  private val endsWith = values.filter { it.startsWith("*") }.map { it.removePrefix("*") }

  fun getStereotypes(klasse: Klasse): Set<String> =
      (startsWith.filter { klasse.simplename.startsWith(it) } +
              endsWith.filter { klasse.simplename.endsWith(it) })
          .toSet()
}

enum class ShowPackages {
  NONE,
  NESTED,
  FLAT,
}

enum class UseByMethodNames {
  NONE,
  FOCUSED_ONLY,
  DEFINITION,
  ARROW,
}

data class Result(
    val deps: Set<ClassDeps>,
    val classesInDiagram: Set<String>,
    val containersInDiagram: Set<String>,
    val plantUml: String,
    val libraryPaths: Set<String>,
    val classPaths: Set<Path>,
)

object Asm {
  private const val OPTIONS = ClassReader.SKIP_DEBUG or ClassReader.SKIP_FRAMES

  private val pipeline = Level3DiagramPipeline(Level3CollectorRegistry.createDefault())

  /**
   * Rendert das Level-3-Diagramm (Klassendiagramm) für die übergebenen Parameter.
   *
   * Fassade: delegiert an die Level-3-Pipeline (Collectors → Modell →
   * Reinigung → Renderer). Der Scan-Kern [scanClassPath] bleibt erhalten.
   */
  fun renderDiagram(parameters: Parameters): Result = pipeline.generate(parameters)

  /**
   * Rendert ein bereits geliefertes Abhängigkeits-Set direkt (ohne Collectors).
   * Entrypoint für Tests und Direktaufrufe; delegiert an
   * Pipeline → [com.github.mrdolch.plantarchintellijplugin.level3.Level3ModelCleaner]
   * → [com.github.mrdolch.plantarchintellijplugin.level3.Level3PlantUmlRenderer].
   */
  fun toPlantUml(
      deps: Set<ClassDeps>,
      job: Parameters,
      promotedJarNames: Set<String>,
      containers: Containers,
  ): Result =
      pipeline.renderFromModel(
          Level3ClassModel(deps, job.classesToAnalyze, promotedJarNames, containers),
          job,
      )

  fun scanClassPath(containers: Containers, roots: Set<Path>): Set<ClassDeps> {
    val edges = ConcurrentHashMap.newKeySet<Edge>()
    val visitedOwners = ConcurrentHashMap.newKeySet<Klasse>()
    roots.parallelStream().forEach { root ->
      when {
        Files.isDirectory(root) ->
            Files.walk(root).use { stream ->
              stream
                  .filter { it.toString().endsWith(".class") }
                  .sorted()
                  .forEach { p -> collectEdges(containers, Files.newInputStream(p), edges, visitedOwners) }
            }

        root.toString().endsWith(".jar") ->
            JarFile(root.toFile()).use { jar ->
              jar.entries()
                  .asSequence()
                  .filter { it.name.endsWith(".class") }
                  .forEach { e -> collectEdges(containers, jar.getInputStream(e), edges, visitedOwners) }
            }
      }
    }

    // Gruppieren pro Owner. Besuchte Klassen ohne ausgehende Kanten bekommen
    // ebenfalls einen Eintrag (leere deps) — sonst tauchen z.B. leere
    // Marker-Interfaces bei einem Fokus nicht im Diagramm auf.
    val byOwner = LinkedHashMap<Klasse, MutableSet<Edge>>()
    edges.groupBy { it.from }.forEach { (from, es) -> byOwner[from] = es.toMutableSet() }
    visitedOwners.forEach { owner -> byOwner.getOrPut(owner) { linkedSetOf() } }
    return byOwner.map { (from, es) -> ClassDeps(from, es) }.toSet()
  }

  private fun collectEdges(
      containers: Containers,
      inputStream: InputStream,
      edges: MutableSet<Edge>,
      visitedOwners: MutableSet<Klasse>,
  ) =
      inputStream.use { ins ->
        ClassReader(ins).accept(ClassDependencyCollector(containers, edges, visitedOwners), OPTIONS)
      }
}
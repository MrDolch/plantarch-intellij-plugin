package com.github.mrdolch.plantarchintellijplugin.asm

import java.io.InputStream
import java.nio.file.Files
import java.nio.file.Path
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

  fun renderDiagram(parameters: Parameters): Result {
    parameters.compileError?.let { return compileErrorResult(parameters, it) }

    val containers = Containers()
    parameters.libraryPaths.forEach { containers.addLibrary(it) }
    parameters.classPaths.forEach { containers.addLibrary(it) }

    val promotedJars: Set<Path> =
        findJarsContainingClasses(parameters.libraryPaths, parameters.classesToAnalyze)

    val effectiveRoots = parameters.classPaths.toMutableSet().apply { addAll(promotedJars) }

    val classDeps = scanClassPath(containers, effectiveRoots)
    return toPlantUml(
        classDeps,
        parameters,
        promotedJars.map { it.fileName.toString() }.toSet(),
        containers,
    )
  }

  /**
   * Builds a diagram that only shows the build failure: a floating note with the
   * compiler errors between title and caption, right where the classes would be.
   */
  private fun compileErrorResult(job: Parameters, messages: List<String>): Result {
    val uml = StringBuilder("@startuml\n")
    job.title?.let { uml.appendLine("title\n$it\nendtitle") }
    uml.appendLine("note as PLANTARCH_BUILD_ERROR")
    uml.appendLine("  ${job.buildErrorTitle}")
    uml.appendLine("  ${job.buildErrorText}")
    if (messages.isNotEmpty()) {
      uml.appendLine("  ----")
      messages.forEach { uml.appendLine("  $it") }
    }
    uml.appendLine("end note")
    job.caption?.let { uml.appendLine("caption\n$it\nendcaption") }
    uml.appendLine(job.plantumlInlineOptions)
    uml.appendLine("@enduml")
    return Result(
        emptySet(),
        emptySet(),
        emptySet(),
        uml.toString(),
        emptySet(),
        job.classPaths,
    )
  }

  private fun findJarsContainingClasses(
      libraryPaths: Set<Path>,
      classesToAnalyze: Set<String>,
  ): Set<Path> {
    if (classesToAnalyze.isEmpty()) return emptySet()
    val wanted = classesToAnalyze.map { it.replace('.', '/') + ".class" }.toSet()
    val result = mutableSetOf<Path>()
    libraryPaths.forEach { p ->
      if (p.toString().endsWith(".jar")) {
        JarFile(p.toFile()).use { jar ->
          val hasAny = jar.entries().asSequence().any { e -> e.name in wanted }
          if (hasAny) result.add(p)
        }
      }
    }
    return result
  }

  fun scanClassPath(containers: Containers, roots: Set<Path>): Set<ClassDeps> {
    val edges = linkedSetOf<Edge>()
    roots.forEach { root ->
      when {
        Files.isDirectory(root) ->
            Files.walk(root).use { stream ->
              stream
                  .filter { it.toString().endsWith(".class") }
                  .sorted()
                  .forEach { p -> collectEdges(containers, Files.newInputStream(p), edges) }
            }

        root.toString().endsWith(".jar") ->
            JarFile(root.toFile()).use { jar ->
              jar.entries()
                  .asSequence()
                  .filter { it.name.endsWith(".class") }
                  .forEach { e -> collectEdges(containers, jar.getInputStream(e), edges) }
            }
      }
    }

    // Gruppieren pro Owner
    return edges
        .groupBy { it.from }
        .map { (from, es) -> ClassDeps(from, es.toMutableSet()) }
        .toSet()
  }

  private fun collectEdges(
      containers: Containers,
      inputStream: InputStream,
      edges: LinkedHashSet<Edge>,
  ) =
      inputStream.use { ins ->
        ClassReader(ins).accept(ClassDependencyCollector(containers, edges), OPTIONS)
      }

  fun toPlantUml(
      deps: Set<ClassDeps>,
      job: Parameters,
      promotedJarNames: Set<String>,
      containers: Containers,
  ): Result {
    job.compileError?.let { return compileErrorResult(job, it) }

    val classesToAnalyze = job.classesToAnalyze
    val mainDeps = deps.filter { classesToAnalyze.contains(it.owner.fullname) }
    val klassenInFocus = (mainDeps.map { it.owner }).toSet()
    val focusContainers = klassenInFocus.map { it.container }.toSet()

    fun allowContainer(c: Container): Boolean {
      if (c == Containers.UNKNOWN) return false
      val isJar = c.name.endsWith(".jar")
      // Erlaubt, wenn kein Jar ODER wenn Jar promoted ist (per Name) ODER wenn Container ein
      // Fokus-Container ist
      return !isJar || promotedJarNames.contains(c.name) || focusContainers.contains(c)
    }

    val visibleEdges =
        deps
            .flatMap { it.deps }
            .filter { job.dependencyTypes.contains(it.kind) }
            .filter { it.to != it.from }

    val klassenInDiagram =
        (klassenInFocus +
                visibleEdges
                    .filter { klassenInFocus.contains(it.to) }
                    .map { it.from }
                    .filter { allowContainer(it.container) } +
                visibleEdges
                    .filter { klassenInFocus.contains(it.from) }
                    .map { it.to }
                    .filter { allowContainer(it.container) })
            .filter { !job.classesToHide.contains(it.fullname) }
            .filter { !job.markerClasses.contains(it) }
            .toSet()

    val edgesInDiagram =
        visibleEdges
            .filter { klassenInDiagram.contains(it.from) }
            .filter { klassenInDiagram.contains(it.to) }

    val edgesToMarkers =
        deps
            .flatMap { it.deps }
            .filter { klassenInDiagram.contains(it.from) }
            .filter { job.markerClasses.contains(it.to) }
            .filter {
              it.kind == DepKind.IMPLEMENTS ||
                  it.kind == DepKind.EXTENDS ||
                  it.kind == DepKind.ANNOTATION ||
                  it.kind == DepKind.GENERIC
            }

    val uml = StringBuilder("@startuml\n")
    if (job.showPackages == ShowPackages.FLAT) uml.appendLine("set namespaceSeparator ::")
    if (job.showPackages == ShowPackages.NESTED) uml.appendLine("!pragma useIntermediatePackages false")

    // Klassen deklarieren. In FLAT/NESTED werden sie in manuellen Paket-Clustern
    // ausgegeben (beide: voller Paketpfad); die Deklaration selbst lautet in allen
    // Modi wie bei NONE: "<Kurzname>" as <md5>. Dadurch ist data-entity im SVG
    // überall eindeutig und das Klick-Handling (resolveSvgClassBox) kann in allen
    // Modi über den Alias auflösen.
    val clusterKeyOf: (Klasse) -> String = { klasse ->
      when (job.showPackages) {
        ShowPackages.FLAT, ShowPackages.NESTED -> klasse.packagename
        ShowPackages.NONE -> ""
      }
    }

    fun declarationOf(klasse: Klasse): String {
      val marker =
          (edgesToMarkers.filter { it.from == klasse }.map { "<<${it.to.simplename}>>" } +
                  job.markerClasses.getStereotypes(klasse).map { "<<$it>>" })
              .sorted()
              .distinct()
              .joinToString("")
      if (klassenInFocus.contains(klasse)) {
        val body =
            if (
                job.showUseByMethodNames == UseByMethodNames.FOCUSED_ONLY ||
                    job.showUseByMethodNames == UseByMethodNames.DEFINITION ||
                    job.showUseByMethodNames == UseByMethodNames.ARROW
            ) {
              val fields = klasse.fields.sorted().distinct().joinToString("") { "    $it\n" }
              val methods = klasse.methods.sorted().distinct().joinToString("") { "    $it\n" }
              if (methods.isEmpty()) "" else " {\n$fields    ---\n$methods}"
            } else ""
        return "${klasse.klassenart.umlTyp} ${klasse.toNameAsId()}<<inFocus>>$marker${klasse.klassenart.stereotyp}$body"
      }
      val members =
          edgesInDiagram
              .filter { it.kind == DepKind.FIELD_ACCESS || it.kind == DepKind.METHOD_CALL }
              .filter { it.to == klasse }
              .map { it.name }
              .distinct()
      // UML-Notation aus der Member-Liste der Zielklasse ergänzen; gematcht
      // wird über das Name-Token, da Annotationen wie {static} hinten hängen
      val pool = klasse.fields + klasse.methods
      val displayOf = { name: String ->
        pool.firstOrNull { it.split(' ').contains(name) } ?: name
      }
      val fields =
          members
              .filter { it.isNotEmpty() && it.subSequence(0, 1).matches("[A-Z]".toRegex()) }
              .map(displayOf)
              .sorted()
              .joinToString("") { "    $it\n" }
      val methods =
          members
              .filter { it.isEmpty() || !it.subSequence(0, 1).matches("[A-Z]".toRegex()) }
              .map(displayOf)
              .sorted()
              .joinToString("") { "    $it\n" }
      val body =
          if (members.isEmpty() || job.showUseByMethodNames != UseByMethodNames.DEFINITION) ""
          else " {\n$fields    ---\n$methods}"
      return "${klasse.klassenart.umlTyp} ${klasse.toNameAsId()}$marker${klasse.klassenart.stereotyp}$body"
    }

    val groupedByCluster = LinkedHashMap<String, MutableList<Klasse>>()
    klassenInDiagram.forEach {
      groupedByCluster.getOrPut(clusterKeyOf(it)) { mutableListOf() } += it
    }
    groupedByCluster.forEach { (cluster, klassen) ->
      if (cluster.isNotEmpty()) uml.appendLine("package \"$cluster\" {")
      klassen.forEach { uml.appendLine(declarationOf(it)) }
      if (cluster.isNotEmpty()) uml.appendLine("}")
    }

    // implements
    edgesInDiagram
        .filter { it.kind == DepKind.IMPLEMENTS }
        .map { "${it.from.id} -up-|> ${it.to.id}" }
        .distinct()
        .forEach { uml.appendLine(it) }

    // implements
    edgesInDiagram
        .filter { it.kind == DepKind.EXTENDS }
        .map { ("${it.from.id} .up.|> ${it.to.id}") }
        .distinct()
        .forEach { uml.appendLine(it) }

    // has and access
    edgesInDiagram
        .filter {
          it.kind == DepKind.GENERIC ||
              it.kind == DepKind.ANNOTATION ||
              it.kind == DepKind.FIELD_TYPE ||
              it.kind == DepKind.FIELD_ACCESS ||
              it.kind == DepKind.METHOD_RET ||
              it.kind == DepKind.METHOD_PARAM ||
              it.kind == DepKind.METHOD_CALL
        }
        .distinctBy { it.from to it.to }
        .filter {
          // TODO: filter all who already in implements in grandparents
          edgesInDiagram
              .filter { edge -> edge.kind == DepKind.EXTENDS || edge.kind == DepKind.IMPLEMENTS }
              .none { edge -> edge.to == it.to && edge.from == it.from }
        }
        .map { edge ->
          val toFields =
              edgesInDiagram
                  .filter { it.kind == DepKind.FIELD_ACCESS }
                  .filter { it.from == edge.from }
                  .filter { it.to == edge.to }
          val toMethods =
              edgesInDiagram
                  .filter { it.kind == DepKind.METHOD_CALL }
                  .filter { it.from == edge.from }
                  .filter { it.to == edge.to }
          val toMembers = (toMethods + toFields).map { it.name }.sorted().joinToString("\\n")
          val dotted = if (toMethods.isEmpty()) "[dotted]" else ""
          val up = if (edge.kind == DepKind.ANNOTATION) "up" else ""
          if (toMembers.isEmpty() || job.showUseByMethodNames != UseByMethodNames.ARROW)
              "${edge.from.id} .$dotted$up.> ${edge.to.id}"
          else
              "${edge.from.id} .$dotted$up.> ${edge.to.id} : $toMembers"
        }
        .forEach { uml.appendLine(it) }

    // libraries
    val jarContainers = containers.getJarContainers()

    val edgesToContainers =
        mainDeps
            .flatMap { it.deps }
            .filter { jarContainers.contains(it.to.container) }
            .filter { !job.librariesToHide.contains(it.to.container.name) }

    val usedLibraryPaths = mutableSetOf<Container>()
    if (job.showLibraries) {
      edgesToContainers
          .map { it.to.container }
          .distinct()
          .forEach { jar ->
            val klassenInDependency =
                edgesToContainers
                    .filter { dep -> dep.to.container == jar }
                    .filter { dep -> klassenInDiagram.contains(dep.from) }
                    .map { dep -> dep.to.fullname }
                    .sorted()
                    .distinct()
                    .joinToString("\n")
            uml.appendLine("object \"${jar.name}\" as ${jar.id} {\n$klassenInDependency\n}")
          }
      klassenInDiagram.forEach { klasse ->
        edgesToContainers
            .filter { edge -> edge.from == klasse }
            .map { edge -> edge.to.container }
            .distinct()
            .forEach { container ->
              usedLibraryPaths += container
              uml.appendLine("${klasse.id} ..> ${container.id}")
            }
      }
    }

    job.title?.let { uml.appendLine("title\n$it\nendtitle") }
    job.caption?.let { uml.appendLine("caption\n$it\nendcaption") }
    uml.appendLine(job.plantumlInlineOptions)
    uml.appendLine("@enduml")

    return Result(
        deps,
        klassenInDiagram.map { it.fullname }.toSet(),
        edgesToContainers.map { it.to.container.name }.toSet(),
        uml.toString(),
        usedLibraryPaths.map { it.name }.toSet(),
        job.classPaths,
    )
  }
}

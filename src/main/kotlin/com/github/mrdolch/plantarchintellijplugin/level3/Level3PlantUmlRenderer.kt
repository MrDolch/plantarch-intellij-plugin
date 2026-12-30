package com.github.mrdolch.plantarchintellijplugin.level3

import com.github.mrdolch.plantarchintellijplugin.asm.Container
import com.github.mrdolch.plantarchintellijplugin.asm.DepKind
import com.github.mrdolch.plantarchintellijplugin.asm.Klasse
import com.github.mrdolch.plantarchintellijplugin.asm.Parameters
import com.github.mrdolch.plantarchintellijplugin.asm.ShowPackages
import com.github.mrdolch.plantarchintellijplugin.asm.UseByMethodNames

/**
 * Ergebnis der PlantUML-Erzeugung: der Quelltext plus die im Diagramm
 * tatsächlich verwendeten Library-Container (für `Result.libraryPaths`).
 */
data class RenderedLevel3Diagram(
    val plantUml: String,
    val usedLibraryPaths: Set<Container>,
)

/**
 * Erzeugt den PlantUML-Quelltext für ein gereinigtes Level-3-Modell.
 *
 * Rein funktional — keine Filterung (siehe [Level3ModelCleaner]), keine I/O.
 * Bisher war diese Logik in `Asm.toPlantUml` fest verdrahtet; Deklarationen,
 * Cluster, Pfeile, Libraries und title/caption/Inline-Options bleiben
 * unverändert.
 */
class Level3PlantUmlRenderer {
  fun render(cleaned: CleanedLevel3Model, parameters: Parameters): RenderedLevel3Diagram {
    val klassenInFocus = cleaned.klassenInFocus
    val klassenInDiagram = cleaned.klassenInDiagram
    val edgesInDiagram = cleaned.edgesInDiagram
    val edgesToMarkers = cleaned.edgesToMarkers
    val edgesToContainers = cleaned.edgesToContainers

    val uml = StringBuilder("@startuml\n")
    if (parameters.showPackages == ShowPackages.FLAT) uml.appendLine("set namespaceSeparator ::")
    if (parameters.showPackages == ShowPackages.NESTED) uml.appendLine("!pragma useIntermediatePackages false")

    // Klassen deklarieren. In FLAT/NESTED werden sie in manuellen Paket-Clustern
    // ausgegeben (beide: voller Paketpfad); die Deklaration selbst lautet in allen
    // Modi wie bei NONE: "<Kurzname>" as <md5>. Dadurch ist data-entity im SVG
    // überall eindeutig und das Klick-Handling (resolveSvgClassBox) kann in allen
    // Modi über den Alias auflösen.
    val clusterKeyOf: (Klasse) -> String = { klasse ->
      when (parameters.showPackages) {
        ShowPackages.FLAT, ShowPackages.NESTED -> klasse.packagename
        ShowPackages.NONE -> ""
      }
    }

    fun declarationOf(klasse: Klasse): String {
      val marker =
          (edgesToMarkers.filter { it.from == klasse }.map { "<<${it.to.simplename}>>" } +
                  parameters.markerClasses.getStereotypes(klasse).map { "<<$it>>" })
              .sorted()
              .distinct()
              .joinToString("")
      if (klassenInFocus.contains(klasse)) {
        val body =
            if (
                parameters.showUseByMethodNames == UseByMethodNames.FOCUSED_ONLY ||
                    parameters.showUseByMethodNames == UseByMethodNames.DEFINITION ||
                    parameters.showUseByMethodNames == UseByMethodNames.ARROW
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
          if (members.isEmpty() || parameters.showUseByMethodNames != UseByMethodNames.DEFINITION) ""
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

    // extends
    edgesInDiagram
        .filter { it.kind == DepKind.EXTENDS }
        .map { "${it.from.id} -up-|> ${it.to.id}" }
        .distinct()
        .forEach { uml.appendLine(it) }

    // implements
    edgesInDiagram
        .filter { it.kind == DepKind.IMPLEMENTS }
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
          if (toMembers.isEmpty() || parameters.showUseByMethodNames != UseByMethodNames.ARROW)
              "${edge.from.id} .$dotted$up.> ${edge.to.id}"
          else
              "${edge.from.id} .$dotted$up.> ${edge.to.id} : $toMembers"
        }
        .forEach { uml.appendLine(it) }

    // libraries
    val usedLibraryPaths = mutableSetOf<Container>()
    if (parameters.showLibraries) {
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

    parameters.title?.let { uml.appendLine("title\n$it\nendtitle") }
    parameters.caption?.let { uml.appendLine("caption\n$it\nendcaption") }
    uml.appendLine(parameters.plantumlInlineOptions)
    uml.appendLine("@enduml")

    return RenderedLevel3Diagram(uml.toString(), usedLibraryPaths)
  }

  /**
   * Builds a diagram that only shows the build failure: a floating note with the
   * compiler errors between title and caption, right where the classes would be.
   */
  fun renderCompileError(parameters: Parameters, messages: List<String>): String {
    val uml = StringBuilder("@startuml\n")
    parameters.title?.let { uml.appendLine("title\n$it\nendtitle") }
    uml.appendLine("note as PLANTARCH_BUILD_ERROR")
    uml.appendLine("  ${parameters.buildErrorTitle}")
    uml.appendLine("  ${parameters.buildErrorText}")
    if (messages.isNotEmpty()) {
      uml.appendLine("  ----")
      messages.forEach { uml.appendLine("  $it") }
    }
    uml.appendLine("end note")
    parameters.caption?.let { uml.appendLine("caption\n$it\nendcaption") }
    uml.appendLine(parameters.plantumlInlineOptions)
    uml.appendLine("@enduml")
    return uml.toString()
  }
}
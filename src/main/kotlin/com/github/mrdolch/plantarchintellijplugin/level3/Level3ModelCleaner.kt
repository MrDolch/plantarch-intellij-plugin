package com.github.mrdolch.plantarchintellijplugin.level3

import com.github.mrdolch.plantarchintellijplugin.asm.ClassDeps
import com.github.mrdolch.plantarchintellijplugin.asm.Container
import com.github.mrdolch.plantarchintellijplugin.asm.Containers
import com.github.mrdolch.plantarchintellijplugin.asm.DepKind
import com.github.mrdolch.plantarchintellijplugin.asm.Edge
import com.github.mrdolch.plantarchintellijplugin.asm.Klasse
import com.github.mrdolch.plantarchintellijplugin.asm.Parameters

/**
 * Das gereinigte Level-3-Modell: die vom [Level3ModelCleaner] gefilterten
 * Klassen und Kanten, bereit für den [Level3PlantUmlRenderer].
 *
 * Listen bleiben Listen (kein Set), damit die Emissionsreihenfolge des
 * PlantUML-Textes identisch zur bisherigen `Asm.toPlantUml` bleibt.
 */
data class CleanedLevel3Model(
    val klassenInFocus: Set<Klasse>,
    val klassenInDiagram: Set<Klasse>,
    val edgesInDiagram: List<Edge>,
    val edgesToMarkers: List<Edge>,
    val edgesToContainers: List<Edge>,
)

/**
 * Reinigung des Level-3-Modells: Filterlogik, die bisher in `Asm.toPlantUml`
 * fest verdrahtet war.
 *
 * Rein funktional — keine PlantUML-Erzeugung, keine I/O. Damit ist die
 * Filterung (Fokus, dependencyTypes, classesToHide, markerClasses,
 * Jar-Promotion, librariesToHide) einzeln testbar.
 */
class Level3ModelCleaner {
  fun clean(model: Level3ClassModel, parameters: Parameters): CleanedLevel3Model {
    val classesToAnalyze = model.focusClasses
    val mainDeps = model.classDeps.filter { classesToAnalyze.contains(it.owner.fullname) }
    val klassenInFocus = (mainDeps.map { it.owner }).toSet()
    val focusContainers = klassenInFocus.map { it.container }.toSet()

    fun allowContainer(c: Container): Boolean {
      if (c == Containers.UNKNOWN) return false
      val isJar = c.name.endsWith(".jar")
      // Erlaubt, wenn kein Jar ODER wenn Jar promoted ist (per Name) ODER wenn Container ein
      // Fokus-Container ist
      return !isJar || model.promotedJars.contains(c.name) || focusContainers.contains(c)
    }

    val visibleEdges =
        model.classDeps
            .flatMap { it.deps }
            .filter { parameters.dependencyTypes.contains(it.kind) }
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
            .filter { !parameters.classesToHide.contains(it.fullname) }
            .filter { !parameters.markerClasses.contains(it) }
            .toSet()

    val edgesInDiagram =
        visibleEdges
            .filter { klassenInDiagram.contains(it.from) }
            .filter { klassenInDiagram.contains(it.to) }

    val edgesToMarkers =
        model.classDeps
            .flatMap { it.deps }
            .filter { klassenInDiagram.contains(it.from) }
            .filter { parameters.markerClasses.contains(it.to) }
            .filter {
              it.kind == DepKind.IMPLEMENTS ||
                  it.kind == DepKind.EXTENDS ||
                  it.kind == DepKind.ANNOTATION ||
                  it.kind == DepKind.GENERIC
            }

    // Library-Kanten: nur aus den Abhängigkeiten der Fokus-Klassen, nur in
    // registrierten Jar-Containern, ohne explizit versteckte Libraries.
    val jarContainers = model.containers.getJarContainers()
    val edgesToContainers =
        mainDeps
            .flatMap { it.deps }
            .filter { jarContainers.contains(it.to.container) }
            .filter { !parameters.librariesToHide.contains(it.to.container.name) }

    return CleanedLevel3Model(
        klassenInFocus = klassenInFocus,
        klassenInDiagram = klassenInDiagram,
        edgesInDiagram = edgesInDiagram,
        edgesToMarkers = edgesToMarkers,
        edgesToContainers = edgesToContainers,
    )
  }
}
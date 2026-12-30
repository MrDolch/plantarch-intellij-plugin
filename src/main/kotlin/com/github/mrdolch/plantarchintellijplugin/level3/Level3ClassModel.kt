package com.github.mrdolch.plantarchintellijplugin.level3

import com.github.mrdolch.plantarchintellijplugin.asm.ClassDeps
import com.github.mrdolch.plantarchintellijplugin.asm.Containers

/**
 * Internes Modell für Level-3-Diagramme (Klassen-Ebene): die von den
 * Collectors gelieferten Rohdaten, bevor sie gereinigt und gerendert werden.
 *
 * Die bestehenden Datentypen [ClassDeps]/`Klasse`/`Edge` werden wiederverwendet
 * — sie sind durch die bestehenden Tests abgedeckt.
 */
data class Level3ClassModel(
    val classDeps: Set<ClassDeps>,
    val focusClasses: Set<String>,
    val promotedJars: Set<String>,
    val containers: Containers,
)
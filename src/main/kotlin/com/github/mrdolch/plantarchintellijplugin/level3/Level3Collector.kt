package com.github.mrdolch.plantarchintellijplugin.level3

/**
 * Ein Level-3-Collector liefert Klassen-Abhängigkeiten aus einer bestimmten Quelle (aktuell:
 * ASM-Bytecode).
 *
 * Neue Quellen (PSI, Build-Dateien, ...) lassen sich als weitere Collectors hinzufügen, ohne
 * Cleaner, Renderer oder Pipeline anzupassen.
 */
interface Level3Collector {
  val id: String
  val displayName: String

  /**
   * Sammelt Klassen-Abhängigkeiten aus der Projektstruktur.
   *
   * @param request die analyserelevanten Angaben (Fokus, Classpath, Typen)
   * @return das ungereinigte Level-3-Modell
   */
  fun collect(request: Level3AnalysisRequest): Level3ClassModel

  /**
   * Ist dieser Collector für die aktuelle Anfrage relevant? (z.B. nur wenn kompilierter Bytecode
   * bzw. Library-Pfade vorhanden sind)
   */
  fun isApplicable(request: Level3AnalysisRequest): Boolean
}

package com.github.mrdolch.plantarchintellijplugin.level3.view

/**
 * Undo/Redo-Historie für den Diagramm-Zustand. Die Snapshots sind tiefe Kopien, weil
 * [OptionPanelState] veränderbare Collections enthält.
 */
class StateHistory(
  private val state: OptionPanelState,
  private val capacity: Int = DEFAULT_CAPACITY,
) {
  private val undoStack = ArrayDeque<OptionPanelState>()
  private val redoStack = ArrayDeque<OptionPanelState>()

  /** Führt [action] aus; merkt den vorherigen Zustand nur bei echter Änderung. */
  fun mutate(action: () -> Unit): Boolean {
    val before = state.copyForHistory()
    action()
    if (state == before) return false
    undoStack.addLast(before)
    while (undoStack.size > capacity) undoStack.removeFirst()
    redoStack.clear()
    return true
  }

  /** Liefert den letzten Undo-Schritt oder null, wenn nichts zu undo ist. */
  fun undo(): OptionPanelState? {
    val previous = undoStack.removeLastOrNull() ?: return null
    redoStack.addLast(state.copyForHistory())
    return previous
  }

  /** Liefert den nächsten Redo-Schritt oder null, wenn nichts zu redo ist. */
  fun redo(): OptionPanelState? {
    val next = redoStack.removeLastOrNull() ?: return null
    undoStack.addLast(state.copyForHistory())
    return next
  }

  val canUndo: Boolean
    get() = undoStack.isNotEmpty()

  val canRedo: Boolean
    get() = redoStack.isNotEmpty()

  companion object {
    const val DEFAULT_CAPACITY = 50
  }

  private fun OptionPanelState.copyForHistory(): OptionPanelState =
    copy(
      classesInDiagram = classesInDiagram.toMutableSet(),
      classesToAnalyze = classesToAnalyze.toMutableSet(),
      classesToHide = classesToHide.toMutableSet(),
      librariesToHide = librariesToHide.toMutableSet(),
      librariesDiscovered = librariesDiscovered.toMutableSet(),
      markerClasses = markerClasses.toMutableSet(),
      showDependencies = showDependencies.copy(),
      overriddenSettings = overriddenSettings?.toMutableSet(),
    )
}

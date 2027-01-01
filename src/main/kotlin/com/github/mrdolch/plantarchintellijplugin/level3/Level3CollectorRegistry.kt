package com.github.mrdolch.plantarchintellijplugin.level3

import com.github.mrdolch.plantarchintellijplugin.level3.collector.AsmBytecodeCollector

/**
 * Verwaltung der registrierten Level-3-Collectors.
 *
 * Neue Datenquellen (PSI, Build-Dateien, ...) werden hier registriert; Pipeline und Fassade ändern
 * sich nicht.
 */
class Level3CollectorRegistry(
  private val collectors: MutableList<Level3Collector> = mutableListOf(),
) {
  fun register(collector: Level3Collector) {
    collectors.add(collector)
  }

  fun unregister(collectorId: String) {
    collectors.removeAll { it.id == collectorId }
  }

  fun getCollectors(): List<Level3Collector> = collectors.toList()

  fun getApplicableCollectors(request: Level3AnalysisRequest): List<Level3Collector> =
    collectors.filter {
      it.isApplicable(request)
    }

  companion object {
    /** Registry mit den standardmäßig aktiven Collectors. */
    fun createDefault(): Level3CollectorRegistry =
      Level3CollectorRegistry().apply { register(AsmBytecodeCollector()) }
  }
}

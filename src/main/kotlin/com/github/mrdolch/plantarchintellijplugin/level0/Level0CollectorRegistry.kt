package com.github.mrdolch.plantarchintellijplugin.level0

import com.github.mrdolch.plantarchintellijplugin.level0.collector.DatabaseCollector
import com.github.mrdolch.plantarchintellijplugin.level0.collector.GradleCollector
import com.github.mrdolch.plantarchintellijplugin.level0.collector.MainMethodCollector
import com.github.mrdolch.plantarchintellijplugin.level0.collector.MavenCollector
import com.github.mrdolch.plantarchintellijplugin.level0.collector.MessageQueueCollector
import com.github.mrdolch.plantarchintellijplugin.level0.collector.PluginExtensionsCollector
import com.github.mrdolch.plantarchintellijplugin.level0.collector.RestApiCollector
import com.github.mrdolch.plantarchintellijplugin.level0.collector.ServiceCollector
import com.intellij.openapi.project.Project

/** Registry of all available Level-0 collectors. */
class Level0CollectorRegistry {
  private val collectors = mutableListOf<Level0Collector>()

  fun register(collector: Level0Collector) {
    collectors.removeAll { it.id == collector.id }
    collectors.add(collector)
  }

  fun unregister(collectorId: String) {
    collectors.removeAll { it.id == collectorId }
  }

  fun getCollectors(): List<Level0Collector> = collectors.toList()

  fun getApplicableCollectors(project: Project): List<Level0Collector> = collectors.filter {
    it.isApplicable(project)
  }

  fun getApplicableCollectors(context: Level0ProjectContext): List<Level0Collector> =
    collectors.filter { collector ->
      when (collector) {
        is ContextLevel0Collector -> collector.isApplicable(context)
        else -> false
      }
    }

  companion object {
    /** Registry with the default set of collectors. */
    fun default(): Level0CollectorRegistry =
      Level0CollectorRegistry().apply {
        register(GradleCollector())
        register(MavenCollector())
        register(RestApiCollector())
        register(DatabaseCollector())
        register(MessageQueueCollector())
        register(ServiceCollector())
        register(MainMethodCollector())
        register(PluginExtensionsCollector())
      }
  }
}

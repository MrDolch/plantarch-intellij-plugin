package com.github.mrdolch.plantarchintellijplugin.level3.view

import com.charleskorn.kaml.Yaml
import com.github.mrdolch.plantarchintellijplugin.I18n
import com.github.mrdolch.plantarchintellijplugin.asm.ShowPackages
import com.github.mrdolch.plantarchintellijplugin.asm.UseByMethodNames
import com.github.mrdolch.plantarchintellijplugin.configuration.Configuration
import com.github.mrdolch.plantarchintellijplugin.diagram.view.DiagramEditorProvider
import com.intellij.openapi.module.Module
import com.intellij.openapi.project.Project
import com.intellij.openapi.project.modules
import com.intellij.openapi.roots.CompilerModuleExtension
import com.intellij.openapi.roots.ModuleRootManager
import com.intellij.openapi.vfs.toNioPathOrNull
import java.io.File
import kotlin.io.path.absolutePathString
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.serialization.Serializable

@Serializable
data class Dependency(
  var classInheritance: Boolean = true,
  var classGenericType: Boolean = true,
  var classAnnotation: Boolean = true,
  var methodCall: Boolean = true,
  var methodParameterType: Boolean = true,
  var methodReturnType: Boolean = true,
  var fieldType: Boolean = true,
)

@Serializable
data class OptionPanelState(
  val projectName: String,
  val libraryPaths: Set<String>,
  val classPaths: Set<String>,
  val targetPumlFile: String,
  var title: String,
  var description: String,
  var plamtumlInlineOptions: String,
  var showPackages: ShowPackages,
  var showUseByMethodNames: UseByMethodNames = UseByMethodNames.NONE,
  var classesInDiagram: MutableSet<String>,
  var classesToAnalyze: MutableSet<String>,
  var classesToHide: MutableSet<String>,
  var librariesToHide: MutableSet<String>,
  var librariesDiscovered: MutableSet<String>,
  var markerClasses: MutableSet<String>,
  var showLibraries: Boolean = false,
  var showDependencies: Dependency = Dependency(),
  /**
   * Names of settings that are explicitly overridden for this diagram. A null set means the file
   * was written by an older plugin version and all global-capable values are local overrides.
   */
  var overriddenSettings: MutableSet<String>? = null,
) {
  fun toYaml(): String = Yaml.Companion.default.encodeToString(serializer(), this)

  fun isOverridden(setting: String): Boolean = overriddenSettings?.contains(setting) ?: true

  fun setOverridden(setting: String, overridden: Boolean) {
    val overrides =
      overriddenSettings ?: ALL_GLOBAL_SETTINGS.toMutableSet().also { overriddenSettings = it }
    if (overridden) overrides.add(setting) else overrides.remove(setting)
  }

  fun markOverridden(setting: String) = setOverridden(setting, true)

  fun resetToGlobal(setting: String, globals: Configuration) {
    setOverridden(setting, false)
    applyGlobalSettings(globals)
  }

  fun applyGlobalSettings(globals: Configuration) {
    if (!isOverridden(SETTING_PLANTUML_OPTIONS)) {
      plamtumlInlineOptions = globals.plantumlOptions
    }
    if (!isOverridden(SETTING_MARKER_CLASSES)) {
      markerClasses = parseMarkerClasses(globals.markerClasses)
    }
    if (!isOverridden(SETTING_SHOW_PACKAGES)) {
      showPackages = globals.showPackages
    }
    if (!isOverridden(SETTING_SHOW_METHODS)) {
      showUseByMethodNames = globals.showMethodNames
    }
    if (!isOverridden(SETTING_SHOW_LIBRARIES)) {
      showLibraries = globals.showLibraries
    }
  }

  companion object {
    const val MARKER_STARTCONFIG = "@startOptionPanelState"
    const val MARKER_ENDCONFIG = "@endOptionPanelState"

    const val SETTING_PLANTUML_OPTIONS = "plantumlOptions"
    const val SETTING_MARKER_CLASSES = "markerClasses"
    const val SETTING_SHOW_PACKAGES = "showPackages"
    const val SETTING_SHOW_METHODS = "showUseByMethodNames"
    const val SETTING_SHOW_LIBRARIES = "showLibraries"

    val ALL_GLOBAL_SETTINGS =
      listOf(
        SETTING_PLANTUML_OPTIONS,
        SETTING_MARKER_CLASSES,
        SETTING_SHOW_PACKAGES,
        SETTING_SHOW_METHODS,
        SETTING_SHOW_LIBRARIES,
      )

    private fun parseMarkerClasses(value: String): MutableSet<String> =
      value.split("\n").map { it.trim() }.filter { it.isNotEmpty() }.toMutableSet()

    fun createDefaultOptionPanelState(
      project: Project,
      className: String,
      configuration: Configuration,
    ): OptionPanelState =
      OptionPanelState(
        title = I18n.message("editor.default.title", className.substringAfterLast(".")),
        description = I18n.message("editor.default.caption", className),
        projectName = project.name,
        libraryPaths = project.modules.flatMap { it.getLibraryPath() }.toImmutableSet(),
        classPaths = project.modules.flatMap { it.getClasspath() }.toImmutableSet(),
        targetPumlFile =
          File.createTempFile(
              DiagramEditorProvider.FILE_PREFIX_DEPENDENCY_DIAGRAM,
              "." + DiagramEditorProvider.FILE_EXTENSION,
            )
            .canonicalPath,
        classesInDiagram = mutableSetOf(className),
        classesToAnalyze = mutableSetOf(className),
        librariesToHide = mutableSetOf("jrt.jar"),
        librariesDiscovered = mutableSetOf("jrt.jar"),
        classesToHide = mutableSetOf(),
        showPackages = configuration.showPackages,
        showUseByMethodNames = configuration.showMethodNames,
        markerClasses = parseMarkerClasses(configuration.markerClasses),
        plamtumlInlineOptions = configuration.plantumlOptions,
        showLibraries = configuration.showLibraries,
        showDependencies = Dependency(),
        overriddenSettings = mutableSetOf(),
      )

    // 1. Eigene kompilierten Klassen
    private fun Module.getClasspath(): Set<String> =
      setOfNotNull(
        CompilerModuleExtension.getInstance(this)
          ?.compilerOutputPath
          ?.toNioPathOrNull()
          ?.toString(),
      )

    // 2. Abhängigkeiten (Libraries, andere Module)
    private fun Module.getLibraryPath(): Set<String> =
      ModuleRootManager.getInstance(this)
        .orderEntries()
        .productionOnly()
        .classes()
        .roots
        .map { File(it.path).toPath() }
        .map { it.absolutePathString() }
        .map { it.removeSuffix("!") }
        .toSet()

    fun fromYaml(yaml: String, globals: Configuration? = null): OptionPanelState =
      Yaml(configuration = Yaml.default.configuration.copy(strictMode = false))
        .decodeFromString(serializer(), yaml)
        .also { state ->
          if (state.overriddenSettings == null) {
            state.overriddenSettings = ALL_GLOBAL_SETTINGS.toMutableSet()
          }
          if (globals != null) state.applyGlobalSettings(globals)
        }
  }
}

package com.github.mrdolch.plantarchintellijplugin.level3.view

import com.github.mrdolch.plantarchintellijplugin.asm.ShowPackages
import com.github.mrdolch.plantarchintellijplugin.asm.UseByMethodNames
import com.github.mrdolch.plantarchintellijplugin.configuration.Configuration
import com.github.mrdolch.plantarchintellijplugin.diagram.view.DiagramEditorProvider
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import java.io.File

class OptionPanelStateTest :
  StringSpec(
    {
      val testee =
        OptionPanelState(
          title = "Details of className",
          description = "Dependencies of className",
          projectName = "module.project.name",
          libraryPaths = setOf("libraryPaths"),
          classPaths = setOf("libraryPaths"),
          targetPumlFile =
            File.createTempFile(
                DiagramEditorProvider.FILE_PREFIX_DEPENDENCY_DIAGRAM,
                "." + DiagramEditorProvider.FILE_EXTENSION,
              )
              .canonicalPath,
          showPackages = ShowPackages.NESTED,
          showUseByMethodNames = UseByMethodNames.NONE,
          classesToAnalyze = mutableSetOf("className"),
          classesInDiagram = mutableSetOf("className"),
          librariesToHide = mutableSetOf(),
          librariesDiscovered = mutableSetOf(),
          classesToHide = mutableSetOf(),
          plamtumlInlineOptions = "",
          markerClasses = mutableSetOf(),
        )
      "should serialize to yaml" {
        val yaml = testee.toYaml()
        yaml.shouldContain("Details of className")
      }

      "default state uses global defaults without local overrides" {
        val globals =
          Configuration().apply {
            showPackages = ShowPackages.FLAT
            showMethodNames = UseByMethodNames.DEFINITION
            showLibraries = true
            markerClasses = "GlobalMarker"
            plantumlOptions = "global styles"
          }

        val state =
          testee.copy(
            showPackages = ShowPackages.NONE,
            showUseByMethodNames = UseByMethodNames.NONE,
            showLibraries = false,
            markerClasses = mutableSetOf("LocalMarker"),
            plamtumlInlineOptions = "local styles",
            overriddenSettings = mutableSetOf(),
          )
        state.applyGlobalSettings(globals)

        state.showPackages shouldBe ShowPackages.FLAT
        state.showUseByMethodNames shouldBe UseByMethodNames.DEFINITION
        state.showLibraries shouldBe true
        state.markerClasses shouldBe mutableSetOf("GlobalMarker")
        state.plamtumlInlineOptions shouldBe "global styles"
      }

      "local overrides survive global changes and can be reset" {
        val globals = Configuration().apply { showPackages = ShowPackages.FLAT }
        val state =
          testee.copy(
            showPackages = ShowPackages.NESTED,
            overriddenSettings = mutableSetOf(OptionPanelState.SETTING_SHOW_PACKAGES),
          )
        state.applyGlobalSettings(globals)

        state.showPackages shouldBe ShowPackages.NESTED
        state.resetToGlobal(OptionPanelState.SETTING_SHOW_PACKAGES, globals)
        state.showPackages shouldBe ShowPackages.FLAT
        state.isOverridden(OptionPanelState.SETTING_SHOW_PACKAGES) shouldBe false
      }

      "legacy yaml without override metadata treats values as local" {
        val legacy = testee.toYaml().replace("overriddenSettings: []\n", "")
        val state = OptionPanelState.fromYaml(legacy, Configuration())

        state.isOverridden(OptionPanelState.SETTING_SHOW_PACKAGES) shouldBe true
        state.showPackages shouldBe ShowPackages.NESTED
      }
    },
  )

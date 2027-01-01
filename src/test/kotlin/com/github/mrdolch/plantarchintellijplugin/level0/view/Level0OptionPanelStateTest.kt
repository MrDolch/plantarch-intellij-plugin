package com.github.mrdolch.plantarchintellijplugin.level0.view

import com.github.mrdolch.plantarchintellijplugin.level0.Level0Configuration
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

class Level0OptionPanelStateTest :
  StringSpec(
    {
      "default state reflects configuration and round-trips through YAML" {
        val configuration =
          Level0Configuration(
            collectors =
              mapOf(
                "gradle" to Level0Configuration.CollectorConfig(enabled = false),
                "database" to
                  Level0Configuration.CollectorConfig(
                    enabled = true,
                    exclude = listOf("localhost", "test-db"),
                  ),
              ),
          )
        val state =
          Level0OptionPanelState.createDefault(
            projectName = "Demo",
            targetPlantarchFile = "/tmp/level-0-diagram.plantarch",
            configuration = configuration,
          )

        state.enabledCollectors shouldNotContain "gradle"
        state.enabledCollectors shouldContain "database"
        state.collectorExcludes["database"] shouldBe "localhost, test-db"

        val restored = Level0OptionPanelState.fromYaml(state.toYaml())
        restored shouldBe state

        val converted = restored.toConfiguration()
        converted.isEnabled("gradle") shouldBe false
        converted.isEnabled("maven") shouldBe true
        converted.excludes("database") shouldBe listOf("localhost", "test-db")
      }

      "plantarch content embeds yaml state after the PlantUML source" {
        val state =
          Level0OptionPanelState(
            projectName = "Demo",
            targetPlantarchFile = "/tmp/level-0-diagram.plantarch",
          )
        val content = Level0OptionPanelState.buildPlantarchContent("@startuml\n@enduml", state)

        content shouldContain Level0OptionPanelState.MARKER_STARTCONFIG
        content shouldContain Level0OptionPanelState.MARKER_ENDCONFIG
        val yaml =
          content
            .substringAfter(Level0OptionPanelState.MARKER_STARTCONFIG)
            .substringBefore(Level0OptionPanelState.MARKER_ENDCONFIG)
        Level0OptionPanelState.fromYaml(yaml).projectName shouldBe "Demo"
      }

      "states saved before a collector existed enable it on load" {
        // Serialized by an older plugin version: no knownCollectorIds field and
        // an enabledCollectors set that predates the main-method collector.
        val legacy =
          """
          projectName: Demo
          targetPlantarchFile: /tmp/level-0-diagram.plantarch
          enabledCollectors:
            - gradle
            - maven
            - rest-api
            - database
            - message-queue
            - service
          """
            .trimIndent()

        val state = Level0OptionPanelState.fromYaml(legacy)

        state.enabledCollectors shouldContain "main-method"
        state.toConfiguration().isEnabled("main-method") shouldBe true
        // The migrated state records the full known set, so a later save keeps
        // an explicit disable stable instead of re-enabling on every load.
        val reloaded = Level0OptionPanelState.fromYaml(state.toYaml())
        reloaded.enabledCollectors shouldContain "main-method"
      }

      "legacy states keep collectors with exclude patterns disabled" {
        val legacy =
          """
          projectName: Demo
          targetPlantarchFile: /tmp/level-0-diagram.plantarch
          enabledCollectors:
            - gradle
          collectorExcludes:
            database: localhost
          """
            .trimIndent()

        val state = Level0OptionPanelState.fromYaml(legacy)

        // database is referenced by the saved state, so it was known and stays
        // disabled; main-method is unknown to the state and gets enabled.
        state.enabledCollectors shouldNotContain "database"
        state.toConfiguration().isEnabled("database") shouldBe false
        state.enabledCollectors shouldContain "main-method"
      }

      "collectors disabled in a saved state stay disabled" {
        val configuration =
          Level0Configuration(
            collectors =
              mapOf(
                "main-method" to Level0Configuration.CollectorConfig(enabled = false),
              ),
          )
        val state =
          Level0OptionPanelState.createDefault(
            projectName = "Demo",
            targetPlantarchFile = "/tmp/level-0-diagram.plantarch",
            configuration = configuration,
          )

        val restored = Level0OptionPanelState.fromYaml(state.toYaml())

        restored.enabledCollectors shouldNotContain "main-method"
        restored.toConfiguration().isEnabled("main-method") shouldBe false
      }
    },
  )

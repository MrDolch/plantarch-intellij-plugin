package com.github.mrdolch.plantarchintellijplugin.diagram.view

import com.github.mrdolch.plantarchintellijplugin.level0.Level0Configuration
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

class Level0OptionPanelStateTest :
    StringSpec({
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
                    )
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
        val content =
            Level0OptionPanelState.buildPlantarchContent("@startuml\n@enduml", state)

        content shouldContain Level0OptionPanelState.MARKER_STARTCONFIG
        content shouldContain Level0OptionPanelState.MARKER_ENDCONFIG
        val yaml =
            content
                .substringAfter(Level0OptionPanelState.MARKER_STARTCONFIG)
                .substringBefore(Level0OptionPanelState.MARKER_ENDCONFIG)
        Level0OptionPanelState.fromYaml(yaml).projectName shouldBe "Demo"
      }
    })

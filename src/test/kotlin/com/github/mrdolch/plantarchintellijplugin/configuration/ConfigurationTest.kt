package com.github.mrdolch.plantarchintellijplugin.configuration

import com.github.mrdolch.plantarchintellijplugin.asm.ShowPackages
import com.github.mrdolch.plantarchintellijplugin.asm.UseByMethodNames
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain

class ConfigurationTest :
  StringSpec(
    {
      "default showMethodNames is FOCUSED_ONLY" {
        val config = Configuration()
        config.showMethodNames shouldBe UseByMethodNames.FOCUSED_ONLY
      }

      "default showPackages is NONE" {
        val config = Configuration()
        config.showPackages shouldBe ShowPackages.NONE
      }

      "default plantumlOptions contains expected style" {
        val config = Configuration()
        config.plantumlOptions shouldContain "skinparam linetype polyline"
        config.plantumlOptions shouldContain "!pragma layout smetana"
        config.plantumlOptions shouldContain ".inFocus"
        config.plantumlOptions shouldContain "BackgroundColor LightYellow"
      }

      "default markerClasses contains Serializable and Stateless" {
        val config = Configuration()
        config.markerClasses shouldContain "Serializable"
        config.markerClasses shouldContain "Stateless"
      }

      "showMethodNames can be changed" {
        val config = Configuration()
        config.showMethodNames = UseByMethodNames.DEFINITION
        config.showMethodNames shouldBe UseByMethodNames.DEFINITION
      }

      "showLibraries default and level0 defaults can be changed" {
        val config = Configuration()
        config.showLibraries shouldBe false
        config.showLibraries = true
        config.showLibraries shouldBe true
        config.level0PlantumlOptions = "custom level0"
        config.level0PlantumlOptions shouldBe "custom level0"
      }

      "showPackages can be changed" {
        val config = Configuration()
        config.showPackages = ShowPackages.FLAT
        config.showPackages shouldBe ShowPackages.FLAT
      }

      "plantumlOptions can be changed" {
        val config = Configuration()
        val customOptions = "custom options"
        config.plantumlOptions = customOptions
        config.plantumlOptions shouldBe customOptions
      }

      "markerClasses can be changed" {
        val config = Configuration()
        val customMarkers = "CustomMarker\nAnotherMarker"
        config.markerClasses = customMarkers
        config.markerClasses shouldBe customMarkers
      }

      "Configuration instances are independent" {
        val config1 = Configuration()
        val config2 = Configuration()

        config1.showMethodNames = UseByMethodNames.DEFINITION
        config2.showMethodNames shouldBe UseByMethodNames.FOCUSED_ONLY

        config1.showPackages = ShowPackages.FLAT
        config2.showPackages shouldBe ShowPackages.NONE
      }
    },
  )

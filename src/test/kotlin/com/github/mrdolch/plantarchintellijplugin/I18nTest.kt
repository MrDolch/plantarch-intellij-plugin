package com.github.mrdolch.plantarchintellijplugin

import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import java.io.InputStreamReader
import java.util.Locale
import java.util.Properties
import java.util.ResourceBundle

class I18nTest :
  StringSpec(
    {
      fun keys(resource: String): Map<String, String> {
        val properties = Properties()
        I18n::class.java.classLoader.getResourceAsStream(resource)!!.use { stream ->
          properties.load(InputStreamReader(stream, Charsets.UTF_8))
        }
        return properties.stringPropertyNames().associateWith { properties.getProperty(it) }
      }

      val base = keys("messages/i18n.properties")
      val german = keys("messages/i18n_de.properties")
      val locales =
        listOf(
          "ar",
          "cs",
          "da",
          "de",
          "eo",
          "es",
          "fi",
          "fr",
          "he",
          "hu",
          "it",
          "ja",
          "ko",
          "nb",
          "nl",
          "pl",
          "pt",
          "ru",
          "sv",
          "th",
          "uk",
          "zh",
        )

      "all locale bundles define the same keys with non-blank values" {
        locales.forEach { locale ->
          val bundle = keys("messages/i18n_$locale.properties")
          bundle.keys shouldBe base.keys
          bundle.filterValues { it.isBlank() }.keys.shouldBeEmpty()
        }
      }

      "placeholders match across locales" {
        val placeholder = Regex("\\{\\d+\\}")
        locales.forEach { locale ->
          val bundle = keys("messages/i18n_$locale.properties")
          base.forEach { (key, value) ->
            placeholder.findAll(value).map { it.value }.toSet() shouldBe
              placeholder.findAll(bundle.getValue(key)).map { it.value }.toSet()
          }
        }
      }

      "I18n resolves default messages and substitutes parameters" {
        I18n.message("action.PlantArch.ShowDiagram.text") shouldBe
          base.getValue("action.PlantArch.ShowDiagram.text")
        I18n.message("editor.default.title", "Foo") shouldBe
          base.getValue("editor.default.title").replace("{0}", "Foo")
      }

      "German bundle is resolved for the German locale" {
        val germanBundle = ResourceBundle.getBundle("messages.i18n", Locale.GERMAN)
        germanBundle.getString("action.PlantArch.ShowDiagram.text") shouldBe
          german.getValue("action.PlantArch.ShowDiagram.text")
      }

      "every action id in plugin.xml has an action.<id>.text bundle key" {
        val pluginXml = I18n::class.java.classLoader.getResource("META-INF/plugin.xml")!!.readText()
        val actionTags = Regex("<action\\b[^>]*>").findAll(pluginXml).map { it.value }.toList()
        actionTags.shouldNotBeEmpty()
        actionTags.forEach { tag ->
          val id = Regex("\\bid=\"([^\"]+)\"").find(tag)!!.groupValues[1]
          tag shouldNotContain "key="
          base.keys shouldContain "action.$id.text"
        }
      }
    },
  )

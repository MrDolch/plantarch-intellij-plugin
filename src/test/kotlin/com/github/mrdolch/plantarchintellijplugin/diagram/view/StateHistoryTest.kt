package com.github.mrdolch.plantarchintellijplugin.diagram.view

import com.github.mrdolch.plantarchintellijplugin.asm.ShowPackages
import com.github.mrdolch.plantarchintellijplugin.asm.UseByMethodNames
import io.kotest.core.spec.style.StringSpec
import io.kotest.matchers.shouldBe

class StateHistoryTest :
    StringSpec({
      fun state(title: String = "Anfang") =
          OptionPanelState(
              projectName = "Test",
              libraryPaths = emptySet(),
              classPaths = emptySet(),
              classesToAnalyze = mutableSetOf("A"),
              classesInDiagram = mutableSetOf("A"),
              classesToHide = mutableSetOf(),
              targetPumlFile = "n/a",
              showPackages = ShowPackages.NONE,
              librariesToHide = mutableSetOf(),
              librariesDiscovered = mutableSetOf(),
              title = title,
              description = "Description",
              showUseByMethodNames = UseByMethodNames.NONE,
              plamtumlInlineOptions = "",
              markerClasses = mutableSetOf(),
          )

      "records a change and returns the previous state on undo" {
        val s = state()
        val history = StateHistory(s)
        history.mutate { s.title = "Neu" } shouldBe true
        history.canUndo shouldBe true
        history.undo()!!.title shouldBe "Anfang"
      }

      "does not record a mutation that changes nothing" {
        val s = state()
        val history = StateHistory(s)
        history.mutate { s.title = "Anfang" } shouldBe false
        history.canUndo shouldBe false
        history.undo() shouldBe null
      }

      "walks undo and redo through multiple steps" {
        val s = state()
        val history = StateHistory(s)
        history.mutate { s.title = "Eins" }
        history.mutate { s.title = "Zwei" }
        // anwenden wie es der DiagramEditor macht, damit der Redo-Stapel
        // den echten Zyklus abbildet
        s.title = history.undo()!!.title
        s.title shouldBe "Eins"
        s.title = history.undo()!!.title
        s.title shouldBe "Anfang"
        history.canUndo shouldBe false
        history.undo() shouldBe null
        s.title = history.redo()!!.title
        s.title shouldBe "Eins"
        s.title = history.redo()!!.title
        s.title shouldBe "Zwei"
        history.canRedo shouldBe false
        history.redo() shouldBe null
      }

      "keeps snapshots isolated from later mutations" {
        val s = state()
        val history = StateHistory(s)
        history.mutate { s.classesToAnalyze.add("B") }
        history.mutate { s.classesToAnalyze.add("C") }
        // strikt: eine flache Kopie hätte noch "C" drin (Aliasing auf die
        // Live-Collection)
        history.undo()!!.classesToAnalyze shouldBe setOf("A", "B")
        history.redo()!!.classesToAnalyze shouldBe setOf("A", "B", "C")
      }

      "keeps the dependency flags isolated" {
        val s = state()
        val history = StateHistory(s)
        history.mutate { s.showDependencies.methodCall = false }
        history.undo()!!.showDependencies.methodCall shouldBe true
      }

      "trims the oldest entry beyond the capacity" {
        val s = state()
        val history = StateHistory(s, capacity = 2)
        history.mutate { s.title = "1" }
        history.mutate { s.title = "2" }
        history.mutate { s.title = "3" }
        history.undo()!!.title shouldBe "2"
        history.undo()!!.title shouldBe "1"
        history.canUndo shouldBe false
      }

      "clears the redo stack on a new mutation" {
        val s = state()
        val history = StateHistory(s)
        history.mutate { s.title = "Eins" }
        history.mutate { s.title = "Zwei" }
        history.undo()
        history.canRedo shouldBe true
        history.mutate { s.title = "Drei" }
        history.canRedo shouldBe false
      }

      "undo and redo on an empty history are no-ops" {
        val history = StateHistory(state())
        history.canUndo shouldBe false
        history.canRedo shouldBe false
        history.undo() shouldBe null
        history.redo() shouldBe null
      }
    })
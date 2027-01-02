package com.github.mrdolch.plantarchintellijplugin.configuration

import com.github.mrdolch.plantarchintellijplugin.I18n
import com.github.mrdolch.plantarchintellijplugin.asm.ShowPackages
import com.github.mrdolch.plantarchintellijplugin.asm.UseByMethodNames
import com.github.mrdolch.plantarchintellijplugin.level0.Level0CollectorRegistry
import com.intellij.openapi.options.BaseConfigurable
import com.intellij.openapi.options.SearchableConfigurable
import com.intellij.openapi.ui.ComboBox
import com.intellij.ui.components.JBScrollPane
import com.intellij.uiDesigner.core.GridConstraints
import com.intellij.uiDesigner.core.GridLayoutManager
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import java.awt.Dimension
import java.awt.Font
import java.awt.GridBagConstraints
import java.awt.GridBagLayout
import javax.swing.*

internal class ConfigurationPanel : BaseConfigurable(), SearchableConfigurable {
  private val panel: JPanel = JPanel()
  private val showMethodNamesDropdown = ComboBox(UseByMethodNames.entries.toTypedArray())
  private val showPackagesDropdown = ComboBox(ShowPackages.entries.toTypedArray())
  private val showLibraries = JCheckBox()
  private val plantumlOptions: JTextArea = JTextArea()
  private val markerClasses: JTextArea = JTextArea()
  private val level0PlantumlOptions: JTextArea = JTextArea()
  private val collectorCheckboxes = linkedMapOf<String, JCheckBox>()
  private val collectorExcludes = linkedMapOf<String, JTextField>()

  private val service: PersistConfigurationService
    get() = PersistConfigurationService.getInstance()

  override fun getId(): String = "plantarch-live-analyzer.settings"

  override fun getDisplayName(): String = I18n.message("configurable.plantarch.displayName")

  override fun apply() {
    val configuration = service.state
    configuration.showMethodNames = showMethodNamesDropdown.selectedItem as UseByMethodNames
    configuration.showPackages = showPackagesDropdown.selectedItem as ShowPackages
    configuration.showLibraries = showLibraries.isSelected
    configuration.plantumlOptions = plantumlOptions.text
    configuration.markerClasses = markerClasses.text
    configuration.level0PlantumlOptions = level0PlantumlOptions.text
    configuration.level0EnabledCollectors =
      collectorCheckboxes.filterValues { it.isSelected }.keys.toMutableSet()
    configuration.level0CollectorExcludes =
      collectorExcludes
        .mapValues { (_, field) -> field.text }
        .filterValues { it.isNotBlank() }
        .toMutableMap()
  }

  override fun reset() {
    val configuration = service.state
    showMethodNamesDropdown.selectedItem = configuration.showMethodNames
    showPackagesDropdown.selectedItem = configuration.showPackages
    showLibraries.isSelected = configuration.showLibraries
    plantumlOptions.text = configuration.plantumlOptions
    plantumlOptions.caretPosition = 0
    markerClasses.text = configuration.markerClasses
    markerClasses.caretPosition = 0
    level0PlantumlOptions.text = configuration.level0PlantumlOptions
    level0PlantumlOptions.caretPosition = 0
    collectorCheckboxes.forEach { (id, checkbox) ->
      checkbox.isSelected = id in configuration.level0EnabledCollectors
    }
    collectorExcludes.forEach { (id, field) ->
      field.text = configuration.level0CollectorExcludes[id].orEmpty()
    }
  }

  override fun isModified(): Boolean {
    val configuration = service.state
    return plantumlOptions.text != configuration.plantumlOptions ||
      markerClasses.text != configuration.markerClasses ||
      level0PlantumlOptions.text != configuration.level0PlantumlOptions ||
      showMethodNamesDropdown.selectedItem != configuration.showMethodNames ||
      showPackagesDropdown.selectedItem != configuration.showPackages ||
      showLibraries.isSelected != configuration.showLibraries ||
      collectorCheckboxes.any { (id, checkbox) ->
        checkbox.isSelected != (id in configuration.level0EnabledCollectors)
      } ||
      collectorExcludes.any { (id, field) ->
        field.text != configuration.level0CollectorExcludes[id].orEmpty()
      }
  }

  override fun createComponent(): JComponent {
    val monospacedFont = Font(Font.MONOSPACED, Font.PLAIN, plantumlOptions.font.size)
    plantumlOptions.setFont(monospacedFont)
    markerClasses.setFont(monospacedFont)
    level0PlantumlOptions.setFont(monospacedFont)

    val plantumlOptionsPane =
      JBScrollPane(
          plantumlOptions,
          JScrollPane.VERTICAL_SCROLLBAR_ALWAYS,
          JScrollPane.HORIZONTAL_SCROLLBAR_ALWAYS,
        )
        .apply { preferredSize = Dimension(preferredSize.width, 350) }

    val markerClassesPane =
      JBScrollPane(
          markerClasses,
          JScrollPane.VERTICAL_SCROLLBAR_ALWAYS,
          JScrollPane.HORIZONTAL_SCROLLBAR_ALWAYS,
        )
        .apply { preferredSize = Dimension(preferredSize.width, 120) }

    val level0PlantumlPane =
      JBScrollPane(
          level0PlantumlOptions,
          JScrollPane.VERTICAL_SCROLLBAR_ALWAYS,
          JScrollPane.HORIZONTAL_SCROLLBAR_ALWAYS,
        )
        .apply { preferredSize = Dimension(preferredSize.width, 100) }

    val collectorsPane =
      JBScrollPane(buildCollectorsPanel()).apply {
        preferredSize = Dimension(preferredSize.width, 240)
      }

    panel.layout = GridLayoutManager(13, 2, JBUI.emptyInsets(), -1, -1)
    var currentRow = 0
    panel.add(JLabel(I18n.message("settings.label.default.show.methods")), left(++currentRow))
    panel.add(showMethodNamesDropdown, right(currentRow, Dimension(50, 50)))
    panel.add(JLabel(I18n.message("settings.label.default.show.packages")), left(++currentRow))
    panel.add(showPackagesDropdown, right(currentRow, Dimension(50, 50)))
    panel.add(JLabel(I18n.message("settings.label.default.show.libraries")), left(++currentRow))
    panel.add(showLibraries, right(currentRow, Dimension(50, 50)))
    panel.add(JLabel(I18n.message("settings.label.marker.classes")), left(++currentRow))
    panel.add(markerClassesPane, right(currentRow, Dimension(50, 50)))
    panel.add(JLabel(I18n.message("settings.label.plantuml.inline.options")), left(++currentRow))
    panel.add(plantumlOptionsPane, right(currentRow, Dimension(50, 50)))
    panel.add(JLabel(I18n.message("settings.label.level0.plantuml.options")), left(++currentRow))
    panel.add(level0PlantumlPane, right(currentRow, Dimension(50, 50)))
    panel.add(JLabel(I18n.message("level0.option.panel.border.collectors")), left(++currentRow))
    panel.add(collectorsPane, right(currentRow, Dimension(50, 50)))
    return panel
  }

  private fun buildCollectorsPanel(): JPanel {
    val collectors = JPanel(GridBagLayout())
    var row = 0
    val registry = Level0CollectorRegistry.default().getCollectors()
    val configuration = service.state
    registry.forEach { collector ->
      val checkbox =
        JCheckBox("${collector.displayName} (${collector.id})").apply {
          isSelected = collector.id in configuration.level0EnabledCollectors
        }
      collectorCheckboxes[collector.id] = checkbox

      val excludeField =
        JTextField(configuration.level0CollectorExcludes[collector.id].orEmpty()).apply {
          toolTipText = I18n.message("level0.option.panel.exclude.tooltip")
        }
      collectorExcludes[collector.id] = excludeField

      collectors.add(
        checkbox,
        GridBagConstraints().apply {
          insets = JBUI.insets(2)
          gridx = 0
          gridy = row
          anchor = GridBagConstraints.WEST
        },
      )
      collectors.add(
        excludeField,
        GridBagConstraints().apply {
          insets = JBUI.insets(2)
          gridx = 1
          gridy = row
          weightx = 1.0
          fill = GridBagConstraints.HORIZONTAL
        },
      )
      row++
    }
    return JPanel(BorderLayout()).apply { add(collectors, BorderLayout.NORTH) }
  }

  private fun left(row: Int) =
    GridConstraints(
      row,
      0,
      1,
      1,
      GridConstraints.ANCHOR_WEST,
      GridConstraints.FILL_NONE,
      GridConstraints.SIZEPOLICY_FIXED,
      GridConstraints.SIZEPOLICY_FIXED,
      null,
      null,
      null,
      0,
      false,
    )

  private fun right(row: Int, minimumSize: Dimension? = null) =
    GridConstraints(
      row,
      1,
      1,
      1,
      GridConstraints.ANCHOR_WEST,
      GridConstraints.FILL_HORIZONTAL,
      GridConstraints.SIZEPOLICY_CAN_GROW,
      GridConstraints.SIZEPOLICY_CAN_GROW,
      minimumSize,
      null,
      null,
      0,
      false,
    )
}

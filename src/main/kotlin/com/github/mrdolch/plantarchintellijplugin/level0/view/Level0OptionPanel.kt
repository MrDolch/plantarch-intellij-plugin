package com.github.mrdolch.plantarchintellijplugin.level0.view

import com.github.mrdolch.plantarchintellijplugin.I18n
import com.github.mrdolch.plantarchintellijplugin.configuration.Configuration
import com.github.mrdolch.plantarchintellijplugin.diagram.view.createResetButton
import com.github.mrdolch.plantarchintellijplugin.level0.Level0CollectorRegistry
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import java.awt.GridBagConstraints
import java.awt.GridBagLayout
import java.awt.event.FocusAdapter
import java.awt.event.FocusEvent
import javax.swing.BorderFactory
import javax.swing.JButton
import javax.swing.JCheckBox
import javax.swing.JComponent
import javax.swing.JLabel
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JTextArea
import javax.swing.JTextField

class Level0OptionPanel(
  val state: Level0OptionPanelState,
  val onChange: () -> Unit,
  private val globals: Configuration = Configuration(),
) : JPanel() {

  private var syncingOverrideUi = false

  val titleField =
    JTextField(state.title).apply {
      addActionListener {
        if (state.title != text) {
          state.title = text
          onChange()
        }
      }
    }
  val captionArea = textArea(state.caption, 3) { value -> state.caption = value }
  val stylesArea =
    textArea(state.plantumlInlineOptions, 10) { value ->
      if (value != state.plantumlInlineOptions) {
        state.plantumlInlineOptions = value
        state.setOverridden(Level0OptionPanelState.SETTING_PLANTUML_OPTIONS, true)
        syncOverrideControls()
      }
    }
  val collectorCheckboxes = linkedMapOf<String, JCheckBox>()
  val excludeFields = linkedMapOf<String, JTextField>()

  private val collectorsReset = createResetButton(I18n.message("settings.reset.global"))
  private val stylesReset = createResetButton(I18n.message("settings.reset.global"))

  init {
    bindReset(collectorsReset, Level0OptionPanelState.SETTING_COLLECTORS)
    bindReset(stylesReset, Level0OptionPanelState.SETTING_PLANTUML_OPTIONS)
    syncOverrideControls()

    layout = BorderLayout()
    val content =
      JPanel(GridBagLayout()).apply {
        border = BorderFactory.createTitledBorder(I18n.message("level0.option.panel.title"))
        var row = 0
        addRow(JLabel(I18n.message("level0.option.panel.label.title")), titleField, row++)
        addFullWidth(
          JPanel(BorderLayout()).apply {
            border = BorderFactory.createTitledBorder(I18n.message("option.panel.border.caption"))
            add(JScrollPane(captionArea), BorderLayout.CENTER)
          },
          row++,
        )
        addFullWidth(
          overrideSection(
            I18n.message("level0.option.panel.border.collectors"),
            collectorsReset,
            JScrollPane(buildCollectorsPanel()),
          ),
          row++,
        )
        addFullWidth(
          overrideSection(
            I18n.message("option.panel.border.styles"),
            stylesReset,
            JScrollPane(stylesArea),
          ),
          row++,
        )
      }
    add(JScrollPane(content), BorderLayout.NORTH)
  }

  private fun bindReset(reset: JButton, setting: String) {
    reset.addActionListener {
      if (syncingOverrideUi) return@addActionListener
      state.resetToGlobal(setting, globals)
      syncOverrideControls()
      syncFieldsFromState()
      onChange()
    }
  }

  private fun overrideSection(title: String, reset: JButton, content: JComponent): JPanel =
    JPanel(BorderLayout()).apply {
      border = BorderFactory.createTitledBorder(title)
      add(
        JPanel(BorderLayout()).apply {
          border = JBUI.Borders.empty(2)
          add(reset, BorderLayout.EAST)
        },
        BorderLayout.NORTH,
      )
      add(content, BorderLayout.CENTER)
    }

  fun syncOverrideControls() {
    syncingOverrideUi = true
    try {
      collectorsReset.isEnabled = state.isOverridden(Level0OptionPanelState.SETTING_COLLECTORS)
      stylesReset.isEnabled = state.isOverridden(Level0OptionPanelState.SETTING_PLANTUML_OPTIONS)
    } finally {
      syncingOverrideUi = false
    }
  }

  private fun syncFieldsFromState() {
    stylesArea.text = state.plantumlInlineOptions
    collectorCheckboxes.forEach { (id, checkbox) ->
      checkbox.isSelected = id in state.enabledCollectors
    }
    excludeFields.forEach { (id, field) -> field.text = state.collectorExcludes[id].orEmpty() }
  }

  private fun buildCollectorsPanel(): JPanel {
    val panel = JPanel(GridBagLayout())
    var row = 0
    val headerRow =
      GridBagConstraints().apply {
        insets = JBUI.insets(2)
        gridy = row
        gridx = 0
        anchor = GridBagConstraints.WEST
      }
    panel.add(JLabel(I18n.message("level0.option.panel.collector")), headerRow)
    panel.add(
      JLabel(I18n.message("level0.option.panel.exclude")),
      GridBagConstraints().apply {
        insets = JBUI.insets(2)
        gridy = row
        gridx = 1
        weightx = 1.0
        fill = GridBagConstraints.HORIZONTAL
        anchor = GridBagConstraints.WEST
      },
    )
    row++

    Level0CollectorRegistry.default().getCollectors().forEach { collector ->
      val checkbox =
        JCheckBox("${collector.displayName} (${collector.id})").apply {
          isSelected = collector.id in state.enabledCollectors
          addActionListener {
            if (isSelected) state.enabledCollectors.add(collector.id)
            else state.enabledCollectors.remove(collector.id)
            state.setOverridden(Level0OptionPanelState.SETTING_COLLECTORS, true)
            syncOverrideControls()
            onChange()
          }
        }
      collectorCheckboxes[collector.id] = checkbox

      val excludeField =
        JTextField(state.collectorExcludes[collector.id].orEmpty()).apply {
          toolTipText = I18n.message("level0.option.panel.exclude.tooltip")
          addActionListener { commitExclude(collector.id, text) }
          addFocusListener(
            object : FocusAdapter() {
              override fun focusLost(e: FocusEvent) {
                commitExclude(collector.id, text)
              }
            },
          )
        }
      excludeFields[collector.id] = excludeField

      panel.add(
        checkbox,
        GridBagConstraints().apply {
          insets = JBUI.insets(2)
          gridx = 0
          gridy = row
          anchor = GridBagConstraints.WEST
        },
      )
      panel.add(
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
    return panel
  }

  private fun commitExclude(collectorId: String, value: String) {
    val old = state.collectorExcludes[collectorId].orEmpty()
    if (old == value) return
    if (value.isBlank()) state.collectorExcludes.remove(collectorId)
    else state.collectorExcludes[collectorId] = value
    state.setOverridden(Level0OptionPanelState.SETTING_COLLECTORS, true)
    syncOverrideControls()
    onChange()
  }

  private fun textArea(initial: String, rows: Int, apply: (String) -> Unit): JTextArea {
    var last = initial
    return JTextArea(initial, rows, 20).apply {
      addFocusListener(
        object : FocusAdapter() {
          override fun focusLost(e: FocusEvent) {
            if (text != last) {
              last = text
              apply(text)
              onChange()
            }
          }
        },
      )
    }
  }

  private fun JPanel.addRow(label: JLabel, comp: JTextField, row: Int) {
    val gbc =
      GridBagConstraints().apply {
        insets = JBUI.insets(4)
        fill = GridBagConstraints.HORIZONTAL
        gridy = row
      }
    gbc.gridx = 0
    gbc.weightx = 0.0
    add(label, gbc)
    gbc.gridx = 1
    gbc.weightx = 1.0
    add(comp, gbc)
  }

  private fun JPanel.addFullWidth(comp: JPanel, row: Int) {
    val gbc =
      GridBagConstraints().apply {
        insets = JBUI.insets(4)
        fill = GridBagConstraints.HORIZONTAL
        gridx = 0
        gridy = row
        gridwidth = 2
        weightx = 1.0
      }
    add(comp, gbc)
  }
}

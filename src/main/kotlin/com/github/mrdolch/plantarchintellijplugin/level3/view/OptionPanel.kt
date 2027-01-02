package com.github.mrdolch.plantarchintellijplugin.level3.view

import com.github.mrdolch.plantarchintellijplugin.I18n
import com.github.mrdolch.plantarchintellijplugin.asm.ShowPackages
import com.github.mrdolch.plantarchintellijplugin.asm.UseByMethodNames
import com.github.mrdolch.plantarchintellijplugin.configuration.Configuration
import com.github.mrdolch.plantarchintellijplugin.diagram.view.createResetButton
import com.intellij.openapi.ui.ComboBox
import com.intellij.util.ui.JBUI
import java.awt.BorderLayout
import java.awt.FlowLayout
import java.awt.GridBagConstraints
import java.awt.GridBagLayout
import java.awt.event.FocusAdapter
import java.awt.event.FocusEvent
import javax.swing.*

class OptionPanel(
  val optionPanelState: OptionPanelState,
  private val history: StateHistory,
  private val globals: Configuration = Configuration(),
  val onChange: () -> Unit,
) : JPanel() {

  private var syncingOverrideUi = false
  private var syncingDisplayControls = false

  val showMethodNamesDropdown =
    ComboBox(UseByMethodNames.entries.toTypedArray()).apply {
      selectedItem = optionPanelState.showUseByMethodNames
      addItemListener {
        if (syncingDisplayControls) return@addItemListener
        if (
          history.mutate {
            optionPanelState.showUseByMethodNames = selectedItem as UseByMethodNames
            optionPanelState.setOverridden(OptionPanelState.SETTING_SHOW_METHODS, true)
          }
        ) {
          syncOverrideControls()
          onChange()
        }
      }
    }
  val showPackagesDropdown =
    ComboBox(ShowPackages.entries.toTypedArray()).apply {
      selectedItem = optionPanelState.showPackages
      addItemListener {
        if (syncingDisplayControls) return@addItemListener
        if (
          history.mutate {
            optionPanelState.showPackages = selectedItem as ShowPackages
            optionPanelState.setOverridden(OptionPanelState.SETTING_SHOW_PACKAGES, true)
          }
        ) {
          syncOverrideControls()
          onChange()
        }
      }
    }
  val showLibraries =
    JCheckBox("", optionPanelState.showLibraries).apply {
      accessibleContext.accessibleName = I18n.message("editor.checkbox.show.libraries")
      addActionListener {
        if (syncingDisplayControls) return@addActionListener
        if (
          history.mutate {
            optionPanelState.showLibraries = isSelected
            optionPanelState.setOverridden(OptionPanelState.SETTING_SHOW_LIBRARIES, true)
          }
        ) {
          syncOverrideControls()
          onChange()
        }
      }
    }

  val titleField =
    JTextField(optionPanelState.title).apply {
      addActionListener { if (optionPanelState.title != text) onChange() }
    }
  val captionArea = textAreaWithState(optionPanelState.description) { onChange() }
  val stylesArea =
    textAreaWithState(optionPanelState.plamtumlInlineOptions, 15) { newText ->
      if (
        newText != optionPanelState.plamtumlInlineOptions &&
          history.mutate {
            optionPanelState.plamtumlInlineOptions = newText
            optionPanelState.setOverridden(OptionPanelState.SETTING_PLANTUML_OPTIONS, true)
          }
      ) {
        syncOverrideControls()
        onChange()
      }
    }
  val markerClassesArea =
    textAreaWithState(optionPanelState.markerClasses.joinToString("\n")) { newText ->
      val newMarkerClasses = newText.split("\n").toMutableSet()
      if (
        newMarkerClasses != optionPanelState.markerClasses &&
          history.mutate {
            optionPanelState.markerClasses = newMarkerClasses
            optionPanelState.setOverridden(OptionPanelState.SETTING_MARKER_CLASSES, true)
          }
      ) {
        syncOverrideControls()
        onChange()
      }
    }

  private val markerClassesReset = createResetButton(I18n.message("settings.reset.global"))
  private val stylesReset = createResetButton(I18n.message("settings.reset.global"))
  private val displayReset = createResetButton(I18n.message("settings.reset.global.display"))

  init {
    bindReset(markerClassesReset, OptionPanelState.SETTING_MARKER_CLASSES)
    bindReset(stylesReset, OptionPanelState.SETTING_PLANTUML_OPTIONS)
    bindReset(
      displayReset,
      OptionPanelState.SETTING_SHOW_METHODS,
      OptionPanelState.SETTING_SHOW_PACKAGES,
      OptionPanelState.SETTING_SHOW_LIBRARIES,
    )
    syncOverrideControls()

    layout = BorderLayout()
    add(
      JScrollPane(
        JPanel(GridBagLayout()).apply {
          border = BorderFactory.createTitledBorder(I18n.message("option.panel.title"))

          var row = 0

          addRow(JLabel(I18n.message("option.panel.label.title")), titleField, row++)
          addFullWidth(
            JPanel(BorderLayout()).apply {
              border = BorderFactory.createTitledBorder(I18n.message("option.panel.border.caption"))
              add(JScrollPane(captionArea), BorderLayout.CENTER)
            },
            row++,
          )
          addFullWidth(
            JPanel(FlowLayout(FlowLayout.RIGHT)).apply {},
            row++,
          )
          addFullWidth(
            overrideSection(
              I18n.message("option.panel.border.marker.classes"),
              markerClassesReset,
              JScrollPane(markerClassesArea),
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
          addFullWidth(
            overrideSection(
              I18n.message("option.panel.border.display"),
              displayReset,
              JPanel(GridBagLayout()).apply {
                var displayRow = 0
                addFullWidth(
                  displayOption(
                    JLabel(I18n.message("editor.label.show.methods")),
                    showMethodNamesDropdown,
                  ),
                  displayRow++,
                )
                addFullWidth(
                  displayOption(
                    JLabel(I18n.message("editor.label.show.packages")),
                    showPackagesDropdown,
                  ),
                  displayRow++,
                )
                addFullWidth(
                  displayOption(
                    JLabel(I18n.message("editor.checkbox.show.libraries")),
                    showLibraries,
                  ),
                  displayRow++,
                )
              },
            ),
            row++,
          )
        },
      ),
      BorderLayout.NORTH,
    )
  }

  private fun bindReset(reset: JButton, vararg settings: String) {
    reset.addActionListener {
      if (syncingOverrideUi) return@addActionListener
      if (
        history.mutate {
          settings.forEach { optionPanelState.resetToGlobal(it, globals) }
        }
      ) {
        syncOverrideControls()
        syncFieldsFromState()
        onChange()
      }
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

  private fun displayOption(label: JComponent, control: JComponent): JPanel =
    JPanel(BorderLayout()).apply {
      add(label, BorderLayout.WEST)
      add(control, BorderLayout.CENTER)
    }

  private fun syncFieldsFromState() {
    stylesArea.text = optionPanelState.plamtumlInlineOptions
    markerClassesArea.text = optionPanelState.markerClasses.joinToString("\n")
    updateDisplayControls()
  }

  fun updateDisplayControls() {
    syncingDisplayControls = true
    try {
      showMethodNamesDropdown.selectedItem = optionPanelState.showUseByMethodNames
      showPackagesDropdown.selectedItem = optionPanelState.showPackages
      showLibraries.isSelected = optionPanelState.showLibraries
    } finally {
      syncingDisplayControls = false
    }
  }

  fun syncOverrideControls() {
    syncingOverrideUi = true
    try {
      markerClassesReset.isEnabled =
        optionPanelState.isOverridden(OptionPanelState.SETTING_MARKER_CLASSES)
      stylesReset.isEnabled =
        optionPanelState.isOverridden(OptionPanelState.SETTING_PLANTUML_OPTIONS)
      displayReset.isEnabled =
        listOf(
            OptionPanelState.SETTING_SHOW_METHODS,
            OptionPanelState.SETTING_SHOW_PACKAGES,
            OptionPanelState.SETTING_SHOW_LIBRARIES,
          )
          .any { optionPanelState.isOverridden(it) }
    } finally {
      syncingOverrideUi = false
    }
  }

  private fun textAreaWithState(
    initial: String,
    rows: Int = 5,
    onChange: (newText: String) -> Unit,
  ): JTextArea =
    JTextArea(initial, rows, 20).apply {
      addFocusListener(
        object : FocusAdapter() {
          override fun focusLost(e: FocusEvent) {
            if (text != initial) onChange(text)
          }
        },
      )
    }

  fun JPanel.addRow(label: JComponent, comp: JComponent, row: Int, weightx: Double = 1.0) {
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
    gbc.weightx = weightx
    add(comp, gbc)
  }

  fun JPanel.addFullWidth(comp: JComponent, row: Int, weighty: Double = 0.0) {
    val gbc =
      GridBagConstraints().apply {
        insets = JBUI.insets(4)
        fill = if (weighty > 0.0) GridBagConstraints.BOTH else GridBagConstraints.HORIZONTAL
        gridx = 0
        gridy = row
        gridwidth = 2
        weightx = 1.0
        this.weighty = weighty
      }
    add(comp, gbc)
  }
}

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

  val autoRender = JCheckBox(I18n.message("editor.button.auto.render"), true)
  val showMethodNamesDropdown =
    ComboBox(UseByMethodNames.entries.toTypedArray()).apply {
      selectedItem = optionPanelState.showUseByMethodNames
      addItemListener {
        if (syncingDisplayControls) return@addItemListener
        if (
          history.mutate {
            optionPanelState.showUseByMethodNames = selectedItem as UseByMethodNames
          }
        )
          onChange()
      }
    }
  val showPackagesDropdown =
    ComboBox(ShowPackages.entries.toTypedArray()).apply {
      selectedItem = optionPanelState.showPackages
      addItemListener {
        if (syncingDisplayControls) return@addItemListener
        if (history.mutate { optionPanelState.showPackages = selectedItem as ShowPackages })
          onChange()
      }
    }
  val showLibraries =
    JCheckBox("", optionPanelState.showLibraries).apply {
      accessibleContext.accessibleName = I18n.message("editor.checkbox.show.libraries")
      addActionListener {
        if (syncingDisplayControls) return@addActionListener
        if (history.mutate { optionPanelState.showLibraries = isSelected }) onChange()
      }
    }

  val titleField =
    JTextField(optionPanelState.title).apply {
      addActionListener { if (optionPanelState.title != text) onChange() }
    }
  val captionArea = textAreaWithState(optionPanelState.description) { onChange() }
  val stylesArea = textAreaWithState(optionPanelState.plamtumlInlineOptions, 15) { onChange() }
  val markerClassesArea =
    textAreaWithState(optionPanelState.markerClasses.joinToString("\n")) { newText ->
      if (
        history.mutate {
          optionPanelState.markerClasses = newText.split("\n").toMutableSet()
        }
      )
        onChange()
    }

  private val markerClassesUseGlobal = JCheckBox(I18n.message("settings.use.global"))
  private val stylesUseGlobal = JCheckBox(I18n.message("settings.use.global"))
  private val showMethodsUseGlobal = JCheckBox(I18n.message("settings.use.global"))
  private val showPackagesUseGlobal = JCheckBox(I18n.message("settings.use.global"))
  private val showLibrariesUseGlobal = JCheckBox(I18n.message("settings.use.global"))

  private val markerClassesReset = createResetButton(I18n.message("settings.reset.global"))
  private val stylesReset = createResetButton(I18n.message("settings.reset.global"))
  private val displayReset = createResetButton(I18n.message("settings.reset.global.display"))

  init {
    bindOverride(
      markerClassesUseGlobal,
      markerClassesReset,
      OptionPanelState.SETTING_MARKER_CLASSES,
    )
    bindOverride(stylesUseGlobal, stylesReset, OptionPanelState.SETTING_PLANTUML_OPTIONS)
    bindOverride(showMethodsUseGlobal, null, OptionPanelState.SETTING_SHOW_METHODS)
    bindOverride(showPackagesUseGlobal, null, OptionPanelState.SETTING_SHOW_PACKAGES)
    bindOverride(showLibrariesUseGlobal, null, OptionPanelState.SETTING_SHOW_LIBRARIES)
    displayReset.addActionListener { resetDisplaySettings() }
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
              markerClassesUseGlobal,
              markerClassesReset,
              JScrollPane(markerClassesArea),
            ),
            row++,
          )
          addFullWidth(
            overrideSection(
              I18n.message("option.panel.border.styles"),
              stylesUseGlobal,
              stylesReset,
              JScrollPane(stylesArea),
            ),
            row++,
          )
          addFullWidth(
            overrideSection(
              I18n.message("option.panel.border.display"),
              null,
              displayReset,
              JPanel(GridBagLayout()).apply {
                var displayRow = 0
                addFullWidth(autoRender, displayRow++)
                addFullWidth(
                  displayOption(
                    JLabel(I18n.message("editor.label.show.methods")),
                    showMethodNamesDropdown,
                    showMethodsUseGlobal,
                  ),
                  displayRow++,
                )
                addFullWidth(
                  displayOption(
                    JLabel(I18n.message("editor.label.show.packages")),
                    showPackagesDropdown,
                    showPackagesUseGlobal,
                  ),
                  displayRow++,
                )
                addFullWidth(
                  displayOption(
                    JLabel(I18n.message("editor.checkbox.show.libraries")),
                    showLibraries,
                    showLibrariesUseGlobal,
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

  private fun bindOverride(useGlobal: JCheckBox, reset: JButton?, setting: String) {
    useGlobal.addActionListener {
      if (syncingOverrideUi) return@addActionListener
      val useGlobalNow = useGlobal.isSelected
      if (
        history.mutate {
          if (useGlobalNow) optionPanelState.resetToGlobal(setting, globals)
          else optionPanelState.setOverridden(setting, true)
        }
      ) {
        syncOverrideControls()
        syncFieldsFromState()
        onChange()
      }
    }
    reset?.addActionListener {
      if (syncingOverrideUi) return@addActionListener
      if (history.mutate { optionPanelState.resetToGlobal(setting, globals) }) {
        syncOverrideControls()
        syncFieldsFromState()
        onChange()
      }
    }
  }

  private fun resetDisplaySettings() {
    if (syncingOverrideUi) return
    if (
      history.mutate {
        listOf(
            OptionPanelState.SETTING_SHOW_METHODS,
            OptionPanelState.SETTING_SHOW_PACKAGES,
            OptionPanelState.SETTING_SHOW_LIBRARIES,
          )
          .forEach { optionPanelState.resetToGlobal(it, globals) }
      }
    ) {
      syncOverrideControls()
      syncFieldsFromState()
      onChange()
    }
  }

  private fun overrideSection(
    title: String,
    useGlobal: JCheckBox?,
    reset: JButton,
    content: JComponent,
  ): JPanel =
    JPanel(BorderLayout()).apply {
      border = BorderFactory.createTitledBorder(title)
      add(
        JPanel(BorderLayout()).apply {
          border = JBUI.Borders.empty(2)
          if (useGlobal != null) add(useGlobal, BorderLayout.WEST)
          add(reset, BorderLayout.EAST)
        },
        BorderLayout.NORTH,
      )
      add(content, BorderLayout.CENTER)
    }

  private fun displayOption(
    label: JComponent,
    control: JComponent,
    useGlobal: JCheckBox,
  ): JPanel =
    JPanel(BorderLayout()).apply {
      add(
        JPanel(BorderLayout()).apply {
          add(label, BorderLayout.WEST)
          add(control, BorderLayout.CENTER)
        },
        BorderLayout.NORTH,
      )
      add(
        JPanel(FlowLayout(FlowLayout.LEFT, 0, 0)).apply { add(useGlobal) },
        BorderLayout.SOUTH,
      )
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
      fun bind(
        checkBox: JCheckBox,
        reset: JButton?,
        setting: String,
        component: JComponent? = null,
      ) {
        val overridden = optionPanelState.isOverridden(setting)
        checkBox.isSelected = !overridden
        reset?.isEnabled = overridden
        component?.isEnabled = overridden
      }
      bind(
        markerClassesUseGlobal,
        markerClassesReset,
        OptionPanelState.SETTING_MARKER_CLASSES,
        markerClassesArea,
      )
      bind(stylesUseGlobal, stylesReset, OptionPanelState.SETTING_PLANTUML_OPTIONS, stylesArea)
      bind(showMethodsUseGlobal, null, OptionPanelState.SETTING_SHOW_METHODS)
      bind(showPackagesUseGlobal, null, OptionPanelState.SETTING_SHOW_PACKAGES)
      bind(showLibrariesUseGlobal, null, OptionPanelState.SETTING_SHOW_LIBRARIES)
      showMethodNamesDropdown.isEnabled =
        optionPanelState.isOverridden(OptionPanelState.SETTING_SHOW_METHODS)
      showPackagesDropdown.isEnabled =
        optionPanelState.isOverridden(OptionPanelState.SETTING_SHOW_PACKAGES)
      showLibraries.isEnabled =
        optionPanelState.isOverridden(OptionPanelState.SETTING_SHOW_LIBRARIES)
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

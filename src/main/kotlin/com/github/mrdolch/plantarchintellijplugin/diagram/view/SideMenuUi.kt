package com.github.mrdolch.plantarchintellijplugin.diagram.view

import com.intellij.icons.AllIcons
import com.intellij.util.ui.JBUI
import java.awt.Dimension
import java.awt.Insets
import javax.swing.JButton

fun createResetButton(tooltip: String): JButton =
  JButton(AllIcons.General.Reset).apply {
    toolTipText = tooltip
    accessibleContext.accessibleName = tooltip
    border = JBUI.Borders.empty(2)
    isContentAreaFilled = false
    isBorderPainted = false
    isFocusPainted = false
    margin = Insets(0, 0, 0, 0)
    preferredSize = Dimension(24, 24)
  }

package org.baratinage.ui.component;

import java.awt.Cursor;

import javax.swing.JButton;

public class BorderlessButton extends JButton {
  public BorderlessButton() {
    super();
    putClientProperty("JButton.buttonType", "borderless");
    setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
  }
}

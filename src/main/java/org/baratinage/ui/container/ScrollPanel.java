package org.baratinage.ui.container;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JScrollPane;

public class ScrollPanel extends JScrollPane {
  private ScrollPanel() {
    setBorder(BorderFactory.createEmptyBorder());
  }

  public static ScrollPanel scroll(JComponent component) {
    ScrollPanel sp = new ScrollPanel();
    sp.setViewportView(component);
    return sp;
  }
}

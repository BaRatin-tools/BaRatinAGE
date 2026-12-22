package org.baratinage.ui.container;

import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JScrollPane;

public class ScrollPanel extends JScrollPane {

  protected ScrollPanel() {
    setBorder(BorderFactory.createEmptyBorder());
  }

  @Override
  public boolean isValidateRoot() {
    return false;
  }

  public static ScrollPanel scroll(JComponent component) {
    ScrollPanel sp = new ScrollPanel();
    sp.setViewportView(component);
    return sp;
  }
}

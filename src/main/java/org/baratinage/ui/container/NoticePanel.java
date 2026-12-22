package org.baratinage.ui.container;

import java.awt.Color;
import javax.swing.BorderFactory;
import javax.swing.JComponent;
import javax.swing.JPanel;
import org.baratinage.AppSetup;

public class NoticePanel extends SimpleFlowPanel {

  private JComponent content;
  private final SimpleFlowPanel contentPanel;

  private TYPE msgType = TYPE.INFO;

  public static enum TYPE {
    INFO,
    WARNING,
    ERROR,
  }

  public NoticePanel() {
    this(new JPanel(), TYPE.INFO);
  }

  public NoticePanel(JComponent content) {
    this(content, TYPE.INFO);
  }

  public NoticePanel(JComponent content, TYPE type) {
    this(content, type, false);
  }

  public NoticePanel(JComponent content, TYPE type, boolean small) {
    super(!small);

    contentPanel = new SimpleFlowPanel();
    contentPanel.setBackground(null);
    contentPanel.setGap(2);

    addChild(contentPanel, true);

    setPadding(5, 5);
    setGap(2);

    setContent(content);
    setMessageType(type);
  }

  private Color getColor() {
    Color clr = AppSetup.COLORS.INFO;
    if (msgType == TYPE.WARNING) {
      clr = AppSetup.COLORS.WARNING;
    } else if (msgType == TYPE.ERROR) {
      clr = AppSetup.COLORS.ERROR;
    }
    return clr;
  }

  public void setMessageType(TYPE type) {
    msgType = type;
    Color clr = getColor();
    setBorder(BorderFactory.createMatteBorder(0, 3, 0, 0, clr));
    switch (msgType) {
      case TYPE.ERROR:
        setBackground(AppSetup.COLORS.ERROR_BG);
        break;
      case TYPE.WARNING:
        setBackground(AppSetup.COLORS.WARNING_BG);
        break;
      case TYPE.INFO:
        setBackground(AppSetup.COLORS.INFO_BG);
        break;
      default:
        setBackground(AppSetup.COLORS.INFO_BG);
        break;
    }
  }

  public JComponent getContent() {
    return content;
  }

  public void setContent(JComponent newContent) {
    if (content != null) {
      contentPanel.removeChild(content);
    }
    content = newContent;
    if (content != null) {
      contentPanel.setOpaque(false);
      contentPanel.addChild(content, true);
    }
    contentPanel.updateUI();
  }
}

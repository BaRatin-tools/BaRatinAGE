package org.baratinage.ui.container;

import java.awt.Dimension;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import javax.swing.JComponent;

/** Displays notices as a vertical stack sorted by severity (errors, then warnings, then infos). */
public class NoticeBoard extends ScrollPanel {

  private static final int MAX_HEIGHT = 200;

  public record Notice(JComponent content, NoticePanel.TYPE type) {}

  private final SimpleFlowPanel contentPanel;

  public NoticeBoard() {
    contentPanel = new SimpleFlowPanel(true);
    contentPanel.setGap(5);
    setViewportView(contentPanel);
    setHorizontalScrollBarPolicy(HORIZONTAL_SCROLLBAR_NEVER);
    setVerticalScrollBarPolicy(VERTICAL_SCROLLBAR_AS_NEEDED);
    setOpaque(false);
    getViewport().setOpaque(false);
    setVisible(false);
  }

  public void setNotices(List<Notice> newNotices) {
    contentPanel.removeAll();

    List<Notice> sorted = new ArrayList<>(newNotices == null ? List.of() : newNotices);
    sorted.sort(Comparator.comparingInt(notice -> severityRank(notice.type())));
    for (Notice notice : sorted) {
      notice.content().setOpaque(false);
      contentPanel.addChild(new NoticePanel(notice.content(), notice.type()), false);
    }

    setVisible(!sorted.isEmpty());
    getVerticalScrollBar().setValue(0);
    revalidate();
    repaint();
  }

  @Override
  public Dimension getPreferredSize() {
    Dimension pref = super.getPreferredSize();
    return new Dimension(pref.width, Math.min(pref.height, MAX_HEIGHT));
  }

  private static int severityRank(NoticePanel.TYPE type) {
    return switch (type) {
      case ERROR -> 0;
      case WARNING -> 1;
      case INFO -> 2;
    };
  }
}

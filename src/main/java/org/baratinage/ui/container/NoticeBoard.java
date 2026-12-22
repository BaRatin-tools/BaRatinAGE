package org.baratinage.ui.container;

import java.awt.Cursor;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.JLabel;
import org.baratinage.AppSetup;
import org.baratinage.translation.T;
import org.baratinage.ui.component.SimpleSep;

/**
 * Displays short notice lists inline and switches to a clickable summary bar with a scrollable
 * overlay when there are too many notices.
 */
public class NoticeBoard extends SimpleFlowPanel {

  private static final int INLINE_THRESHOLD = 3;
  private static final int MAX_OVERLAY_HEIGHT = 220;

  private record Item(NoticePanel panel, NoticePanel.TYPE type) {}

  private final List<Item> items = new ArrayList<>();
  private final SimpleFlowPanel inlinePanel;
  private final SimpleFlowPanel overlayList;

  private final NoticePanel summaryNotice;
  private final SimpleFlowPanel summaryPanel;
  private final JLabel summaryLabel;
  private final JLabel chevronLabel;

  private final OverlayPanel overlayPanel;
  private final SimpleSep separator = new SimpleSep();
  private boolean overlayBelow = true;

  public NoticeBoard() {
    super(true);
    setGap(5);

    inlinePanel = new SimpleFlowPanel(true);
    inlinePanel.setGap(5);
    inlinePanel.setVisible(false);

    overlayList = new SimpleFlowPanel(true);
    overlayList.setGap(5);

    summaryLabel = new JLabel();
    chevronLabel = new JLabel(AppSetup.ICONS.CHEVRON_RIGHT);
    summaryNotice = new NoticePanel();
    summaryNotice.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

    summaryPanel = new SimpleFlowPanel();
    summaryPanel.addChild(summaryLabel, true);
    summaryPanel.addChild(chevronLabel, false);
    summaryPanel.setOpaque(false);
    summaryNotice.setContent(summaryPanel);

    overlayPanel = new OverlayPanel(
      summaryNotice,
      ScrollPanel.scroll(overlayList)
    );
    overlayPanel.setGap(5);
    overlayPanel.setMaxHeight(MAX_OVERLAY_HEIGHT);
    overlayPanel.setVisible(false);
    overlayPanel.addChangeListener(e ->
      chevronLabel.setIcon(
        overlayPanel.isOpen()
          ? AppSetup.ICONS.CHEVRON_DOWN
          : AppSetup.ICONS.CHEVRON_RIGHT
      )
    );

    MouseAdapter toggleListener = new MouseAdapter() {
      @Override
      public void mouseClicked(MouseEvent e) {
        overlayPanel.toggle();
      }
    };
    summaryNotice.addMouseListener(toggleListener);
    summaryLabel.addMouseListener(toggleListener);
    chevronLabel.addMouseListener(toggleListener);

    separator.setVisible(false);
    addChild(inlinePanel, false);
    addChild(overlayPanel, false);
    addChild(separator, false);
    placeSeparator();
  }

  public void setOverlayDirectionAsBelow(boolean yes) {
    overlayBelow = yes;
    overlayPanel.setDirection(
      yes ? OverlayPanel.Direction.BELOW : OverlayPanel.Direction.ABOVE
    );
    placeSeparator();
  }

  private void placeSeparator() {
    setComponentZOrder(separator, overlayBelow ? getComponentCount() - 1 : 0);
    revalidate();
    repaint();
  }

  public void clear() {
    items.clear();
    updateDisplay();
  }

  public void addNotice(JComponent content, NoticePanel.TYPE type) {
    content.setOpaque(false);
    items.add(new Item(new NoticePanel(content, type), type));
    updateDisplay();
  }

  private void updateDisplay() {
    inlinePanel.removeAll();
    overlayList.removeAll();

    boolean overlayMode = items.size() > INLINE_THRESHOLD;
    if (overlayMode) {
      for (Item item : items) {
        overlayList.addChild(item.panel(), false);
      }
      updateSummary();
    } else {
      for (Item item : items) {
        inlinePanel.addChild(item.panel(), false);
      }
      overlayPanel.close();
    }

    inlinePanel.setVisible(!items.isEmpty() && !overlayMode);
    overlayPanel.setVisible(overlayMode);
    separator.setVisible(!items.isEmpty());
    if (overlayMode) {
      overlayPanel.refresh();
    }
    revalidate();
    repaint();
  }

  private void updateSummary() {
    int errors = 0;
    int warnings = 0;
    int infos = 0;
    for (Item item : items) {
      switch (item.type()) {
        case ERROR -> errors++;
        case WARNING -> warnings++;
        case INFO -> infos++;
      }
    }

    List<String> parts = new ArrayList<>();
    if (errors > 0) {
      parts.add("%s: <b>%d</b>".formatted(T.text("error"), errors));
    }
    if (warnings > 0) {
      parts.add("%s: <b>%d</b>".formatted(T.text("warning"), warnings));
    }
    if (infos > 0) {
      parts.add("%s: <b>%d</b>".formatted(T.text("info"), infos));
    }
    summaryLabel.setText(
      "<html>%s</html>".formatted(String.join(" · ", parts))
    );

    summaryNotice.setMessageType(
      errors > 0
        ? NoticePanel.TYPE.ERROR
        : warnings > 0
          ? NoticePanel.TYPE.WARNING
          : NoticePanel.TYPE.INFO
    );
  }
}

package org.baratinage.ui.container;

import java.awt.AWTEvent;
import java.awt.Component;
import java.awt.Point;
import java.awt.Toolkit;
import java.awt.event.AWTEventListener;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.HierarchyEvent;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JComponent;
import javax.swing.JLayeredPane;
import javax.swing.SwingUtilities;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;

/**
 * Shows a trigger component in place and, when opened, displays a content component as an overlay
 * in the ancestor {@link JLayeredPane}, so it never affects the surrounding layout. The overlay is
 * placed below the trigger, matches its width and closes on outside click.
 */
public class OverlayPanel extends SimpleFlowPanel {

  public enum Direction {
    BELOW,
    ABOVE,
  }

  private final SimpleFlowPanel contentHolder = new SimpleFlowPanel(false);
  private final List<ChangeListener> changeListeners = new ArrayList<>();
  private JLayeredPane host;
  private boolean open = false;
  private int maxHeight = 0;
  private int gap = 0;
  private Direction direction = Direction.BELOW;

  private final AWTEventListener outsideClickListener =
      event -> {
        if (!open || event.getID() != MouseEvent.MOUSE_PRESSED) {
          return;
        }
        if (!(event instanceof MouseEvent mouseEvent)) {
          return;
        }
        Component source = mouseEvent.getComponent();
        if (source != null
            && !SwingUtilities.isDescendingFrom(source, contentHolder)
            && !SwingUtilities.isDescendingFrom(source, this)) {
          close();
        }
      };

  private final ComponentAdapter resizeListener =
      new ComponentAdapter() {
        @Override
        public void componentResized(ComponentEvent e) {
          updateBounds();
        }

        @Override
        public void componentMoved(ComponentEvent e) {
          updateBounds();
        }
      };

  public OverlayPanel(JComponent trigger, JComponent content) {
    super(true);

    contentHolder.addChild(content, true);
    contentHolder.setPadding(5, 0);

    addChild(trigger, true);
    addComponentListener(resizeListener);
    addHierarchyListener(event -> {
      if (open && (event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && !isShowing()) {
        close();
      }
    });
  }

  public boolean isOpen() {
    return open;
  }

  public boolean open() {
    if (open) {
      return true;
    }
    Component ancestor = SwingUtilities.getAncestorOfClass(JLayeredPane.class, this);
    if (!(ancestor instanceof JLayeredPane layeredPane)) {
      return false;
    }
    host = layeredPane;
    open = true;
    host.add(contentHolder, JLayeredPane.POPUP_LAYER);
    host.addComponentListener(resizeListener);
    updateBounds();
    Toolkit.getDefaultToolkit()
        .addAWTEventListener(outsideClickListener, AWTEvent.MOUSE_EVENT_MASK);
    host.revalidate();
    host.repaint();
    fireChangeListeners();
    return true;
  }

  public void close() {
    if (!open) {
      return;
    }
    open = false;
    if (host != null) {
      host.removeComponentListener(resizeListener);
      host.remove(contentHolder);
      host.revalidate();
      host.repaint();
      host = null;
    }
    Toolkit.getDefaultToolkit().removeAWTEventListener(outsideClickListener);
    fireChangeListeners();
  }

  public void toggle() {
    if (open) {
      close();
    } else {
      open();
    }
  }

  public void setMaxHeight(int maxHeight) {
    this.maxHeight = Math.max(0, maxHeight);
    updateBounds();
  }

  public void setGap(int gap) {
    this.gap = Math.max(0, gap);
    updateBounds();
  }

  public void setDirection(Direction direction) {
    this.direction = direction == null ? Direction.BELOW : direction;
    updateBounds();
  }

  public void refresh() {
    updateBounds();
  }

  public void addChangeListener(ChangeListener listener) {
    changeListeners.add(listener);
  }

  public void removeChangeListener(ChangeListener listener) {
    changeListeners.remove(listener);
  }

  private void fireChangeListeners() {
    ChangeEvent event = new ChangeEvent(this);
    for (ChangeListener listener : new ArrayList<>(changeListeners)) {
      listener.stateChanged(event);
    }
  }

  private void updateBounds() {
    if (!open || host == null) {
      return;
    }
    int hostWidth = host.getWidth();
    int hostHeight = host.getHeight();
    int width = getWidth() > 0 ? getWidth() : getPreferredSize().width;
    if (hostWidth > 0) {
      width = Math.min(width, hostWidth);
    }
    Point anchor = SwingUtilities.convertPoint(this, 0, 0, host);
    int x = Math.max(0, hostWidth > 0 ? Math.min(anchor.x, hostWidth - width) : anchor.x);
    int height = contentHolder.getPreferredSize().height;
    if (maxHeight > 0) {
      height = Math.min(height, maxHeight);
    }
    int y;
    if (direction == Direction.ABOVE) {
      int triggerTop = Math.max(0, anchor.y - gap);
      height = Math.min(height, triggerTop);
      y = triggerTop - height;
    } else {
      int triggerBottom = anchor.y + getHeight() + gap;
      if (hostHeight > 0) {
        height = Math.min(height, Math.max(0, hostHeight - triggerBottom));
      }
      y = triggerBottom;
    }
    contentHolder.setBounds(x, y, Math.max(0, width), Math.max(0, height));
    contentHolder.revalidate();
    contentHolder.repaint();
  }

  @Override
  public void removeNotify() {
    close();
    super.removeNotify();
  }
}

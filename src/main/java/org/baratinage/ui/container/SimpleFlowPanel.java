package org.baratinage.ui.container;

import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.Toolkit;
import java.util.HashMap;
import java.util.Map;
import javax.swing.JComponent;
import javax.swing.JPanel;
import javax.swing.Scrollable;

/**
 * A panel to layout items horizontally or vertically forcing available space to be: - equally (with
 * optional weights) shared - taken by children according to their preferred size (fill = false)
 */
public class SimpleFlowPanel extends JPanel implements Scrollable {

  public boolean DEBUG_MODE = false;

  private final boolean isVertical;

  private ALIGN defaultCrossAsixAlign = ALIGN.STRETCH;

  public enum ALIGN {
    STRETCH,
    START,
    CENTER,
    END
  }

  private record ChildCompConfig(Component component, Float weight, Insets padding, ALIGN align) {

    public boolean isSizeFixed() {
      return weight.equals(0f);
    }

    public int getTotalHeight() {
      return getPrefHeight() + getVerticalPadding();
    }

    public int getPrefHeight() {
      return component.getPreferredSize().height;
    }

    public int getVerticalPadding() {
      return padding.top + padding.bottom;
    }

    public int getTotalWidth() {
      return getPrefWidth() + getHorizontalPadding();
    }

    public int getPrefWidth() {
      return component.getPreferredSize().width;
    }

    public int getHorizontalPadding() {
      return padding.left + padding.right;
    }
  }

  private final Map<JComponent, ChildCompConfig> childrenConfigs = new HashMap<>();

  private Insets padding = new Insets(0, 0, 0, 0);
  private int gap = 0;

  public SimpleFlowPanel() {
    this(false);
  }

  public SimpleFlowPanel(boolean isVertical) {
    super(null); // we'll handle layout manually
    this.isVertical = isVertical;
  }

  public void addExtensor() {
    addChild(new JComponent() {}, true);
  }

  public void addChild(JComponent child) {
    addChild(child, 1f);
  }

  public void addChild(JComponent child, boolean fill) {
    addChild(child, fill ? 1f : 0f);
  }

  public void addChild(JComponent child, boolean fill, int padding) {
    addChild(child, fill ? 1f : 0f, padding);
  }

  public void addChild(JComponent child, float weight) {
    addChild(child, weight, 0);
  }

  public void addChild(JComponent child, float weight, ALIGN align) {
    addChild(child, weight, 0, 0, align);
  }

  public void addChild(JComponent child, float weight, int padding) {
    addChild(child, weight, padding, padding);
  }

  public void addChild(JComponent child, float weight, int vPadding, int hPadding) {
    addChild(child, weight, vPadding, hPadding, null);
  }

  public void addChild(JComponent child, float weight, int vPadding, int hPadding, ALIGN align) {
    childrenConfigs.put(
        child,
        new ChildCompConfig(
            child, weight, new Insets(vPadding, hPadding, vPadding, hPadding), align));
    super.add(child);
    revalidate();
    repaint();
  }

  public void removeChild(JComponent child) {
    super.remove(child);
    childrenConfigs.remove(child);
    revalidate();
    repaint();
  }

  public void setPadding(int padding) {
    setPadding(padding, padding, padding, padding);
  }

  public void setPadding(int vPadding, int hPadding) {
    setPadding(vPadding, hPadding, vPadding, hPadding);
  }

  public void setPadding(int top, int left, int bottom, int right) {
    this.padding = new Insets(top, left, bottom, right);
    revalidate();
    repaint();
  }

  public void setGap(int gap) {
    this.gap = gap;
    revalidate();
    repaint();
  }

  public void setAlign(ALIGN align) {
    defaultCrossAsixAlign = align;
    revalidate();
    repaint();
  }

  public void setChildWeight(JComponent child, float weight) {
    ChildCompConfig childConfig = childrenConfigs.get(child);
    if (childConfig == null) {
      return;
    }
    childrenConfigs.put(
        child,
        new ChildCompConfig(
            childConfig.component(), weight, childConfig.padding(), childConfig.align()));
    revalidate();
    repaint();
  }

  @Override
  public void doLayout() {
    Component[] components = getComponents();
    int nComp = components.length;
    if (nComp == 0) {
      return;
    }

    Insets insets = getInsets();
    int x = insets.left + padding.left;
    int y = insets.top + padding.top;
    int availableWidth = getWidth() - insets.left - insets.right - padding.left - padding.right;
    int availableHeight = getHeight() - insets.top - insets.bottom - padding.top - padding.bottom;

    // calculate total fixed width/height
    int fixedSize = 0;
    float flexCount = 0f;
    int nVisible = 0;
    for (Component comp : components) {
      if (!comp.isVisible()) {
        continue;
      }
      nVisible++;
      ChildCompConfig childConfig = childrenConfigs.get(comp);
      if (comp instanceof JComponent && childConfig.isSizeFixed()) {
        fixedSize += isVertical ? childConfig.getTotalHeight() : childConfig.getTotalWidth();
      } else {
        flexCount += childConfig.weight;
      }
    }
    Integer remaining = isVertical ? availableHeight - fixedSize : availableWidth - fixedSize;
    int totalGap = nVisible > 1 ? (nVisible - 1) * gap : 0;
    remaining = Math.max(0, remaining - totalGap);
    Float eachSize = flexCount > 0 ? remaining.floatValue() / flexCount : 0;

    // layout
    if (isVertical) {
      for (int k = 0; k < nComp; k++) {
        Component comp = components[k];
        if (!comp.isVisible()) {
          continue;
        }
        ChildCompConfig childConfig = childrenConfigs.get(comp);
        Float size = eachSize * childConfig.weight;
        int h = childConfig.isSizeFixed() ? childConfig.getPrefHeight() : size.intValue();
        Rectangle rect =
            getComponentRect(
                x,
                y,
                availableWidth,
                h,
                childConfig,
                childConfig.align == null ? defaultCrossAsixAlign : childConfig.align,
                isVertical);
        comp.setBounds(rect);
        y += h + childConfig.getVerticalPadding();
        y += k == nComp - 1 ? 0 : gap;
      }
    } else {
      for (int k = 0; k < nComp; k++) {
        Component comp = components[k];
        if (!comp.isVisible()) {
          continue;
        }
        ChildCompConfig childConfig = childrenConfigs.get(comp);
        Float size = eachSize * childConfig.weight;
        int w = childConfig.isSizeFixed() ? childConfig.getPrefWidth() : size.intValue();
        Rectangle rect =
            getComponentRect(
                x,
                y,
                w,
                availableHeight,
                childConfig,
                childConfig.align == null ? defaultCrossAsixAlign : childConfig.align,
                isVertical);
        comp.setBounds(rect);
        x += w + childConfig.getHorizontalPadding();
        x += k == nComp - 1 ? 0 : gap;
      }
    }
  }

  private static Rectangle getComponentRect(
      int x, int y, int w, int h, ChildCompConfig config, ALIGN align, boolean isVertical) {
    int _x = x + config.padding.left;
    int _y = y + config.padding.top;
    int _w = w - (!isVertical ? 0 : config.getHorizontalPadding());
    int _h = h - (isVertical ? 0 : config.getVerticalPadding());

    if (!isVertical) {
      // adjust vertical positioning
      int[] startAndSize = getStartAndSize(_y, _h, config.getPrefHeight(), align);
      _y = startAndSize[0];
      _h = startAndSize[1];
    } else {
      // adjust horizontal positioning
      int[] startAndSize = getStartAndSize(_x, _w, config.getPrefWidth(), align);
      _x = startAndSize[0];
      _w = startAndSize[1];
    }

    return new Rectangle(_x, _y, _w, _h);
  }

  private static int[] getStartAndSize(
      int startPosition, int availableSize, int preferredSize, ALIGN align) {
    int start = startPosition;
    int size = availableSize;
    if (preferredSize < availableSize) {
      int remaining = availableSize - preferredSize;
      if (align == ALIGN.CENTER) {
        start = startPosition + remaining / 2;
        size = preferredSize;
      } else if (align == ALIGN.START) {
        size = preferredSize;
      } else if (align == ALIGN.END) {
        start = startPosition + remaining;
        size = preferredSize;
      }
    }
    return new int[] {start, size};
  }

  @Override
  public Dimension getPreferredSize() {
    Component[] components = getComponents();
    int nComp = components.length;

    Insets insets = getInsets();
    int width = insets.left + insets.right + padding.left + padding.right;
    int height = insets.top + insets.bottom + padding.top + padding.bottom;
    int nVisible = 0;
    for (Component comp : components) {
      if (comp.isVisible()) {
        nVisible++;
      }
    }
    if (isVertical) {
      int nRemaining = nVisible;
      for (int k = 0; k < nComp; k++) {
        Component comp = components[k];
        if (!comp.isVisible()) {
          continue;
        }
        ChildCompConfig childConfig = childrenConfigs.get(comp);
        width =
            Math.max(
                width,
                childConfig.getTotalWidth()
                    + insets.left
                    + insets.right
                    + padding.left
                    + padding.right);
        height += childConfig.getTotalHeight();
        nRemaining--;
        height += nRemaining == 0 ? 0 : gap;
      }
    } else {
      int nRemaining = nVisible;
      for (int k = 0; k < nComp; k++) {
        Component comp = components[k];
        if (!comp.isVisible()) {
          continue;
        }
        ChildCompConfig childConfig = childrenConfigs.get(comp);
        height =
            Math.max(
                height,
                childConfig.getTotalHeight()
                    + insets.top
                    + insets.bottom
                    + padding.top
                    + padding.bottom);
        width += childConfig.getTotalWidth();
        nRemaining--;
        width += nRemaining == 0 ? 0 : gap;
      }
    }
    return new Dimension(width, height);
  }

  @Override
  public void removeAll() {
    super.removeAll();
    childrenConfigs.clear();
    revalidate();
    repaint();
  }

  public void setDebug(boolean debug) {
    if (debug) {
      setBackground(
          new Color(
              (int) (Math.random() * 255),
              (int) (Math.random() * 255),
              (int) (Math.random() * 255),
              150));
    } else {
      setBackground(null);
    }
    revalidate();
    repaint();
  }

  private static final int BASE_SCROLL = 16; // logical pixels
  private final double scale = Toolkit.getDefaultToolkit().getScreenResolution() / 96.0;

  @Override
  public Dimension getPreferredScrollableViewportSize() {
    return getPreferredSize();
  }

  @Override
  public int getScrollableUnitIncrement(Rectangle visibleRect, int orientation, int direction) {
    return (int) Math.round(BASE_SCROLL * scale);
  }

  @Override
  public int getScrollableBlockIncrement(Rectangle visibleRect, int orientation, int direction) {
    return (int) (visibleRect.height * scale);
  }

  @Override
  public boolean getScrollableTracksViewportWidth() {
    return true;
  }

  @Override
  public boolean getScrollableTracksViewportHeight() {
    return false;
  }
}

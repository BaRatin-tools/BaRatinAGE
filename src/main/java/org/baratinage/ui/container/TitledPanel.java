package org.baratinage.ui.container;

import java.util.ArrayList;
import java.util.List;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.baratinage.AppSetup;
import org.baratinage.ui.component.BorderlessButton;
import org.baratinage.ui.component.Title;

public class TitledPanel {

    private JComponent content;
    private SimpleFlowPanel panel;
    private Title title;
    private JButton collapseToggle;
    private String titleText;
    private Icon titleIcon;

    private final List<ChangeListener> changeListeners = new ArrayList<>();

    private boolean collapsible = false;
    private boolean collapsed = false;

    public TitledPanel(JComponent content) {
        this.content = content;
        title = new Title();
        collapseToggle = new BorderlessButton();
        collapseToggle.addActionListener(e -> toggleCollapsed());
        collapseToggle.setVisible(false);
    }

    public void setText(String text) {
        titleText = text;
        title.setText(text);
    }

    public void setIcon(Icon icon) {
        titleIcon = icon;
        title.setIcon(icon);
    }

    public Title getTitle() {
        return title;
    }

    public SimpleFlowPanel getTitledPanel() {
        if (panel == null) {
            SimpleFlowPanel header = new SimpleFlowPanel();
            header.addChild(title, 0f);
            header.addChild(collapseToggle, 0f, SimpleFlowPanel.ALIGN.CENTER);

            panel = new SimpleFlowPanel(true);
            panel.addChild(header, false);
            panel.addChild(content, true);
            updateCollapseVisuals();
        }
        return panel;
    }

    public JComponent getContent() {
        return content;
    }

    public String getText() {
        return titleText;
    }

    public Icon getIcon() {
        return titleIcon;
    }

    public void setCollapsible(boolean collapsible) {
        if (!collapsible && collapsed) {
            // leaving collapse mode always restores the content
            content.setVisible(true);
            collapsed = false;
        }
        this.collapsible = collapsible;
        collapseToggle.setVisible(collapsible);
        updateCollapseVisuals();
    }

    public boolean isCollapsible() {
        return collapsible;
    }

    public void setCollapsed(boolean collapsed) {
        boolean next = collapsible && collapsed;
        if (next == this.collapsed) {
            return;
        }
        this.collapsed = next;
        updateCollapseVisuals();
        fireChangeListeners();
    }

    public boolean isCollapsed() {
        return collapsed;
    }

    public void toggleCollapsed() {
        setCollapsed(!collapsed);
    }

    public void addChangeListener(ChangeListener listener) {
        changeListeners.add(listener);
    }

    public void removeChangeListener(ChangeListener listener) {
        changeListeners.remove(listener);
    }

    private void fireChangeListeners() {
        ChangeEvent event = new ChangeEvent(this);
        for (ChangeListener listener : changeListeners) {
            listener.stateChanged(event);
        }
    }

    private void updateCollapseVisuals() {
        if (collapsible) {
            content.setVisible(!collapsed);
            collapseToggle.setIcon(
                    collapsed ? AppSetup.ICONS.CHEVRON_RIGHT : AppSetup.ICONS.CHEVRON_DOWN);
        }
        if (panel != null) {
            panel.revalidate();
            panel.repaint();
        }
    }
}

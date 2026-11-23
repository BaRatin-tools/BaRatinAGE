package org.baratinage.ui.commons.variable_parameter;

import java.util.ArrayList;
import java.util.List;
import javax.swing.Icon;
import javax.swing.JButton;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.baratinage.AppSetup;
import org.baratinage.translation.T;
import org.baratinage.ui.component.CommonDialog;
import org.baratinage.ui.component.SimpleList;
import org.baratinage.ui.container.SimpleFlowPanel;
import org.json.JSONArray;
import org.json.JSONObject;

public class PeriodSetsPanel extends SimpleFlowPanel {

  private static final Icon periodSetIcon = AppSetup.ICONS.getCustomAppImageIcon("period_set.svg");

  private final SimpleList<SimplePeriodSetPanel> periodSetList;
  private final SimpleFlowPanel periodSetConfigPanel;

  public PeriodSetsPanel() {

    setGap(5);

    periodSetList = new SimpleList<>();
    periodSetConfigPanel = new SimpleFlowPanel(true);
    periodSetConfigPanel.setGap(5);
    periodSetConfigPanel.setPadding(5);

    periodSetList.addSelectionChangeListeners(e -> updateConfigPanel());

    JButton addBtn = new JButton();
    addBtn.setIcon(AppSetup.ICONS.MORE);

    addBtn.addActionListener(e -> {
      int n = periodSetList.getItemCount();
      SimplePeriodSetPanel ps = new SimplePeriodSetPanel(T.text("period_set_name", n + 1), 2);
      ps.addChangeListener(l -> {
        updatePeriodSetLabel(ps);
        firePeriodSetListChangeListeners();
      });
      T.updateHierarchy(this, ps);
      periodSetList.addItem(ps.getLabelName(), periodSetIcon, ps);
      periodSetList.setSelected(ps);
      updatePeriodSetLabel(ps);
      firePeriodSetListChangeListeners();
    });

    SimpleFlowPanel left = new SimpleFlowPanel(true);
    left.setGap(5);
    left.addChild(addBtn, false);
    left.addChild(periodSetList, true);

    addChild(left, false);
    addChild(periodSetConfigPanel, true);

    T.updateHierarchy(this, periodSetConfigPanel);
    T.t(
        this,
        () -> {
          addBtn.setText(T.html("add"));
        });
  }

  private void updateConfigPanel() {
    SimplePeriodSetPanel ps = periodSetList.getSelectedObject();
    T.clear(periodSetConfigPanel);
    // T.updateHierarchy(this, periodSetConfigPanel); // FIXME: should not be needed, see T.clear()
    periodSetConfigPanel.removeAll();
    if (ps == null) {
      return;
    }

    JButton delBtn = new JButton();
    delBtn.setIcon(AppSetup.ICONS.TRASH);

    delBtn.addActionListener(e -> {
      // FIXME: should check if the period set is currently used
      boolean yes = CommonDialog.confirmDialog(T.html("delete_period_set"));
      if (yes) {
        periodSetList.removeItem(ps);
        firePeriodSetListChangeListeners();
        T.clear(ps);
      }
    });

    T.t(periodSetConfigPanel, () -> delBtn.setToolTipText(T.text("delete")));

    periodSetConfigPanel.addChild(ps, false);
    periodSetConfigPanel.addChild(delBtn, 0, SimpleFlowPanel.ALIGN.END);
  }

  private void updatePeriodSetLabel(SimplePeriodSetPanel ps) {
    int psIndex = periodSetList.getFirstIndex(ps);
    if (psIndex == -1) {
      return;
    }
    periodSetList.setItemLabel(
        psIndex, "%s (%d)".formatted(ps.getLabelName(), ps.getNumberOfPeriods()));
  }

  private final List<ChangeListener> periodSetListChangeListener = new ArrayList<>();

  public void addPeriodSetListChangeListener(ChangeListener l) {
    periodSetListChangeListener.add(l);
  }

  public void removePeriodSetListChangeListener(ChangeListener l) {
    periodSetListChangeListener.remove(l);
  }

  protected void firePeriodSetListChangeListeners() {
    for (ChangeListener l : periodSetListChangeListener) {
      l.stateChanged(new ChangeEvent(this));
    }
  }

  public List<SimplePeriodSetPanel> getPeriodSets() {
    return periodSetList.getAllObjects();
  }

  public JSONObject toJSON() {
    JSONObject json = new JSONObject();

    JSONArray itemsJSON = new JSONArray();
    List<SimplePeriodSetPanel> periodSets = periodSetList.getAllObjects();
    int n = periodSets.size();
    for (int k = 0; k < n; k++) {
      itemsJSON.put(k, periodSets.get(k).toJSON());
    }
    json.put("items", itemsJSON);

    return json;
  }

  public void fromJSON(JSONObject json) {
    periodSetList.clearList();

    JSONArray itemsJSON = json.optJSONArray("items");
    if (itemsJSON != null) {
      int n = itemsJSON.length();
      for (int k = 0; k < n; k++) {
        JSONObject itemJSON = itemsJSON.optJSONObject(k);
        if (itemJSON == null) {
          continue;
        }
        SimplePeriodSetPanel ps = SimplePeriodSetPanel.fromJSON(itemJSON);
        ps.addChangeListener(l -> {
          updatePeriodSetLabel(ps);
          firePeriodSetListChangeListeners();
        });
        T.updateHierarchy(this, ps);
        periodSetList.addItem(ps.getLabelName(), periodSetIcon, ps);
        updatePeriodSetLabel(ps);
      }
    }

    firePeriodSetListChangeListeners();
  }
}

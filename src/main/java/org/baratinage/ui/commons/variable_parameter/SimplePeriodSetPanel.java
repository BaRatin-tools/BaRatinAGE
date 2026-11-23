package org.baratinage.ui.commons.variable_parameter;

import java.util.ArrayList;
import java.util.List;
import javax.swing.JLabel;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.baratinage.jbam.PeriodSet;
import org.baratinage.translation.T;
import org.baratinage.ui.component.SimpleIntegerField;
import org.baratinage.ui.component.SimpleTextField;
import org.baratinage.ui.container.SimpleFlowPanel;
import org.baratinage.utils.Misc;
import org.json.JSONObject;

public class SimplePeriodSetPanel extends SimpleFlowPanel implements IPeriodSet {

  // FIXME: this class should support period date/time transitions instead

  public final String id;
  private String name;
  private int nPeriods;

  private final SimpleTextField nameField;
  private final SimpleIntegerField nPeriodsField;

  public SimplePeriodSetPanel(String name, int nPeriods) {
    this(Misc.getId(), name, nPeriods);
  }

  private SimplePeriodSetPanel(String id, String name, int nPeriods) {
    super(true);
    this.id = id;
    this.name = name;
    this.nPeriods = nPeriods;

    nameField = new SimpleTextField();
    nPeriodsField = new SimpleIntegerField(2, 10000, 1);

    nameField.setText(getLabelName());
    nPeriodsField.setValue(getNumberOfPeriods());

    nameField.addChangeListener(e -> {
      this.name = nameField.getText();
      fireChangeListeners();
    });

    nPeriodsField.addChangeListener(e -> {
      this.nPeriods = nPeriodsField.getIntValue();
      fireChangeListeners();
    });

    JLabel nameLabel = new JLabel();
    JLabel nPeriodsLabel = new JLabel();

    T.t(this, nameLabel, false, "name");
    T.t(this, nPeriodsLabel, false, "number_of_period");

    addChild(nameLabel, false);
    addChild(nameField, false);
    addChild(nPeriodsLabel, false);
    addChild(nPeriodsField, false);
  }

  public void setLabelName(String name) {
    this.name = name;
    fireChangeListeners();
  }

  public String getLabelName() {
    return this.name;
  }

  public void setNumberOfPeriod(int n) {
    this.nPeriods = n;
    fireChangeListeners();
  }

  public int getNumberOfPeriods() {
    return this.nPeriods;
  }

  private final List<ChangeListener> changeListeners = new ArrayList<>();

  public void addChangeListener(ChangeListener l) {
    changeListeners.add(l);
  }

  public void removeChangeListener(ChangeListener l) {
    changeListeners.remove(l);
  }

  protected void fireChangeListeners() {
    for (ChangeListener l : changeListeners) {
      l.stateChanged(new ChangeEvent(this));
    }
  }

  public JSONObject toJSON() {
    JSONObject json = new JSONObject();
    json.put("id", id);
    json.put("name", name);
    json.put("nPeriods", nPeriods);
    return json;
  }

  public static SimplePeriodSetPanel fromJSON(JSONObject json) {
    return new SimplePeriodSetPanel(
        json.getString("id"), json.getString("name"), json.getInt("nPeriods"));
  }

  @Override
  public PeriodSet getPeriodSet() {
    return new PeriodSet(getNumberOfPeriods());
  }
}

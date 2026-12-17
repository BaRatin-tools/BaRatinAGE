package org.baratinage.ui.commons;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.Icon;
import javax.swing.JLabel;
import org.baratinage.AppSetup;
import org.baratinage.jbam.AbstractParameter;
import org.baratinage.jbam.CalibrationData;
import org.baratinage.jbam.UncertainData;
import org.baratinage.jbam.utils.PeriodLayout;
import org.baratinage.translation.T;
import org.baratinage.ui.bam.ICalibrationData;
import org.baratinage.ui.bam.IPriors;
import org.baratinage.ui.commons.variable_parameter.PeriodSetsPanel;
import org.baratinage.ui.commons.variable_parameter.SimplePeriodSetPanel;
import org.baratinage.ui.component.SimpleComboBox;
import org.baratinage.ui.container.SimpleFlowPanel;
import org.json.JSONArray;
import org.json.JSONObject;

public class PeriodSetFields extends SimpleFlowPanel implements ICalibrationData {

  private static final Icon periodSetIcon = AppSetup.ICONS.getCustomAppImageIcon("period_set.svg");

  private PeriodLayout layout;

  private PeriodSetsPanel periodSetPanel;

  private ICalibrationData calibrationData;

  private final List<JLabel> labels = new ArrayList<>();
  private final List<SimpleComboBox> fields = new ArrayList<>();

  private List<String> builtFieldNames = List.of();
  private String[] builtColumnNames = new String[0];

  public PeriodSetFields() {
    super();
    setGap(5);
    setPadding(5);
    setBorder(BorderFactory.createTitledBorder(T.text("period_set_columns")));
  }

  public void configure(PeriodSetsPanel periodSets, IPriors priors, ICalibrationData calData) {
    if (periodSets == null || priors == null || calData == null) {
      layout = null;
      calibrationData = null;
      periodSetPanel = null;
      resetFields();
      return;
    }

    AbstractParameter[] parameters = priors.getParameters();

    if (parameters == null) {
      layout = null;
      calibrationData = null;
      periodSetPanel = null;
      resetFields();
      return;
    }

    layout = parameters == null ? null : new PeriodLayout(parameters);

    periodSetPanel = periodSets;
    calibrationData = calData;

    if (layout == null || layout.getPeriodSetIds().size() == 0) {
      resetFields();
      return;
    }

    buildFields();
  }

  private void resetFields() {
    setVisible(false);
    labels.clear();
    fields.clear();
    removeAll();
    builtFieldNames = List.of();
    builtColumnNames = new String[0];
  }

  private void buildFields() {

    // Resolve display names for the current layout
    List<String> periodSetIds = layout.getPeriodSetIds();
    List<String> periodSetNames = new ArrayList<>();
    List<SimplePeriodSetPanel> periodSetPanels = periodSetPanel.getPeriodSets();
    for (String id : periodSetIds) {
      String name = null;
      for (SimplePeriodSetPanel psp : periodSetPanels) {
        if (psp.id.equals(id)) {
          name = psp.getLabelName();
          break;
        }
      }
      periodSetNames.add(name == null ? id : name);
    }

    String[] periodSetColumnNames = calibrationData.getPeriodSetNames().toArray(String[]::new);

    //  same period sets, keep the existing fields
    if (fields.size() == periodSetNames.size() && periodSetNames.equals(builtFieldNames)) {
      setVisible(true);
      if (!Arrays.equals(periodSetColumnNames, builtColumnNames)) {
        for (SimpleComboBox cb : fields) {
          String previous = cb.getSelectedIndex() < 0 ? null : cb.getCurrentText();
          cb.setItems(periodSetColumnNames, periodSetIcon, true); // silent refresh
          if (previous != null) {
            cb.setSelectedItem(previous, true); // kept only if still available
          }
        }
        builtColumnNames = periodSetColumnNames;
      }
      return;
    }

    // different period sets, rebuild
    resetFields();
    setVisible(true);

    for (int k = 0; k < periodSetNames.size(); k++) {
      SimpleFlowPanel panel = new SimpleFlowPanel();
      panel.setGap(5);

      JLabel label = new JLabel();
      SimpleComboBox cb = new SimpleComboBox();

      cb.setItems(periodSetColumnNames, periodSetIcon);

      label.setText(periodSetNames.get(k));
      panel.addChild(label, false);
      panel.addChild(cb, true);

      labels.add(label);
      fields.add(cb);

      addChild(panel, false);
    }

    builtFieldNames = periodSetNames;
    builtColumnNames = periodSetColumnNames;
  }

  @Override
  public UncertainData[] getInputs() {
    if (calibrationData == null) return null;
    return calibrationData.getInputs();
  }

  @Override
  public UncertainData[] getOutputs() {
    if (calibrationData == null) return null;
    return calibrationData.getOutputs();
  }

  @Override
  public CalibrationData getCalibrationData() {
    if (calibrationData == null) return null;
    List<String> periodSetNames = getPeriodSetNames();
    return calibrationData.getCalibrationData(periodSetNames);
  }

  @Override
  public List<String> getPeriodSetNames() {
    List<String> periodSetNames = new ArrayList<>();
    for (SimpleComboBox cb : fields) {
      String txt = cb.getCurrentText();
      if (txt != null) {
        periodSetNames.add(txt);
      }
    }
    return periodSetNames;
  }

  @Override
  public CalibrationData getCalibrationData(List<String> periodSetNames) {
    return getCalibrationData();
  }

  public JSONObject toJSON() {
    JSONObject json = new JSONObject();
    JSONArray columns = new JSONArray();
    for (SimpleComboBox cb : fields) {
      // "" means "no column selected"
      columns.put(cb.getSelectedIndex() < 0 ? "" : cb.getCurrentText());
    }
    json.put("periodSetColumns", columns);
    return json;
  }

  public void fromJSON(JSONObject obj) {
    if (obj == null) return;
    JSONArray columns = obj.optJSONArray("periodSetColumns");
    if (columns == null) return;
    int n = Math.min(fields.size(), columns.length());
    for (int k = 0; k < n; k++) {
      fields.get(k).setSelectedItem(columns.optString(k, ""), true);
    }
  }
}

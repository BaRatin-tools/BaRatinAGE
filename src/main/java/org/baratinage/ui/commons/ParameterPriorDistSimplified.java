package org.baratinage.ui.commons;

import javax.swing.Icon;
import org.baratinage.jbam.Distribution;
import org.baratinage.jbam.DistributionType;
import org.baratinage.jbam.Parameter;
import org.baratinage.ui.component.SimpleNumberField;
import org.baratinage.ui.container.SimpleGridPanel;
import org.json.JSONArray;
import org.json.JSONObject;

public class ParameterPriorDistSimplified extends ParameterPriorDist {

  private static final class MeanUncertaintyRow extends ParameterPriorRow {

    final SimpleNumberField mean = new SimpleNumberField();
    final SimpleNumberField uncertainty = new SimpleNumberField();

    MeanUncertaintyRow() {
      mean.addChangeListener(l -> fireChangeListeners());
      uncertainty.addChangeListener(l -> fireChangeListeners());
    }

    @Override
    public void setEnabled(boolean enabled) {
      super.setEnabled(enabled);
      mean.setEnabled(enabled);
      uncertainty.setEnabled(enabled);
    }

    @Override
    protected void updateInitialGuessField() {
      // an initial guess is only meaningful for an explicit distribution
    }

    @Override
    public JSONObject toJSON() {
      JSONObject json = new JSONObject();
      json.put("mean", mean.getDoubleValue());
      json.put("uncertainty", uncertainty.getDoubleValue());
      return json;
    }

    @Override
    public void fromJSON(JSONObject json) {
      if (json.has("mean")) {
        mean.setValue(json.optDouble("mean"));
      }
      if (json.has("uncertainty")) {
        uncertainty.setValue(json.optDouble("uncertainty"));
      }
    }
  }

  public ParameterPriorDistSimplified() {
    super("", false, MeanUncertaintyRow::new);
  }

  public ParameterPriorDistSimplified(Icon icon, String symbol, String unit) {
    this();
    setIcon(icon);
    setSymbolUnitLabels(symbol, unit);
  }

  private MeanUncertaintyRow constantRow() {
    return (MeanUncertaintyRow) constantParameter;
  }

  private MeanUncertaintyRow periodRow(int index) {
    return (MeanUncertaintyRow) variableSubParameters.get(index);
  }

  @Override
  protected void initRowFromConstant(ParameterPriorRow row) {
    super.initRowFromConstant(row);
    MeanUncertaintyRow meanUncertaintyRow = (MeanUncertaintyRow) row;
    meanUncertaintyRow.mean.setValue(constantRow().mean.getDoubleValue());
    meanUncertaintyRow.uncertainty.setValue(constantRow().uncertainty.getDoubleValue());
  }

  public void setDefaultValues(double mean, double uncertainty) {
    constantRow().mean.setValue(mean);
    constantRow().uncertainty.setValue(uncertainty);
  }

  @Override
  public Parameter getParameter() {
    MeanUncertaintyRow constant = constantRow();
    if (!constant.mean.isValueValid() || !constant.uncertainty.isValueValid()) {
      return null;
    }
    double mean = constant.mean.getDoubleValue();
    double std = constant.uncertainty.getDoubleValue() / 2;
    Distribution d = new Distribution(DistributionType.GAUSSIAN, mean, std);
    return new Parameter(constant.label.getText(), mean, d);
  }

  public Double[] getMeanValues() {
    if (currentPeriodSet == null) {
      return new Double[0];
    }
    int n = currentPeriodSet.getNumberOfPeriods();
    Double[] means = new Double[n];
    for (int k = 0; k < n; k++) {
      MeanUncertaintyRow row = periodRow(k);
      means[k] = row.mean.isValueValid() ? row.mean.getDoubleValue() : null;
    }
    return means;
  }

  public Double[] getStdValues() {
    if (currentPeriodSet == null) {
      return new Double[0];
    }
    int n = currentPeriodSet.getNumberOfPeriods();
    Double[] stds = new Double[n];
    for (int k = 0; k < n; k++) {
      MeanUncertaintyRow row = periodRow(k);
      stds[k] = row.uncertainty.isValueValid() ? row.uncertainty.getDoubleValue() / 2.0 : null;
    }
    return stds;
  }

  public Double getMeanValue() {
    MeanUncertaintyRow constant = constantRow();
    return constant.mean.isValueValid() ? constant.mean.getDoubleValue() : null;
  }

  public Double getUncertaintyValue() {
    MeanUncertaintyRow constant = constantRow();
    return constant.uncertainty.isValueValid() ? constant.uncertainty.getDoubleValue() : null;
  }

  public Double getStdValue() {
    Double uncertainty = getUncertaintyValue();
    return uncertainty == null ? null : uncertainty / 2.0;
  }

  /*
   * The grid is expecting 6 columns:
   * - icon
   * - label
   * - symbol+unit
   * - mean
   * - uncertainty
   * - lock/menu
   */
  @Override
  public int addToGrid(SimpleGridPanel grid, int firstRow) {
    MeanUncertaintyRow constant = constantRow();
    grid.add(constant.icon, SimpleGridPanel.cell(0, firstRow));
    grid.add(constant.label, SimpleGridPanel.cell(1, firstRow));
    grid.add(constant.symbolAndUnit, SimpleGridPanel.cell(2, firstRow));
    grid.add(menuButton, SimpleGridPanel.cell(5, firstRow));
    if (!isVariable()) {
      grid.add(constant.mean, SimpleGridPanel.cell(3, firstRow));
      grid.add(constant.uncertainty, SimpleGridPanel.cell(4, firstRow));
    } else {
      grid.add(periodSetCombobox, SimpleGridPanel.cell(3, firstRow).span(2, 1));
      if (currentPeriodSet != null) {
        for (int k = 0; k < currentPeriodSet.getNumberOfPeriods(); k++) {
          firstRow++;
          MeanUncertaintyRow row = periodRow(k);
          grid.add(row.label, SimpleGridPanel.cell(1, firstRow).span(2, 1));
          grid.add(row.mean, SimpleGridPanel.cell(3, firstRow));
          grid.add(row.uncertainty, SimpleGridPanel.cell(4, firstRow));
        }
      }
    }
    return firstRow + 1;
  }

  @Override
  public JSONObject toJSON() {
    JSONObject json = new JSONObject();
    json.put("mean", getMeanValue());
    json.put("uncertainty", getUncertaintyValue());
    json.put("isLocked", isLocked());
    addVariableFieldsToJSON(json);
    return json;
  }

  @Override
  public void fromJSON(JSONObject json) {
    MeanUncertaintyRow mur = constantRow();
    if (json.has("mean") || json.has("uncertainty")) {
      if (json.has("mean")) {
        mur.mean.setValue(json.optDouble("mean"));
      }
      if (json.has("uncertainty")) {
        mur.uncertainty.setValue(json.optDouble("uncertainty"));
      }
    } else if (json.has("distributionParameters")) {
      JSONArray parameters = json.optJSONArray("distributionParameters");
      if (parameters != null && parameters.length() == 2) {
        Double mean = parameters.optDouble(0);
        Double std = parameters.optDouble(1);
        mur.mean.setValue(mean);
        mur.uncertainty.setValue(std == null ? null : Double.valueOf(2 * std));
      }
    }
    if (json.has("isLocked")) {
      setLock(json.getBoolean("isLocked"));
    }
    loadVariableFieldsFromJSON(json);
  }
}

package org.baratinage.ui.commons.parameter;

import javax.swing.Icon;
import org.baratinage.ui.component.SimpleNumberField;
import org.baratinage.ui.container.SimpleGridPanel;

public class ParameterPriorDistSimplified extends ParameterPriorDist {

  private static final class MeanUncertaintyRow extends ParameterPriorRow {

    final SimpleNumberField mean = new SimpleNumberField();
    final SimpleNumberField uncertainty = new SimpleNumberField();

    MeanUncertaintyRow() {
      super(new MeanUncertaintyValues());
      mean.addChangeListener(l -> {
        pullValuesFromWidgets();
        fireChangeListeners();
      });
      uncertainty.addChangeListener(l -> {
        pullValuesFromWidgets();
        fireChangeListeners();
      });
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
    protected void applyValuesToWidgets() {
      if (mean == null || uncertainty == null) {
        return;
      }
      MeanUncertaintyValues values = (MeanUncertaintyValues) getValues();
      mean.setValue(values.getMean());
      uncertainty.setValue(values.getUncertainty());
    }

    @Override
    protected void pullValuesFromWidgets() {
      if (mean == null || uncertainty == null) {
        return;
      }
      MeanUncertaintyValues values = (MeanUncertaintyValues) getValues();
      values.setMean(mean.getDoubleValue());
      values.setUncertainty(uncertainty.getDoubleValue());
    }
  }

  public ParameterPriorDistSimplified() {
    super("", false, MeanUncertaintyRow::new, MeanUncertaintyValues::new);
  }

  public ParameterPriorDistSimplified(Icon icon, String symbol, String unit) {
    this();
    setIcon(icon);
    setSymbolUnitLabels(symbol, unit);
  }

  private MeanUncertaintyRow constantRow() {
    return (MeanUncertaintyRow) constantParameter;
  }

  private MeanUncertaintyValues constantValues() {
    return (MeanUncertaintyValues) constantRow().getValues();
  }

  private MeanUncertaintyValues periodValues(int index) {
    return (MeanUncertaintyValues) variableSubParameters.get(index).getValues();
  }

  @Override
  protected void initRowFromConstant(ParameterPriorRow row) {
    MeanUncertaintyRow meanUncertaintyRow = (MeanUncertaintyRow) row;
    MeanUncertaintyRow constant = constantRow();
    meanUncertaintyRow.mean.setValue(constant.mean.getDoubleValue());
    meanUncertaintyRow.uncertainty.setValue(constant.uncertainty.getDoubleValue());
    meanUncertaintyRow.pullValuesFromWidgets();
  }

  public void setDefaultValues(double mean, double uncertainty) {
    MeanUncertaintyValues values = constantValues();
    values.setMean(mean);
    values.setUncertainty(uncertainty);
    constantRow().setValues(values);
  }

  public Double[] getMeanValues() {
    int n = currentPeriodSet == null ? 0 : currentPeriodSet.getNumberOfPeriods();
    Double[] means = new Double[n];
    for (int k = 0; k < n; k++) {
      means[k] = k < variableSubParameters.size() ? periodValues(k).getMean() : null;
    }
    return means;
  }

  public Double[] getStdValues() {
    int n = currentPeriodSet == null ? 0 : currentPeriodSet.getNumberOfPeriods();
    Double[] stds = new Double[n];
    for (int k = 0; k < n; k++) {
      stds[k] = k < variableSubParameters.size() ? periodValues(k).getStd() : null;
    }
    return stds;
  }

  public Double getMeanValue() {
    return constantValues().getMean();
  }

  public Double getUncertaintyValue() {
    return constantValues().getUncertainty();
  }

  public Double getStdValue() {
    return constantValues().getStd();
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
          MeanUncertaintyRow row = (MeanUncertaintyRow) variableSubParameters.get(k);
          grid.add(row.label, SimpleGridPanel.cell(1, firstRow).span(2, 1));
          grid.add(row.mean, SimpleGridPanel.cell(3, firstRow));
          grid.add(row.uncertainty, SimpleGridPanel.cell(4, firstRow));
        }
      }
    }
    return firstRow + 1;
  }
}

package org.baratinage.ui.commons;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.baratinage.jbam.Distribution;
import org.baratinage.jbam.DistributionType;
import org.baratinage.translation.T;
import org.baratinage.ui.component.SimpleComboBox;
import org.baratinage.ui.component.SimpleNumberField;
import org.baratinage.ui.container.SimpleFlowPanel;

public class DistributionField implements ChangeListener {

  private final HashMap<DistributionType, List<SimpleNumberField>> allParameterFields;
  public final SimpleFlowPanel parameterFieldsPanel;
  public final List<SimpleNumberField> parameterFields;
  public final SimpleComboBox distributionCombobox;

  private final List<DistributionType> supportedDistributionTypes = new ArrayList<>();
  private final DistributionType[] DISTRIBUTION_TYPES = DistributionType.values();

  private DistributionType currentDistributionType = null;

  public DistributionField() {
    for (DistributionType d : DISTRIBUTION_TYPES) {
      supportedDistributionTypes.add(d);
    }

    allParameterFields = new HashMap<>();
    for (DistributionType d : supportedDistributionTypes) {
      List<SimpleNumberField> parameterFields = new ArrayList<>();
      for (String pName : d.parameterNames) {
        SimpleNumberField field = new SimpleNumberField();
        T.updateHierarchy(this, field);
        field.setInnerLabel(T.text(pName));
        field.addChangeListener(this);
        parameterFields.add(field);
      }
      allParameterFields.put(d, parameterFields);
    }
    parameterFields = new ArrayList<>();
    parameterFieldsPanel = new SimpleFlowPanel();
    parameterFieldsPanel.setGap(5);
    distributionCombobox = new SimpleComboBox();
    distributionCombobox.addChangeListener(chEvt -> {
      int index = distributionCombobox.getSelectedIndex();
      if (index == -1 || index >= supportedDistributionTypes.size()) {
        return;
      }
      setCurrentDistributionType(supportedDistributionTypes.get(index));
      fireChangeListeners();
    });

    setSupportedDistribution(DISTRIBUTION_TYPES, false);
    T.t(
        this,
        () -> {
          setSupportedDistribution(
              supportedDistributionTypes.toArray(
                  new DistributionType[supportedDistributionTypes.size()]),
              true);
        });
  }

  public void setEnabled(boolean enabled) {
    distributionCombobox.setEnabled(enabled);
    for (List<SimpleNumberField> fields : allParameterFields.values()) {
      for (SimpleNumberField field : fields) {
        field.setEnabled(enabled);
      }
    }
  }

  private SimpleNumberField getParameterField(int index) {
    DistributionType distType = getDistributionType();
    if (distType == null) {
      return null;
    }
    if (index < 0 || index >= distType.parameterNames.length) {
      return null;
    }
    return parameterFields.get(index);
  }

  private void setCurrentDistributionType(DistributionType distributionType) {
    currentDistributionType = distributionType;
    updateParameterFieldsPanel();
  }

  // rebuilds the displayed fields from the current distribution type
  private void updateParameterFieldsPanel() {
    parameterFieldsPanel.removeAll();
    parameterFields.clear();
    List<SimpleNumberField> fields =
        currentDistributionType == null ? null : allParameterFields.get(currentDistributionType);
    if (fields != null) {
      for (SimpleNumberField field : fields) {
        parameterFieldsPanel.addChild(field);
        parameterFields.add(field);
      }
    }
    parameterFieldsPanel.updateUI();
  }

  public DistributionType getDistributionType() {
    // the current type is only valid as long as it is still supported
    if (currentDistributionType == null
        || !supportedDistributionTypes.contains(currentDistributionType)) {
      return null;
    }
    return currentDistributionType;
  }

  public Double getParameter(int index) {
    SimpleNumberField field = getParameterField(index);
    return field != null && field.isValueValid() ? field.getDoubleValue() : null;
  }

  public Double[] getParameters() {
    DistributionType distributionType = getDistributionType();
    if (distributionType == null) {
      return null;
    }
    int nPars = distributionType.parameterNames.length;
    Double[] parValues = new Double[nPars];
    for (int k = 0; k < nPars; k++) {
      parValues[k] = getParameter(k);
    }
    return parValues;
  }

  public boolean setDistributionType(DistributionType distributionType) {
    return setDistributionType(distributionType, false);
  }

  public boolean setDistributionType(DistributionType distributionType, boolean silent) {
    if (distributionType == null) {
      return false;
    }
    int index = supportedDistributionTypes.indexOf(distributionType);
    if (index == -1) {
      return false;
    }
    distributionCombobox.setSelectedItem(index, silent);
    setCurrentDistributionType(distributionType);
    return true;
  }

  public void setParameter(int index, Double value) {
    DistributionType distributionType = getDistributionType();
    if (distributionType == null) {
      return;
    }
    if (index < 0 || index >= distributionType.parameterNames.length) {
      return;
    }
    SimpleNumberField field = parameterFields.get(index);
    field.setValue(value);
  }

  public void setParameters(Double... values) {
    DistributionType distributionType = getDistributionType();
    if (distributionType == null) {
      return;
    }
    int n = distributionType.parameterNames.length;
    if (n != values.length) {
      return;
    }
    for (int k = 0; k < n; k++) {
      parameterFields.get(k).setValue(values[k]);
    }
  }

  public Distribution getDistribution() {
    DistributionType distributionType = getDistributionType();
    if (distributionType == null) {
      return null;
    }
    int nPars = distributionType.parameterNames.length;
    double[] parValues = new double[nPars];
    for (int k = 0; k < nPars; k++) {
      SimpleNumberField field = getParameterField(k);
      if (!field.isValueValid()) {
        return null;
      }
      parValues[k] = field.getDoubleValue();
    }
    return new Distribution(distributionType, parValues);
  }

  private final List<ChangeListener> changeListeners = new ArrayList<>();

  public void addChangeListener(ChangeListener l) {
    changeListeners.add(l);
  }

  public void removeChangeListener(ChangeListener l) {
    changeListeners.remove(l);
  }

  private void fireChangeListeners() {
    for (ChangeListener l : changeListeners) {
      l.stateChanged(new ChangeEvent(this));
    }
  }

  @Override
  public void stateChanged(ChangeEvent e) {
    fireChangeListeners();
  }

  private void setSupportedDistribution(DistributionType[] distributionTypes, boolean silent) {
    DistributionType selectedDist = getDistributionType();
    supportedDistributionTypes.clear();
    int n = distributionTypes.length;
    String[] distribLabels = new String[n];
    for (int k = 0; k < n; k++) {
      supportedDistributionTypes.add(distributionTypes[k]);
      List<SimpleNumberField> parameterFields = allParameterFields.get(distributionTypes[k]);
      for (int i = 0; i < parameterFields.size(); i++) {
        parameterFields.get(i).setInnerLabel(T.text(distributionTypes[k].parameterNames[i]));
      }
      distribLabels[k] = T.text("dist_" + distributionTypes[k].bamName);
    }
    distributionCombobox.setEmptyItem(null);
    distributionCombobox.setItems(distribLabels, true);

    // the previous selection is only kept if it is still supported, otherwise fall back on the
    // first supported distribution type
    currentDistributionType = null;
    boolean selected = setDistributionType(selectedDist, silent);
    if (!selected && n > 0) {
      selected = setDistributionType(supportedDistributionTypes.get(0), silent);
    }
    if (!selected) {
      updateParameterFieldsPanel(); // no supported distribution left: clear the fields
    }
  }

  public void setSupportedDistribution(List<DistributionType> distributionTypes) {
    setSupportedDistribution(
        distributionTypes.toArray(new DistributionType[distributionTypes.size()]), false);
  }
}

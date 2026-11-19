package org.baratinage.ui.commons;

import java.util.ArrayList;
import java.util.List;
import javax.swing.JLabel;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.baratinage.jbam.Distribution;
import org.baratinage.jbam.DistributionType;
import org.baratinage.jbam.Parameter;
import org.baratinage.ui.component.EquationLabel;
import org.baratinage.ui.component.SimpleNumberField;
import org.json.JSONArray;
import org.json.JSONObject;

public class ParameterPriorRow {

  public final JLabel icon = new JLabel();
  public final EquationLabel symbolAndUnit =
      new EquationLabel(); // FIXME: I should split symbol and unit
  public final JLabel label = new JLabel();
  public final DistributionField field = new DistributionField();
  public final SimpleNumberField initialGuess = new SimpleNumberField();

  private boolean autoInitialGuess = false;
  private boolean isEnabled = false;

  public ParameterPriorRow() {
    field.addChangeListener(l -> updateInitialGuessField());
    field.addChangeListener(l -> fireChangeListeners());
    initialGuess.addChangeListener(l -> fireChangeListeners());
  }

  public void setAutoInitialGuess(boolean auto) {
    autoInitialGuess = auto;
    updateInitialGuessField();
    updateEnableState();
  }

  public void setEnabled(boolean enabled) {
    isEnabled = enabled;
    updateEnableState();
  }

  protected void updateEnableState() {
    field.setEnabled(isEnabled);
    initialGuess.setEnabled(isEnabled && !autoInitialGuess);
  }

  protected void updateInitialGuessField() {
    if (!autoInitialGuess) {
      return;
    }
    Distribution dist = field.getDistribution();
    if (dist != null) {
      Double median = dist.getMedian();
      if (median != null) {
        initialGuess.setValue(median);
      }
    } else {
      initialGuess.setValue(Double.NaN);
    }
  }

  public Parameter toParameter(String name) {
    Distribution distribution = field.getDistribution();
    if (distribution == null) {
      return null;
    }
    if (!initialGuess.isValueValid()) {
      return null;
    }
    return new Parameter(name, initialGuess.getDoubleValue(), distribution);
  }

  public JSONObject toJSON() {
    JSONObject json = new JSONObject();

    DistributionType distributionType = field.getDistributionType();
    if (distributionType != null) {
      json.put("distributionBamName", distributionType.bamName);

      Double[] parameterValues = field.getParameters();
      int nPars = parameterValues == null ? 0 : parameterValues.length;
      JSONArray parameterValuesJSON = new JSONArray();
      for (int k = 0; k < nPars; k++) {
        parameterValuesJSON.put(k, parameterValues[k]);
      }
      json.put("distributionParameters", parameterValuesJSON);
    }

    json.put("initialGuess", initialGuess.getDoubleValue());
    return json;
  }

  public void fromJSON(JSONObject json) {
    if (json.has("distributionBamName")) {
      DistributionType distributionType =
          DistributionType.getDistribFromBamName(json.getString("distributionBamName"));
      if (distributionType != null) {
        field.setDistributionType(distributionType);
      }
    }

    if (json.has("distributionParameters")) {
      JSONArray distParametersJSON = json.getJSONArray("distributionParameters");
      int nPars = distParametersJSON.length();
      Double[] distParameterValues = new Double[nPars];
      for (int k = 0; k < nPars; k++) {
        double d = distParametersJSON.optDouble(k);
        distParameterValues[k] = Double.isNaN(d) ? null : d;
      }
      field.setParameters(distParameterValues);
    }

    if (json.has("initialGuess")) {
      Double initialGuessValue = json.optDouble("initialGuess");
      if (initialGuessValue != null) {
        initialGuess.setValue(initialGuessValue);
      }
    }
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
}

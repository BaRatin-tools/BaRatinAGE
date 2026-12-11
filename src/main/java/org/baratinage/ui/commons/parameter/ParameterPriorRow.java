package org.baratinage.ui.commons.parameter;

import java.util.ArrayList;
import java.util.List;
import javax.swing.JLabel;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ChangeListener;
import org.baratinage.jbam.Distribution;
import org.baratinage.jbam.Parameter;
import org.baratinage.ui.commons.DistributionField;
import org.baratinage.ui.component.EquationLabel;
import org.baratinage.ui.component.SimpleNumberField;
import org.json.JSONObject;

/**
 * Swing view of a single parameter prior row.
 *
 * <p>The values themselves live in a {@link ParameterPriorValues} instance shared with the model.
 * Widgets only mirror that object and push user edits back into it.
 */
public class ParameterPriorRow {

  public final JLabel icon = new JLabel();
  public final EquationLabel symbolAndUnit =
      new EquationLabel(); // FIXME: I should split symbol and unit
  public final JLabel label = new JLabel();
  public final DistributionField field = new DistributionField();
  public final SimpleNumberField initialGuess = new SimpleNumberField();

  private ParameterPriorValues values;
  private boolean autoInitialGuess = false;
  private boolean isEnabled = false;
  private boolean valueSyncEnabled = true;

  public ParameterPriorRow() {
    this(new ParameterPriorValues());
  }

  protected ParameterPriorRow(ParameterPriorValues values) {
    this.values = values == null ? new ParameterPriorValues() : values;

    // Note: applyValuesToWidgets() is intentionally not called here; subclasses
    // may not have initialised their own widgets yet.
    field.addChangeListener(l -> {
      if (valueSyncEnabled) {
        pullValuesFromWidgets();
        updateInitialGuessField();
      }
      fireChangeListeners();
    });
    initialGuess.addChangeListener(l -> {
      if (valueSyncEnabled) {
        this.values.setInitialGuess(initialGuess.getDoubleValue());
      }
      fireChangeListeners();
    });
  }

  /**
   * Suspends the widget-to-values synchronisation, e.g. while the row is being configured before
   * its model values are bound.
   */
  protected void setValueSyncEnabled(boolean enabled) {
    valueSyncEnabled = enabled;
  }

  public ParameterPriorValues getValues() {
    return values;
  }

  public void setValues(ParameterPriorValues values) {
    this.values = values == null ? new ParameterPriorValues() : values;
    applyValuesToWidgets();
  }

  protected void applyValuesToWidgets() {
    field.setDistributionType(values.getDistributionType(), true);
    if (values.getDistributionParameters() != null) {
      field.setParameters(values.getDistributionParameters());
    }
    initialGuess.setValue(values.getInitialGuess());
  }

  protected void pullValuesFromWidgets() {
    values.setDistributionType(field.getDistributionType());
    values.setDistributionParameters(field.getParameters());
    values.setInitialGuess(initialGuess.getDoubleValue());
  }

  public void copyFrom(ParameterPriorRow other) {
    field.setDistributionType(other.field.getDistributionType());
    Double[] parameters = other.field.getParameters();
    if (parameters != null) {
      field.setParameters(parameters);
    }
    initialGuess.setValue(other.initialGuess.getDoubleValue());
    pullValuesFromWidgets();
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
    if (valueSyncEnabled) {
      values.setInitialGuess(initialGuess.getDoubleValue());
    }
  }

  public Parameter toParameter(String name) {
    return values.toParameter(name);
  }

  public JSONObject toJSON() {
    return values.toJSON();
  }

  public void fromJSON(JSONObject json) {
    values.fromJSON(json);
    applyValuesToWidgets();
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

package org.baratinage.ui.commons.parameter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;
import org.baratinage.jbam.AbstractParameter;
import org.baratinage.jbam.DistributionType;
import org.baratinage.jbam.Parameter;
import org.baratinage.jbam.VariableParameter;
import org.baratinage.utils.ConsoleLogger;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Non-visual state of a parameter prior.
 *
 * <p>Holds the values of the constant row and of the variable (period-dependent) rows, together
 * with the mode/period/enable/lock flags. It has no Swing dependency so it can be exercised in unit
 * tests. The Swing view ({@code ParameterPriorDist} and {@code ParameterPriorRow}) binds its
 * widgets to the {@link ParameterPriorValues} instances held here.
 */
public class ParameterPriorState {

  private final Supplier<ParameterPriorValues> valueFactory;
  private final ParameterPriorValues constant;
  private final List<ParameterPriorValues> variableRows = new ArrayList<>();

  private boolean isVariable = false;
  private boolean isEnabled = true;
  private boolean isLocked = false;
  private boolean canBeVariable = false;
  private boolean autoInitialValue = true;

  private String currentPeriodSetId = null;
  private int numberOfPeriods = 0;
  private List<String> periodSetIds = List.of();

  public ParameterPriorState() {
    this(ParameterPriorValues::new);
  }

  public ParameterPriorState(Supplier<ParameterPriorValues> valueFactory) {
    this.valueFactory = valueFactory;
    this.constant = valueFactory.get();
  }

  // ************************************************************************
  // values

  public ParameterPriorValues getConstant() {
    return constant;
  }

  public List<ParameterPriorValues> getVariableRows() {
    return Collections.unmodifiableList(variableRows);
  }

  public ParameterPriorValues getVariableRow(int index) {
    return variableRows.get(index);
  }

  public int getNumberOfVariableRows() {
    return variableRows.size();
  }

  /** Adds empty variable rows until there are at least {@code n}. */
  public void ensureVariableRows(int n) {
    while (variableRows.size() < n) {
      variableRows.add(valueFactory.get());
    }
  }

  public void setConstantFromGaussian(Double mean, Double std) {
    constant.setDistributionType(DistributionType.GAUSSIAN);
    constant.setDistributionParameters(new Double[] {mean, std});
    constant.setInitialGuess(mean);
  }

  public void setVariableFromGaussian(int n, Double[] meanValues, Double[] stdValues) {
    ensureVariableRows(n);
    for (int k = 0; k < n; k++) {
      ParameterPriorValues values = variableRows.get(k);
      values.setDistributionType(DistributionType.GAUSSIAN);
      values.setDistributionParameters(
          new Double[] {
            meanValues[k], stdValues[k],
          });
      values.setInitialGuess(meanValues[k]);
    }
  }

  // ************************************************************************
  // state

  public boolean isVariable() {
    return isVariable;
  }

  public void setVariable(boolean variable) {
    this.isVariable = variable;
  }

  public boolean isEnabled() {
    return isEnabled;
  }

  public void setEnabled(boolean enabled) {
    this.isEnabled = enabled;
  }

  public boolean isLocked() {
    return isLocked;
  }

  public void setLock(boolean locked) {
    this.isLocked = locked;
  }

  public boolean canBeVariable() {
    return canBeVariable;
  }

  public void setCanBeVariable(boolean canBeVariable) {
    this.canBeVariable = canBeVariable;
  }

  public boolean isAutoInitialValue() {
    return autoInitialValue;
  }

  public void setAutoInitialValue(boolean autoInitialValue) {
    this.autoInitialValue = autoInitialValue;
  }

  // ************************************************************************
  // periods

  public String getCurrentPeriodSetId() {
    return currentPeriodSetId;
  }

  public void setCurrentPeriodSetId(String currentPeriodSetId) {
    this.currentPeriodSetId = currentPeriodSetId;
  }

  public int getNumberOfPeriods() {
    return numberOfPeriods;
  }

  public void setNumberOfPeriods(int numberOfPeriods) {
    this.numberOfPeriods = numberOfPeriods;
  }

  public List<String> getPeriodSetIds() {
    return periodSetIds;
  }

  public void setPeriodSetIds(List<String> periodSetIds) {
    this.periodSetIds = periodSetIds == null ? List.of() : List.copyOf(periodSetIds);
  }

  public boolean hasPeriodSetId(String id) {
    return id != null && periodSetIds.contains(id);
  }

  // ************************************************************************
  // resulting parameter

  public AbstractParameter getParameter(String bamName) {
    if (!isVariable) {
      return constant.toParameter(bamName);
    }
    if (currentPeriodSetId == null || numberOfPeriods < 1) {
      return null;
    }
    if (variableRows.size() < numberOfPeriods) {
      return null;
    }
    if (!periodSetIds.contains(currentPeriodSetId)) {
      ConsoleLogger.error(
          "Cannot build variable parameter '%s': period set not found in the period set source"
              .formatted(bamName));
      return null;
    }

    List<Parameter> subParameters = new ArrayList<>();
    for (int k = 0; k < numberOfPeriods; k++) {
      Parameter subParameter = variableRows.get(k).toParameter("");
      if (subParameter == null) {
        return null;
      }
      subParameters.add(subParameter);
    }

    Double initialGuess = variableRows.get(0).getInitialGuess();
    if (initialGuess == null) {
      return null;
    }
    return new VariableParameter(bamName, initialGuess, currentPeriodSetId, subParameters);
  }

  // ************************************************************************
  // save / load

  public JSONObject toJSON() {
    JSONObject json = constant.toJSON();

    json.put("isLocked", isLocked);
    json.put("autoInitialValue", autoInitialValue);
    json.put("isVariable", isVariable);

    if (!isVariable || currentPeriodSetId == null) {
      return json;
    }

    json.put("periodSetId", currentPeriodSetId);

    JSONArray rowsJSON = new JSONArray();
    for (int k = 0; k < numberOfPeriods && k < variableRows.size(); k++) {
      rowsJSON.put(k, variableRows.get(k).toJSON());
    }
    json.put("variableSubParameters", rowsJSON);

    return json;
  }

  public void fromJSON(String bamName, JSONObject json) {
    constant.fromJSON(json);
    setLock(json.optBoolean("isLocked", false));
    setAutoInitialValue(json.optBoolean("autoInitialValue", false));

    if (!json.optBoolean("isVariable", false) || !canBeVariable) {
      setVariable(false);
      return;
    }

    String periodSetId = json.optString("periodSetId", null);
    if (periodSetId == null) {
      ConsoleLogger.warn(
          "Cannot restore variable parameter '%s': missing period set id".formatted(bamName));
      setVariable(false);
      return;
    }

    if (!hasPeriodSetId(periodSetId)) {
      ConsoleLogger.warn(
          "Cannot restore variable parameter '%s': unknown period set id '%s'"
              .formatted(bamName, periodSetId));
      setVariable(false);
      return;
    }

    JSONArray rowsJSON = json.optJSONArray("variableSubParameters");
    if (rowsJSON != null) {
      int nRows = rowsJSON.length();
      ensureVariableRows(nRows);
      for (int k = 0; k < nRows; k++) {
        JSONObject rowJSON = rowsJSON.optJSONObject(k);
        if (rowJSON != null) {
          variableRows.get(k).fromJSON(rowJSON);
        }
      }
    }

    setCurrentPeriodSetId(periodSetId);
    setVariable(true);
  }
}

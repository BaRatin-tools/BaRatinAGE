package org.baratinage.ui.commons.parameter;

import org.baratinage.jbam.Distribution;
import org.baratinage.jbam.DistributionType;
import org.baratinage.jbam.Parameter;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Non-visual values of a single parameter prior row.
 *
 * <p>This is the source of truth shared by the Swing row and the {@link ParameterPriorState}.
 * Keeping the values here (instead of inside the widgets) makes the parameterisation testable
 * without a UI.
 */
public class ParameterPriorValues {

  private DistributionType distributionType;
  private Double[] distributionParameters;
  private Double initialGuess;

  public ParameterPriorValues() {}

  public ParameterPriorValues(
      DistributionType distributionType, Double[] distributionParameters, Double initialGuess) {
    this.distributionType = distributionType;
    this.distributionParameters =
        distributionParameters == null ? null : distributionParameters.clone();
    this.initialGuess = normalize(initialGuess);
  }

  protected static Double normalize(Double value) {
    return value == null || value.isNaN() ? null : value;
  }

  public DistributionType getDistributionType() {
    return distributionType;
  }

  public void setDistributionType(DistributionType distributionType) {
    this.distributionType = distributionType;
  }

  public Double[] getDistributionParameters() {
    return distributionParameters == null ? null : distributionParameters.clone();
  }

  public void setDistributionParameters(Double[] distributionParameters) {
    this.distributionParameters =
        distributionParameters == null ? null : distributionParameters.clone();
  }

  public Double getInitialGuess() {
    return initialGuess;
  }

  public void setInitialGuess(Double initialGuess) {
    this.initialGuess = normalize(initialGuess);
  }

  /** Whether any value has been set yet. Used to decide if a new period row must be seeded. */
  public boolean isDefined() {
    return distributionType != null || distributionParameters != null || initialGuess != null;
  }

  public Distribution getDistribution() {
    if (distributionType == null) {
      return null;
    }
    int n = distributionType.parameterNames.length;
    if (distributionParameters == null || distributionParameters.length != n) {
      return null;
    }
    double[] values = new double[n];
    for (int k = 0; k < n; k++) {
      if (distributionParameters[k] == null) {
        return null;
      }
      values[k] = distributionParameters[k];
    }
    return new Distribution(distributionType, values);
  }

  public Double getMedian() {
    Distribution distribution = getDistribution();
    return distribution == null ? null : distribution.getMedian();
  }

  public Parameter toParameter(String name) {
    Distribution distribution = getDistribution();
    if (distribution == null || initialGuess == null) {
      return null;
    }
    return new Parameter(name, initialGuess, distribution);
  }

  public void copyFrom(ParameterPriorValues other) {
    setDistributionType(other.getDistributionType());
    setDistributionParameters(other.getDistributionParameters());
    setInitialGuess(other.getInitialGuess());
  }

  public JSONObject toJSON() {
    JSONObject json = new JSONObject();

    if (distributionType != null) {
      json.put("distributionBamName", distributionType.bamName);

      JSONArray parameterValuesJSON = new JSONArray();
      int nPars = distributionParameters == null ? 0 : distributionParameters.length;
      for (int k = 0; k < nPars; k++) {
        parameterValuesJSON.put(k, distributionParameters[k]);
      }
      json.put("distributionParameters", parameterValuesJSON);
    }

    json.put("initialGuess", initialGuess);
    return json;
  }

  public void fromJSON(JSONObject json) {
    if (json.has("distributionBamName")) {
      DistributionType type =
          DistributionType.getDistribFromBamName(json.getString("distributionBamName"));
      if (type != null) {
        setDistributionType(type);
      }
    }

    if (json.has("distributionParameters")) {
      JSONArray distanceParametersJSON = json.getJSONArray("distributionParameters");
      int nPars = distanceParametersJSON.length();
      Double[] values = new Double[nPars];
      for (int k = 0; k < nPars; k++) {
        double d = distanceParametersJSON.optDouble(k);
        values[k] = Double.isNaN(d) ? null : d;
      }
      setDistributionParameters(values);
    }

    if (json.has("initialGuess")) {
      setInitialGuess(json.optDouble("initialGuess"));
    }
  }
}

package org.baratinage.ui.commons.parameter;

import org.baratinage.jbam.Distribution;
import org.baratinage.jbam.DistributionType;
import org.baratinage.jbam.Parameter;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Values of a row expressed as a mean and an uncertainty (twice the standard deviation).
 *
 * <p>This is the non-visual counterpart of the "mean/uncertainty" parameterisation used by the
 * physical hydraulic control panels.
 */
public class MeanUncertaintyValues extends ParameterPriorValues {

  private Double mean;
  private Double uncertainty;

  public MeanUncertaintyValues() {}

  public MeanUncertaintyValues(Double mean, Double uncertainty) {
    this.mean = normalize(mean);
    this.uncertainty = normalize(uncertainty);
  }

  public Double getMean() {
    return mean;
  }

  public void setMean(Double mean) {
    this.mean = normalize(mean);
  }

  public Double getUncertainty() {
    return uncertainty;
  }

  public void setUncertainty(Double uncertainty) {
    this.uncertainty = normalize(uncertainty);
  }

  public Double getStd() {
    return uncertainty == null ? null : uncertainty / 2.0;
  }

  @Override
  public boolean isDefined() {
    return mean != null || uncertainty != null;
  }

  @Override
  public Distribution getDistribution() {
    Double std = getStd();
    if (mean == null || std == null) {
      return null;
    }
    return new Distribution(DistributionType.GAUSSIAN, mean, std);
  }

  @Override
  public Double getMedian() {
    return mean;
  }

  @Override
  public Double getInitialGuess() {
    return mean;
  }

  @Override
  public void setInitialGuess(Double initialGuess) {
    setMean(initialGuess);
  }

  @Override
  public Parameter toParameter(String name) {
    Distribution distribution = getDistribution();
    if (distribution == null) {
      return null;
    }
    return new Parameter(name, mean, distribution);
  }

  @Override
  public void copyFrom(ParameterPriorValues other) {
    if (other instanceof MeanUncertaintyValues otherValues) {
      this.mean = otherValues.mean;
      this.uncertainty = otherValues.uncertainty;
    } else {
      super.copyFrom(other);
    }
  }

  @Override
  public JSONObject toJSON() {
    JSONObject json = new JSONObject();
    json.put("mean", mean);
    json.put("uncertainty", uncertainty);
    return json;
  }

  @Override
  public void fromJSON(JSONObject json) {
    if (json.has("mean") || json.has("uncertainty")) {
      if (json.has("mean")) {
        setMean(json.optDouble("mean"));
      }
      if (json.has("uncertainty")) {
        setUncertainty(json.optDouble("uncertainty"));
      }
      return;
    }
    // backwards compatibility: older files stored the equivalent Gaussian parameters
    if (json.has("distributionParameters")) {
      JSONArray parameters = json.optJSONArray("distributionParameters");
      if (parameters != null && parameters.length() == 2) {
        setMean(parameters.optDouble(0));
        Double std = parameters.optDouble(1);
        setUncertainty(std == null ? null : 2 * std);
      }
    }
  }
}

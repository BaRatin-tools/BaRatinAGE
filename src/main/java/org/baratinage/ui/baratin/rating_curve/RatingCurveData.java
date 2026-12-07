package org.baratinage.ui.baratin.rating_curve;

import java.util.ArrayList;
import java.util.List;
import org.baratinage.jbam.CalibrationConfig;
import org.baratinage.jbam.CalibrationResult;
import org.baratinage.jbam.PredictionResult;
import org.baratinage.utils.ConsoleLogger;

public class RatingCurveData {

  public final RatingCurveParameters rcParameters;

  public final double[] stage;
  public final double[] discharge;
  public final List<double[]> parametricUncertainty; // min, max
  public final List<double[]> totalUncertainty; // min, max
  public final List<double[]> stageTransitions; // central, min, max
  public final List<double[]> gaugings; // h, Q, Qmin, Qmax, (time)

  public RatingCurveData(
      boolean prior,
      CalibrationResult calResults,
      PredictionResult[] predResults,
      double[] dateTime) {

    rcParameters = new RatingCurveParameters(calResults);

    stageTransitions = rcParameters.getStageTransitions(prior);

    stage = getStage(predResults);
    discharge = getDischarge(predResults);
    parametricUncertainty = getParametricUncertainty(predResults);

    totalUncertainty = getTotalUncertainty(predResults);
    gaugings = buildGaugings(calResults.calibrationConfig, dateTime);
  }

  private static double[] getStage(PredictionResult[] predResults) {
    if (predResults == null || predResults.length < 1) {
      return null;
    }
    return predResults[0].predictionConfig.inputs[0].dataColumns.get(0);
  }

  private static double[] getDischarge(PredictionResult[] predResults) {
    if (predResults == null || predResults.length < 1) {
      return null;
    }
    return predResults[0].outputResults.get(0).spag().get(0);
  }

  private static List<double[]> getParametricUncertainty(PredictionResult[] predResults) {
    if (predResults == null || predResults.length < 2) {
      return null;
    }
    return predResults[1].outputResults.get(0).get95UncertaintyInterval();
  }

  private static List<double[]> getTotalUncertainty(PredictionResult[] predResults) {
    if (predResults == null || predResults.length < 3) {
      return null;
    }
    return predResults[2].outputResults.get(0).get95UncertaintyInterval();
  }

  private static List<double[]> buildGaugings(CalibrationConfig calConfig, double[] dateTime) {
    // FIXME: add proper handling of detection of prior run with no gaugings?
    // FIXME: should handle missing values (instead of this generic try approach)
    List<double[]> gaugings = new ArrayList<>(); // h, q, qmin, qmax, (time)
    try {
      double[] stage = calConfig.calibrationData.inputs[0].values;
      double[] discharge = calConfig.calibrationData.outputs[0].values;
      double[] dischargeStd = calConfig.calibrationData.outputs[0].nonSysStd;
      int n = stage.length;
      double[] dischargeMin = new double[n];
      double[] dischargeMax = new double[n];

      for (int k = 0; k < n; k++) {
        double dischargeU = dischargeStd[k] * 2;
        dischargeMin[k] = discharge[k] - dischargeU;
        dischargeMax[k] = discharge[k] + dischargeU;
      }

      gaugings.add(stage);
      gaugings.add(discharge);
      gaugings.add(dischargeMin);
      gaugings.add(dischargeMax);
      if (dateTime != null && dateTime.length == n) {
        gaugings.add(dateTime);
      }

      return gaugings;
    } catch (Exception e) {
      ConsoleLogger.warn(e);
    }
    return gaugings.size() == 0 ? null : gaugings;
  }
}

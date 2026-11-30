package org.baratinage.jbam.utils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.baratinage.jbam.AbstractParameter;
import org.baratinage.jbam.CalibrationConfig;
import org.baratinage.jbam.CalibrationData;
import org.baratinage.jbam.CalibrationResult;
import org.baratinage.jbam.Model;
import org.baratinage.jbam.Parameter;
import org.baratinage.jbam.ResultColumn;
import org.baratinage.jbam.UncertainData;
import org.baratinage.jbam.VariableParameter;
import org.baratinage.utils.ConsoleLogger;

public class PeriodLayout {

  public final int[] nPeriods;
  public final int nCombinations;
  public final List<List<Integer>> combinations;
  public final AbstractParameter[] parameters;

  // used to get the proper period index from a parameter name
  private final Map<String, Integer> periodSetIndexByName = new HashMap<>();
  // used to get the proper period set index from its original id (unreliable id)
  private final Map<String, Integer> periodSetIndexById = new LinkedHashMap<>();

  public PeriodLayout(AbstractParameter[] parameters) {
    this.parameters = parameters;
    Map<String, Integer> nPeriodsBySet = new LinkedHashMap<>();

    for (AbstractParameter ap : parameters) {
      if (ap instanceof VariableParameter vp) {
        int n = vp.subParameters.size();

        Integer expected = nPeriodsBySet.putIfAbsent(vp.periodSetId, n);
        if (expected == null) {
          periodSetIndexById.put(vp.periodSetId, nPeriodsBySet.size() - 1);
        }
        periodSetIndexByName.putIfAbsent(vp.name, periodSetIndexById.get(vp.periodSetId));

        if (expected != null && expected != n) {
          throw new IllegalArgumentException(
              "Period set '%s' expects %d periods, got %d".formatted(vp.periodSetId, expected, n));
        }
      }
    }
    nPeriods = nPeriodsBySet.values().stream().mapToInt(Integer::intValue).toArray();
    combinations = buildCombinations(nPeriods);
    nCombinations = combinations.size();
  }

  private static List<List<Integer>> buildCombinations(int[] periods) {
    if (periods.length == 0) return List.of();
    int nC = 1;
    for (int p : periods) {
      nC = Math.multiplyExact(nC, p);
    }
    List<List<Integer>> result = new ArrayList<>(nC);
    int m = periods.length;
    int[] counter = new int[m];
    for (int c = 0; c < nC; c++) {
      Integer[] values = new Integer[m];
      for (int i = 0; i < m; i++) {
        values[i] = counter[i] + 1;
      }
      result.add(List.of(values));
      for (int i = m - 1; i >= 0; i--) {
        if (++counter[i] < periods[i]) {
          break;
        }
        counter[i] = 0;
      }
    }
    return List.copyOf(result);
  }

  public int getPeriodSetIndex(VariableParameter parameter) {
    Integer k = periodSetIndexByName.get(parameter.name);
    if (k == null) {
      throw new IllegalArgumentException(
          "'parameter' must have name that match at least one of the registered parameters");
    }
    return k;
  }

  // ****************************************************************
  // calibration data: prepend fake rows, one per combination, with outputs set to NaN.
  public CalibrationConfig buildVarParCalibrationConfig(CalibrationConfig calibConfig) {
    CalibrationData calibData = calibConfig.calibrationData;

    // number of period sets = length of a combination
    int nPeriodSets = combinations.isEmpty() ? 0 : combinations.get(0).size();
    if (nPeriodSets == 0) {
      return calibConfig; // no variable parameters, nothing to prepend
    }

    List<double[]> existingColumns = calibData.periodIndexColumns;
    if (!existingColumns.isEmpty() && existingColumns.size() != nPeriodSets) {
      throw new IllegalArgumentException(
          "Expected %d period index columns (one per period set), got %d."
              .formatted(nPeriodSets, existingColumns.size()));
    }

    int nObs = calibData.inputs[0].getNumberOfValues();
    int nRows = nCombinations + nObs;

    // one column per period set: fake rows first, then the existing rows
    List<double[]> periodIndexColumns = new ArrayList<>(nPeriodSets);
    for (int k = 0; k < nPeriodSets; k++) {
      double[] column = new double[nRows];
      for (int row = 0; row < nCombinations; row++) {
        column[row] = combinations.get(row).get(k);
      }
      for (int row = 0; row < nObs; row++) {
        column[nCombinations + row] = existingColumns.get(k)[row];
      }
      periodIndexColumns.add(column);
    }

    // fake rows: inputs at 0
    UncertainData[] inputs = new UncertainData[calibData.inputs.length];
    for (int k = 0; k < inputs.length; k++) {
      UncertainData u = calibData.inputs[k];
      inputs[k] =
          new UncertainData(
              u.name,
              prepend(nCombinations, 0, u.values),
              prependOptional(nCombinations, 0, u.nonSysStd),
              prependOptional(nCombinations, 0, u.sysStd),
              prependOptional(nCombinations, 0, u.sysIndices));
    }

    // fake rows: outputs at NaN
    UncertainData[] outputs = new UncertainData[calibData.outputs.length];
    for (int k = 0; k < outputs.length; k++) {
      UncertainData u = calibData.outputs[k];
      outputs[k] =
          new UncertainData(
              u.name,
              prepend(nCombinations, Double.NaN, u.values),
              prependOptional(nCombinations, 0, u.nonSysStd),
              prependOptional(nCombinations, 0, u.sysStd),
              prependOptional(nCombinations, 0, u.sysIndices));
    }

    CalibrationData calibrationData =
        new CalibrationData(
            calibData.name,
            calibData.fileName,
            calibData.dataFileName,
            inputs,
            outputs,
            periodIndexColumns);

    return new CalibrationConfig(
        calibConfig.model,
        calibConfig.modelOutputs,
        calibrationData,
        calibConfig.mcmcConfig,
        calibConfig.mcmcCookingConfig,
        calibConfig.mcmcSummaryConfig,
        calibConfig.calDataResidualConfig);
  }

  private static double[] prepend(int n, double value, double[] tail) {
    double[] out = new double[n + tail.length];
    for (int k = 0; k < n; k++) {
      out[k] = value;
    }
    System.arraycopy(tail, 0, out, n, tail.length);
    return out;
  }

  // empty arrays mean "no such uncertainty", so they must stay empty
  private static double[] prependOptional(int n, double value, double[] tail) {
    return tail.length == 0 ? tail : prepend(n, value, tail);
  }

  private static int[] prependOptional(int n, int value, int[] tail) {
    if (tail.length == 0) {
      return tail;
    }
    int[] out = new int[n + tail.length];
    for (int k = 0; k < n; k++) {
      out[k] = value;
    }
    System.arraycopy(tail, 0, out, n, tail.length);
    return out;
  }

  // ****************************************************************
  // model: sub model should contain only the needed sub parameters

  public List<Model> buildSubModels(Model model) {
    List<Model> subModels = new ArrayList<>();
    for (List<Integer> combination : combinations) {
      subModels.add(buildSubModel(model, combination));
    }
    return subModels;
  }

  public Model buildSubModel(Model model, List<Integer> combo) {
    Parameter[] newParameters = new Parameter[model.parameters.length];
    for (int k = 0; k < model.parameters.length; k++) {
      AbstractParameter ap = model.parameters[k];
      switch (ap) {
        case Parameter p:
          newParameters[k] = p;
          break;
        case VariableParameter vp:
          int index = getPeriodSetIndex(vp);
          newParameters[k] = vp.subParameters.get(combo.get(index) - 1);
          break;
      }
    }
    return new Model(
        model.fileName,
        model.modelId,
        model.nInput,
        model.nOutput,
        newParameters,
        model.xTra,
        model.xTraFileName);
  }

  // ****************************************************************
  // calibration results: rebuild the MCMC columns to match the selected sub parameters
  public CalibrationResult buildSubCalibrationResult(
      CalibrationResult calibResult, Model model, int comboIndex) {
    List<AbstractParameter> parameters = List.of(calibResult.calibrationConfig.model.parameters);

    List<Integer> combo = combinations.get(comboIndex);

    List<ResultColumn> resCol = getSubResultColumns(calibResult.resultColumns, parameters, combo);
    List<ResultColumn> derivedResCol =
        getBaratinDerivedParameters(calibResult.resultColumns, comboIndex);
    resCol.addAll(derivedResCol);

    CalibrationConfig calibConfig =
        new CalibrationConfig(
            model, // update the model
            calibResult.calibrationConfig.modelOutputs,
            calibResult.calibrationConfig.calibrationData,
            calibResult.calibrationConfig.mcmcConfig,
            calibResult.calibrationConfig.mcmcCookingConfig,
            calibResult.calibrationConfig.mcmcSummaryConfig,
            calibResult.calibrationConfig.calDataResidualConfig);

    return new CalibrationResult(
        calibConfig, resCol, calibResult.calibrationDataResiduals, calibResult.DIC);
  }

  private List<ResultColumn> getSubResultColumns(
      List<ResultColumn> columns, List<AbstractParameter> parameters, List<Integer> combo) {
    List<ResultColumn> out = new ArrayList<>();
    for (ResultColumn c : columns) {
      if (c.kind == ResultColumn.KIND.GAMMA) {
        out.add(c);
        continue;
      }
      if (c.kind == ResultColumn.KIND.LOGPOST) {
        out.add(c);
        continue;
      }
      if (c.kind != ResultColumn.KIND.ESTIMATED) break;

      AbstractParameter parameter = getParameterOwner(parameters, c.header);
      if (parameter == null) {
        // should not happend
        ConsoleLogger.error(
            "Cannot match result column `%s` with any defined parameters".formatted(c.header));
        continue;
      }
      switch (parameter) {
        case Parameter _:
          out.add(c);
          break;
        case VariableParameter vp:
          int index = getPeriodSetIndex(vp);
          int level = combo.get(index);
          if (c.header.equals(vp.name + "_" + level)) {
            out.add(c);
          }
          break;
      }
    }
    return out;
  }

  /** Longest parameter name that is `header` itself or `header == name + "_" + digits`. */
  private static AbstractParameter getParameterOwner(
      List<AbstractParameter> parameters, String header) {
    AbstractParameter best = null;
    for (AbstractParameter p : parameters) {
      boolean match =
          header.equals(p.name)
              || (header.startsWith(p.name + "_")
                  && header.substring(p.name.length() + 1).matches("[1-9]\\d*"));
      if (match && (best == null || p.name.length() > best.name.length())) best = p;
    }
    return best;
  }

  static List<ResultColumn> getBaratinDerivedParameters(
      List<ResultColumn> columns, int comboIndex) {
    if (comboIndex < 0) return Collections.emptyList();
    String suffix = "_" + (comboIndex + 1);
    return columns.stream()
        .filter(c -> c.kind == ResultColumn.KIND.DERIVED)
        .filter(c -> c.header.endsWith(suffix))
        .collect(Collectors.toList());
  }
}

package org.baratinage.jbam;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import org.baratinage.jbam.utils.BamFilesHelpers;
import org.baratinage.utils.Arr;
import org.baratinage.utils.ConsoleLogger;
import org.baratinage.utils.ParameterSymbol;
import org.baratinage.utils.fs.ReadFile;
import org.baratinage.utils.fs.WriteFile;

public class CalibrationResult {

  public final CalibrationConfig calibrationConfig;
  public final List<double[]> mcmcValues;
  private final List<double[]> mcmcSummaryValues;
  public final String[] mcmcHeaders;

  public final List<ResultColumn> resultColumns;

  public final CalibrationDataResiduals calibrationDataResiduals;
  public final int maxpostIndex;
  public final int nSamples;
  public final HashMap<String, Double> DIC;

  public CalibrationResult(
      CalibrationConfig calibConfig,
      List<ResultColumn> resultColumns,
      CalibrationDataResiduals calibrationDataResiduals,
      Map<String, Double> DIC) {
    this.calibrationConfig = calibConfig;
    this.resultColumns = new ArrayList<>(resultColumns);

    ResultColumn logPost = null;
    for (ResultColumn rc : this.resultColumns) {
      if (rc.kind == ResultColumn.KIND.LOGPOST) {
        logPost = rc;
        break;
      }
    }
    if (logPost == null) {
      ConsoleLogger.error("CalibrationResult Error: Cannot find 'LogPost' result column!");
      maxpostIndex = -1;
      nSamples = this.resultColumns.isEmpty() ? 0 : this.resultColumns.get(0).samples.length;
      mcmcValues = new ArrayList<>();
      mcmcHeaders = new String[] {};
      mcmcSummaryValues = null;
      this.calibrationDataResiduals = calibrationDataResiduals;
      this.DIC = new HashMap<>(DIC); // NOT available from config + columns
      return;
    }

    maxpostIndex = logPost.maxpostIndex;
    nSamples = logPost.samples.length;

    // Rebuild the cooked MCMC matrix.
    List<double[]> values = new ArrayList<>();
    List<String> headers = new ArrayList<>();
    for (ResultColumn rc : this.resultColumns) {
      values.add(rc.samples);
      headers.add(rc.header);
    }
    mcmcValues = values;
    mcmcHeaders = headers.toArray(new String[0]);

    // Summary statistics are not rebuilt from result columns (no summary source here).
    // TODO: reinstate summary statistics for sub-results when needed for the UI.
    mcmcSummaryValues = null;
    this.calibrationDataResiduals = calibrationDataResiduals;
    this.DIC = new HashMap<>(DIC);
  }

  public CalibrationResult(String workspace, CalibrationConfig calibConfig, RunOptions runOptions) {
    resultColumns = new ArrayList<>();

    calibrationConfig = calibConfig;

    Path cookedMcmcFilePath =
        Path.of(workspace, calibrationConfig.mcmcCookingConfig.outputFileName);
    Path summaryMcmcFilePath =
        Path.of(workspace, calibrationConfig.mcmcSummaryConfig.summaryFileName);
    Path calDatResidulatFilePath =
        Path.of(workspace, calibrationConfig.calDataResidualConfig.outputFileName);

    mcmcValues = readMcmcValues(cookedMcmcFilePath);
    mcmcHeaders = readMcmcHeaders(cookedMcmcFilePath);

    // FIXME: write this file in toFile?
    DIC =
        calibrationConfig.mcmcSummaryConfig.DICFileName != null
            ? readDICValues(Path.of(workspace, calibrationConfig.mcmcSummaryConfig.DICFileName))
            : new HashMap<>();

    int logPostColIndex = -1;
    for (int k = 0; k < mcmcHeaders.length; k++) {
      if (mcmcHeaders[k].equals("LogPost")) {
        logPostColIndex = k;
        break;
      }
    }
    if (logPostColIndex == -1) {
      ConsoleLogger.error("CalibrationResult Error: Cannot find 'LogPost' column in MCMC results!");
      maxpostIndex = -1;
      calibrationDataResiduals = null;
      mcmcSummaryValues = null;
      nSamples = 0;
      return;
    }

    maxpostIndex = retrieveMaxPostIndex(mcmcValues.get(logPostColIndex));
    nSamples = mcmcValues.get(logPostColIndex).length;

    // FIXME: write this file in toFile?
    mcmcSummaryValues = readMcmcSummaryValues(summaryMcmcFilePath);

    // make header maps for quick lookups
    Map<String, Integer> headerLookup = new HashMap<>();
    Set<String> unmatchedHeaders = new HashSet<>();
    for (int k = 0; k < mcmcHeaders.length; k++) {
      headerLookup.put(mcmcHeaders[k], k);
      unmatchedHeaders.add(mcmcHeaders[k]);
    }

    // retrieve simple parameters and sub parameters of variable parameters
    for (AbstractParameter ap : calibConfig.model.parameters) {
      switch (ap) {
        case Parameter p:
          if (p.distribution.type.equals(DistributionType.FIXED)) {
            resultColumns.add(
                new ResultColumn(
                    ResultColumn.KIND.SYNTHETIC,
                    p.name,
                    Arr.makeArray(nSamples, p.initialGuess),
                    null,
                    maxpostIndex,
                    p,
                    null));
          } else {
            if (headerLookup.containsKey(p.name)) {
              unmatchedHeaders.remove(p.name);
              int index = headerLookup.get(p.name);
              resultColumns.add(
                  new ResultColumn(
                      ResultColumn.KIND.ESTIMATED,
                      p.name,
                      mcmcValues.get(index),
                      mcmcSummaryValues == null ? null : mcmcSummaryValues.get(index),
                      maxpostIndex,
                      p,
                      null));
            } else {
              ConsoleLogger.error(
                  "Parameter '%s' not found in MCMC results. Should not happen.".formatted(p.name));
            }
          }
          break;
        case VariableParameter vp:
          for (Parameter p : vp.subParameters) {
            if (headerLookup.containsKey(p.name)) {
              unmatchedHeaders.remove(p.name);
              int index = headerLookup.get(p.name);
              resultColumns.add(
                  new ResultColumn(
                      ResultColumn.KIND.ESTIMATED,
                      p.name,
                      mcmcValues.get(index),
                      mcmcSummaryValues == null ? null : mcmcSummaryValues.get(index),
                      maxpostIndex,
                      p,
                      vp));
            } else {
              ConsoleLogger.error(
                  "Parameter '%s' not found in MCMC results. Should not happen.".formatted(p.name));
            }
          }
      }
    }

    // retrieve parameters of the structural error models
    for (int outputIndex = 0; outputIndex < calibConfig.modelOutputs.length; outputIndex++) {
      ModelOutput mo = calibConfig.modelOutputs[outputIndex];
      for (Integer gammaIndex = 0;
          gammaIndex < mo.structuralErrorModel.parameters.length;
          gammaIndex++) {
        Parameter p = mo.structuralErrorModel.parameters[gammaIndex];
        String gammaName = mo.name + "_" + p.name;
        ParameterSymbol pSymbol =
            ParameterSymbol.ofIndices("γ", mo.outputIndex + 1, gammaIndex + 1);
        Parameter renamedParamater = p.getRenamedClone(gammaName);
        if (p.distribution.type.equals(DistributionType.FIXED)) {
          ConsoleLogger.error("Structural error parameter do not support FIX distribution!");
          continue; // should not happend
        }
        if (headerLookup.containsKey(gammaName)) {
          unmatchedHeaders.remove(gammaName);
          int index = headerLookup.get(gammaName);
          resultColumns.add(
              new ResultColumn(
                  ResultColumn.KIND.GAMMA,
                  gammaName,
                  mcmcValues.get(index),
                  mcmcSummaryValues == null ? null : mcmcSummaryValues.get(index),
                  maxpostIndex,
                  renamedParamater,
                  null,
                  pSymbol));
        } else {
          String msg =
              "Parameter '%s' not found in MCMC results. Should not happen.".formatted(gammaName);
          ConsoleLogger.error(msg);
        }
      }
    }

    // get LogPost
    unmatchedHeaders.remove("LogPost");
    resultColumns.add(
        new ResultColumn(
            ResultColumn.KIND.LOGPOST,
            "LogPost",
            mcmcValues.get(logPostColIndex),
            null,
            maxpostIndex,
            null,
            null));

    // unmatched columns are derived parameters
    for (String h : mcmcHeaders) {
      if (!unmatchedHeaders.contains(h)) {
        continue;
      }
      int index = headerLookup.get(h);
      resultColumns.add(
          new ResultColumn(
              ResultColumn.KIND.DERIVED,
              h,
              mcmcValues.get(index),
              // compensate lack of LogPost column in summary table
              mcmcSummaryValues == null ? null : mcmcSummaryValues.get(index - 1),
              maxpostIndex,
              null,
              null));
    }

    calibrationDataResiduals =
        readCalibrationDataResiduals(calDatResidulatFilePath, calibrationConfig.calibrationData);
  }

  public ResultColumn getResultColumn(String header) {
    return resultColumns.stream()
        .filter(rc -> rc.header.equals(header) || rc.header.startsWith(header + "_"))
        .findFirst()
        .orElseThrow(() -> {
          return new NoSuchElementException(
              String.format("Result column named \"%s\" not found!", header));
        });
  }

  private String[] readMcmcHeaders(Path filePath) {
    String[] headers = new String[] {};
    try {
      headers =
          ReadFile.getHeaderRow(
              filePath.toString(), BamFilesHelpers.BAM_COLUMN_SEPARATOR, 0, false, true);
    } catch (IOException e) {
      ConsoleLogger.error(
          "CalibrationResult Error: Failed to read MCMC headers from file '"
              + filePath.getFileName()
              + "'");
      return headers;
    }

    return headers;
  }

  private List<double[]> readMcmcValues(Path filePath) {
    List<double[]> mcmc = new ArrayList<>();
    try {
      mcmc =
          ReadFile.readMatrix(
              filePath.toString(),
              BamFilesHelpers.BAM_COLUMN_SEPARATOR,
              1,
              Integer.MAX_VALUE,
              BamFilesHelpers.BAM_IMPOSSIBLE_SIMULATION_CODE,
              false,
              true);
    } catch (IOException e) {
      ConsoleLogger.error(
          "CalibrationResult Error: Failed to read MCMC values from file '"
              + filePath.getFileName()
              + "'");
      return mcmc;
    }
    return mcmc;
  }

  private List<double[]> readMcmcSummaryValues(Path filePath) {
    List<double[]> mcmc = null;
    try {
      List<double[]> allColumns =
          ReadFile.readMatrix(
              filePath.toString(),
              BamFilesHelpers.BAM_COLUMN_SEPARATOR,
              1,
              Integer.MAX_VALUE,
              BamFilesHelpers.BAM_IMPOSSIBLE_SIMULATION_CODE,
              false,
              true);
      mcmc = allColumns.subList(1, allColumns.size());
    } catch (IOException e) {
      ConsoleLogger.error(
          "CalibrationResult Error: Failed to read MCMC summary values from file '"
              + filePath.getFileName()
              + "'");
      return mcmc;
    }
    return mcmc;
  }

  private HashMap<String, Double> readDICValues(Path filePath) {
    HashMap<String, Double> results = new HashMap<>();
    try {
      List<String[]> res =
          ReadFile.readStringMatrix(
              filePath.toString(), BamFilesHelpers.BAM_COLUMN_SEPARATOR, 0, false, true);
      if (res.size() == 2) {
        for (int k = 0; k < res.get(0).length; k++) {
          try {
            results.put(res.get(0)[k], Double.parseDouble(res.get(1)[k]));
          } catch (Exception e) {
            ConsoleLogger.error("Value cannot be parsed to double! Returning '" + Double.NaN + "'");
          }
        }
      } else {
        ConsoleLogger.error(
            "CalibrationResult Error:  DIC results file '"
                + filePath.getFileName()
                + "' has an unexpected number of columns");
      }
    } catch (IOException e) {
      ConsoleLogger.error(
          "CalibrationResult Error: Failed to read DIC results file '"
              + filePath.getFileName()
              + "'");
    }
    return results;
  }

  private int retrieveMaxPostIndex(double[] logPost) {
    double maxLogPost = Double.NEGATIVE_INFINITY;
    int index = -1;
    for (int k = 0; k < logPost.length; k++) {
      if (logPost[k] > maxLogPost) {
        maxLogPost = logPost[k];
        index = k;
      }
    }
    return index;
  }

  private CalibrationDataResiduals readCalibrationDataResiduals(
      Path filePath, CalibrationData calibrationData) {
    CalibrationDataResiduals calDataResiduals = null;

    try {
      List<double[]> residualMatrix =
          ReadFile.readMatrix(
              filePath.toString(),
              BamFilesHelpers.BAM_COLUMN_SEPARATOR,
              1,
              Integer.MAX_VALUE,
              BamFilesHelpers.BAM_IMPOSSIBLE_SIMULATION_CODE,
              false,
              true);

      if (residualMatrix.size() == 0) {
        String[] headerRow =
            ReadFile.getHeaderRow(
                filePath.toString(), BamFilesHelpers.BAM_COLUMN_SEPARATOR, 0, false, true);
        residualMatrix = new ArrayList<>();
        for (int k = 0; k < headerRow.length; k++) {
          residualMatrix.add(new double[0]);
        }
      }

      calDataResiduals = new CalibrationDataResiduals(residualMatrix, calibrationData);
    } catch (IOException e) {
      ConsoleLogger.error(
          "CalibrationResult Error: Failed to read Calibration Data Residuals from file '"
              + filePath.getFileName()
              + "'");
      return calDataResiduals;
    }

    return calDataResiduals;
  }

  private void writeCalibrationDataResiduals(String workspace) {
    if (calibrationDataResiduals == null) return;
    int nInputs = calibrationDataResiduals.inputResiduals.size();
    int nOutputs = calibrationDataResiduals.outputResiduals.size();

    if (nInputs > 0 || nOutputs > 0) {
      List<double[]> residualColumns = new ArrayList<>();
      List<String> residualHeaders = new ArrayList<>();

      // input residuals: obs columns, then true columns
      for (CalibrationDataResiduals.InputDataResiduals in :
          calibrationDataResiduals.inputResiduals) {
        residualColumns.add(in.obsValues());
        residualHeaders.add(in.name() + "_obs");
      }
      for (CalibrationDataResiduals.InputDataResiduals in :
          calibrationDataResiduals.inputResiduals) {
        residualColumns.add(in.trueValues());
        residualHeaders.add(in.name() + "_true");
      }

      // output residuals: obs, unbiased, sim, res, stdres columns (grouped by block)
      for (CalibrationDataResiduals.OutputDataResiduals out :
          calibrationDataResiduals.outputResiduals) {
        residualColumns.add(out.obsValues());
        residualHeaders.add(out.name() + "_obs");
      }
      for (CalibrationDataResiduals.OutputDataResiduals out :
          calibrationDataResiduals.outputResiduals) {
        residualColumns.add(out.unbiasedValues());
        residualHeaders.add(out.name() + "_unbiased");
      }
      for (CalibrationDataResiduals.OutputDataResiduals out :
          calibrationDataResiduals.outputResiduals) {
        residualColumns.add(out.simValues());
        residualHeaders.add(out.name() + "_sim");
      }
      for (CalibrationDataResiduals.OutputDataResiduals out :
          calibrationDataResiduals.outputResiduals) {
        residualColumns.add(out.resValues());
        residualHeaders.add(out.name() + "_res");
      }
      for (CalibrationDataResiduals.OutputDataResiduals out :
          calibrationDataResiduals.outputResiduals) {
        residualColumns.add(out.stdresValues());
        residualHeaders.add(out.name() + "_stdres");
      }

      Path filePath = Path.of(workspace, calibrationConfig.calDataResidualConfig.outputFileName);
      try {
        WriteFile.writeMatrix(
            filePath.toString(),
            residualColumns,
            " ",
            BamFilesHelpers.BAM_IMPOSSIBLE_SIMULATION_CODE,
            residualHeaders.toArray(new String[0]));
      } catch (IOException e) {
        ConsoleLogger.error(e);
      }
    }
  }

  public void toFiles(String workspace) {
    if (mcmcValues != null) {
      Path filePath = Path.of(workspace, calibrationConfig.mcmcCookingConfig.outputFileName);
      try {
        WriteFile.writeMatrix(
            filePath.toString(),
            mcmcValues,
            " ",
            BamFilesHelpers.BAM_IMPOSSIBLE_SIMULATION_CODE,
            mcmcHeaders);
      } catch (IOException e) {
        ConsoleLogger.error(e);
      }
    }
    writeCalibrationDataResiduals(workspace);
  }

  @Override
  public String toString() {
    String str = "Calibration results: \n";
    if (resultColumns != null) {
      str += "- Result Columns: \n";
      for (ResultColumn rc : resultColumns) {
        str += " > " + rc.toString() + "\n";
      }
    }
    str += " - MaxpostIndex: " + maxpostIndex + "\n";
    if (calibrationDataResiduals != null) {
      str += calibrationDataResiduals.toString();
    }
    return str;
  }
}

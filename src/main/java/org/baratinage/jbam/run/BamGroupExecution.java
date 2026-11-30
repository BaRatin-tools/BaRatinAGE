package org.baratinage.jbam.run;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.baratinage.jbam.BaM;
import org.baratinage.jbam.CalibrationConfig;
import org.baratinage.jbam.CalibrationResult;
import org.baratinage.jbam.Model;
import org.baratinage.jbam.PredictionConfig;
import org.baratinage.jbam.PredictionResult;
import org.baratinage.jbam.utils.BamFilesHelpers;
import org.baratinage.jbam.utils.Monitoring;
import org.baratinage.jbam.utils.PeriodLayout;
import org.baratinage.utils.ConsoleLogger;

public class BamGroupExecution {

  public record BamGroupProgress(
      String runId,
      int runIndex, // 0-based
      int runCount,
      String stepId, // raw id, e.g. "MCMC" or "Prediction_pred_maxpost"
      int stepProgress,
      int stepTotal,
      int currentStep, // 1-based
      int totalSteps,
      float runProgress, // 0..1 within this run
      float overallProgress) {} // 0..1 across all runs

  public final String id;
  public final Path workspace;

  private Consumer<String> onLog = _ -> {};
  private Consumer<BamGroupProgress> onProgress = _ -> {};

  private volatile BamExecution currentExecution = null;
  private final AtomicBoolean cancelRequested = new AtomicBoolean(false);

  public BamGroupExecution(String id, Path workspace) {
    // FIXME: should decide if BamExectutionGroup should be a temp object
    this.id = id;
    this.workspace = workspace;
  }

  public static BamGroupExecution buildFromZip(String path) {
    // TODO: implement reciprocal of `zipRun`
    throw new UnsupportedOperationException("BamGroupExecution.buildFromZip: not implemented yet");
  }

  public void zipRun(String path) {
    // TODO: implement a folder aware zipping of all runs.
    throw new UnsupportedOperationException("BamGroupExecution.zipRun: not implemented yet");
  }

  public void setOnLog(Consumer<String> onLog) {
    this.onLog = onLog == null ? _ -> {} : onLog;
  }

  public void setOnProgress(Consumer<BamGroupProgress> onProgress) {
    this.onProgress = onProgress == null ? _ -> {} : onProgress;
  }

  public boolean isCancelled() {
    return cancelRequested.get();
  }

  public void cancel() {
    if (!cancelRequested.compareAndSet(false, true)) {
      return;
    }
    BamExecution current = currentExecution;
    if (current != null) {
      current.cancel();
    }
  }

  private String getRunId(int index) {
    return "run-%d".formatted(index + 1);
  }

  private Path getRunWorkspace(int index) {
    String runId = getRunId(index);
    return Path.of(workspace.toString(), runId);
  }

  private BamExecution buildBamExecution(BaM run, int index) {
    String runId = getRunId(index);
    Path runWorkspace = getRunWorkspace(index);
    return new BamExecution(runId, runWorkspace, run);
  }

  private PeriodLayout periodLayout = null;
  private List<Supplier<BamExecution>> bamExectutionSuppliers = new ArrayList<>();

  public void configure(CalibrationConfig calibrationConfig, PredictionConfig[] predictionConfigs) {
    // nRuns = 2;
    periodLayout = new PeriodLayout(calibrationConfig.model.parameters);

    bamExectutionSuppliers.clear();
    bamExectutionSuppliers.add(() -> {
      if (periodLayout.nCombinations > 0) {
        // prepend fake calibration data rows
        CalibrationConfig modifiedCalibrationConfig =
            periodLayout.buildVarParCalibrationConfig(calibrationConfig);
        return buildBamExecution(BaM.buildBamForCalibration(modifiedCalibrationConfig), 0);
      }
      return buildBamExecution(BaM.buildBamForCalibration(calibrationConfig), 0);
    });
    if (periodLayout.nCombinations == 0) {
      bamExectutionSuppliers.add(() -> {
        String calibRunWorkspace = getRunWorkspace(0).toString();
        File mainConfigFile = Path.of(calibRunWorkspace, BamFilesHelpers.CONFIG_BAM).toFile();
        CalibrationResult calibResults =
            BaM.getCalibrationResult(mainConfigFile.getAbsolutePath(), calibRunWorkspace);
        return buildBamExecution(BaM.buildBamForPredictions(calibResults, predictionConfigs), 1);
      });
    } else {

      // here we assume to be in REPLICATE mode (i.e. we replicate the prediction data for each
      // period combination). Another `configure` method is likely require to handle cases where
      // the period indices are provided by the caller (remain to be checked).

      // model: sub model should contain only the needed sub parameters
      List<Model> subModels = periodLayout.buildSubModels(calibrationConfig.model);

      for (int k = 0; k < periodLayout.nCombinations; k++) {
        // List<Integer> combination = periodLayout.combinations.get(k);
        int kFinal = k;

        bamExectutionSuppliers.add(() -> {
          // calibration results: rebuild the MCMC columns to match the selected sub parameters
          String calibRunWorkspace = getRunWorkspace(0).toString();
          File mainConfigFile = Path.of(calibRunWorkspace, BamFilesHelpers.CONFIG_BAM).toFile();
          CalibrationResult calibResult =
              BaM.getCalibrationResult(mainConfigFile.getAbsolutePath(), calibRunWorkspace);
          CalibrationResult subCalibResult =
              periodLayout.buildSubCalibrationResult(calibResult, subModels.get(kFinal), kFinal);
          return buildBamExecution(
              BaM.buildBamForPredictions(subCalibResult, predictionConfigs), kFinal + 1);
        });
      }
    }
  }

  public CalibrationResult getCalibrationResult() {
    return results.size() >= 1 ? results.get(0).getCalibrationResults() : null;
  }

  public List<PredictionResult[]> getPredictionResults() {
    List<PredictionResult[]> predResults = new ArrayList<>();
    int nPredictionRun = results.size() - 1;
    if (nPredictionRun <= 0) {
      return predResults;
    }
    if (nPredictionRun != periodLayout.nCombinations) {
      return predResults; // should not happend
    }
    if (nPredictionRun == 1) {
      // no variable parameters
      predResults.add(results.get(1).getPredictionResults());
    } else {
      // TODO: proper handling of variable parameters
    }

    return predResults;
  }

  private final List<BaM> results = new ArrayList<>();

  private BamExecution getBamExectution(int index) {
    BamExecution bamExe = null;
    try {
      bamExe = bamExectutionSuppliers.get(index).get();
    } catch (Exception e) {
      ConsoleLogger.error(e);
    }
    return bamExe;
  }

  public List<BaM> run() throws BamRunError, IOException, InterruptedException {
    results.clear();
    int nRuns = bamExectutionSuppliers.size();
    for (int k = 0; k < nRuns; k++) {
      BamExecution bamExe = getBamExectution(k);

      if (bamExe == null) {
        return results; // should not happend
      }
      Monitoring monitoring = bamExe.monitoring;

      currentExecution = bamExe;
      if (cancelRequested.get()) {
        break;
      }

      AtomicBoolean runDone = new AtomicBoolean(false);

      final int kRun = k;
      monitoring.setIsRunDoneSupplier(runDone::get);
      monitoring.addMonitoringConsumer(step -> {
        if (step.totalSteps <= 0) {
          return;
        }
        float stepProgress = step.total > 0 ? (float) step.progress / (float) step.total : 0f;
        float stepSize = 1f / (float) step.totalSteps;
        float runProgress = ((float) (step.currenStep - 1) + stepProgress) * stepSize;
        float overallProgress = (kRun + runProgress) / (float) nRuns;
        onProgress.accept(
            new BamGroupProgress(
                bamExe.id,
                kRun,
                nRuns,
                step.id,
                step.progress,
                step.total,
                step.currenStep,
                step.totalSteps,
                runProgress,
                overallProgress));
      });

      Thread monitorThread =
          new Thread(
              () -> {
                try {
                  monitoring.startMonitoring();
                } catch (InterruptedException e) {
                  Thread.currentThread().interrupt();
                } catch (Exception e) {
                  ConsoleLogger.error(e);
                }
              },
              "bam-monitor-" + bamExe.id);

      monitorThread.setDaemon(true);
      monitorThread.start();

      try {
        BaM res = bamExe.executeSync(log -> onLog.accept(log));
        results.add(res);
      } catch (BamRunError e) {
        if (e.type == BamRunError.BamRunErrorType.CANCELLED) {
          cancelRequested.set(true); // a single run was cancelled, stop the group
          break;
        }
        throw e;
      } catch (InterruptedException e) {
        bamExe.cancel();
        cancelRequested.set(true);
        Thread.currentThread().interrupt();
        throw e;
      } finally {
        currentExecution = null;
        runDone.set(true);
        try {
          monitorThread.join();
        } catch (InterruptedException e) {
          monitorThread.interrupt();
          Thread.currentThread().interrupt();
        }
      }
    }

    if (cancelRequested.get()) {
      onLog.accept("BaM group run cancelled.");
    }
    return results;
  }
}

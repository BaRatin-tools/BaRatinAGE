package org.baratinage.jbam.run;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.baratinage.AppSetup;
import org.baratinage.jbam.BaM;
import org.baratinage.jbam.CalibrationConfig;
import org.baratinage.jbam.CalibrationResult;
import org.baratinage.jbam.Model;
import org.baratinage.jbam.PredictionConfig;
import org.baratinage.jbam.PredictionResult;
import org.baratinage.jbam.PredictionResult.PredictionOutputResult;
import org.baratinage.jbam.utils.BamFilesHelpers;
import org.baratinage.jbam.utils.Monitoring;
import org.baratinage.jbam.utils.PeriodLayout;
import org.baratinage.utils.ConsoleLogger;
import org.baratinage.utils.fs.DirUtils;
import org.baratinage.utils.fs.ReadWriteZip;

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

  public List<CalibrationResult> getCalibrationResults() {
    List<CalibrationResult> calResults = new ArrayList<>();
    for (BaM res : results) {
      CalibrationResult calRes = res.getCalibrationResults();
      calResults.add(calRes);
    }
    return calResults;
  }

  public List<PredictionResult[]> getPredictionResults() {
    List<PredictionResult[]> predResults = new ArrayList<>();
    for (BaM res : results) {
      PredictionResult[] predRes = res.getPredictionResults();
      predResults.add(predRes);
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

  public static BamGroupExecution buildFromZip(String path) {
    Path zipPath = Path.of(path).toAbsolutePath();
    String zipName = zipPath.getFileName().toString();
    String id =
        zipName.endsWith(".zip")
            ? zipName.substring(0, zipName.length() - ".zip".length())
            : zipName;
    Path workspace = Path.of(AppSetup.PATH_BAM_WORKSPACE_DIR, id);

    // start from a clean workspace so no stale run folder is mistaken for an archived one
    if (workspace.toFile().exists()) {
      DirUtils.deleteDir(workspace.toFile());
    }
    if (!ReadWriteZip.unzip(zipPath.toString(), workspace.toString())) {
      ConsoleLogger.error("Failed to unzip BaM group archive '" + zipPath + "'.");
      return null;
    }

    BamGroupExecution group = new BamGroupExecution(id, workspace);

    // run folders are named run-1, run-2, ...; results must be added in run order
    for (int k = 0; ; k++) {
      Path runWorkspace = group.getRunWorkspace(k);
      File mainConfigFile = Path.of(runWorkspace.toString(), BamFilesHelpers.CONFIG_BAM).toFile();
      if (!mainConfigFile.isFile()) {
        break;
      }
      try {
        group.results.add(
            BaM.buildFromWorkspace(mainConfigFile.getAbsolutePath(), runWorkspace.toString()));
      } catch (Exception e) {
        ConsoleLogger.error(e);
        break;
      }
    }

    return group;
  }

  public void zipRun(String path) {
    Path baseDir = workspace.toAbsolutePath().normalize();
    if (!baseDir.toFile().isDirectory()) {
      ConsoleLogger.error("Cannot zip BaM group: workspace '" + baseDir + "' does not exist.");
      return;
    }

    Set<Path> filesToIgnore = getFilesToIgnore();
    Path zipPath = Path.of(path);

    try {
      if (zipPath.toAbsolutePath().getParent() != null) {
        Files.createDirectories(zipPath.toAbsolutePath().getParent());
      }
      try (ZipOutputStream zipOut = new ZipOutputStream(Files.newOutputStream(zipPath));
          Stream<Path> paths = Files.walk(baseDir)) {
        for (Path file : paths.filter(Files::isRegularFile).sorted().toList()) {
          if (filesToIgnore.contains(file.toAbsolutePath().normalize())) {
            ConsoleLogger.log("BaM file '" + file.getFileName() + "' was ignored.");
            continue;
          }
          // ZIP entries must use '/' regardless of platform
          String entryName = baseDir.relativize(file).toString().replace(File.separatorChar, '/');
          zipOut.putNextEntry(new ZipEntry(entryName));
          Files.copy(file, zipOut);
          zipOut.closeEntry();
        }
      }
    } catch (IOException e) {
      ConsoleLogger.error(e);
    }
  }

  private Set<Path> getFilesToIgnore() {
    // filter out uncooked MCMC samples and big multi-sample spag files
    Set<Path> ignored = new HashSet<>();
    for (int k = 0; k < results.size(); k++) {
      BaM bam = results.get(k);
      if (bam == null) {
        continue;
      }
      Path runWorkspace = getRunWorkspace(k).toAbsolutePath().normalize();

      // raw MCMC samples are not needed: results are rebuilt from the cooked MCMC
      if (bam.getCalibrationConfig() != null) {
        ignored.add(
            runWorkspace.resolve(bam.getCalibrationConfig().mcmcConfig.outputFileName).normalize());
      }

      PredictionResult[] predictionResults = bam.getPredictionResults();
      if (predictionResults == null) {
        continue;
      }
      for (PredictionResult p : predictionResults) {
        if (p == null || p.outputResults == null) {
          continue;
        }
        for (int j = 0; j < p.outputResults.size(); j++) {
          PredictionOutputResult r = p.outputResults.get(j);
          // keep the single-sample maxpost spag, ignore the big multi-sample ones
          if (r.spag() != null && r.spag().size() > 1) {
            ignored.add(
                runWorkspace.resolve(p.predictionConfig.outputs[j].spagFileName).normalize());
          }
        }
      }
    }
    return ignored;
  }
}

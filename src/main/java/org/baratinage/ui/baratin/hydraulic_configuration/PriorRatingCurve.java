package org.baratinage.ui.baratin.hydraulic_configuration;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import javax.swing.JLabel;
import org.baratinage.AppSetup;
import org.baratinage.jbam.CalibrationResult;
import org.baratinage.jbam.PredictionConfig;
import org.baratinage.jbam.PredictionInput;
import org.baratinage.jbam.PredictionOutput;
import org.baratinage.jbam.PredictionResult;
import org.baratinage.jbam.PredictionState;
import org.baratinage.jbam.run.BamGroupExecution;
import org.baratinage.jbam.utils.PeriodLayout;
import org.baratinage.translation.T;
import org.baratinage.ui.bam.BamConfig;
import org.baratinage.ui.bam.BamItem;
import org.baratinage.ui.bam.IModelDefinition;
import org.baratinage.ui.bam.IPlotDataProvider;
import org.baratinage.ui.bam.IPredictionMaster;
import org.baratinage.ui.bam.IPriors;
import org.baratinage.ui.bam.PredExp;
import org.baratinage.ui.bam.PredExpSet;
import org.baratinage.ui.bam.run.BamExecutionController;
import org.baratinage.ui.bam.sync.ConfigDiff;
import org.baratinage.ui.bam.sync.ConfigDiffItem;
import org.baratinage.ui.baratin.rating_curve.ConfigSyncNoticeRenderer;
import org.baratinage.ui.baratin.rating_curve.MultiRatingCurveResults;
import org.baratinage.ui.baratin.rating_curve.RatingCurveData;
import org.baratinage.ui.baratin.rating_curve.RatingCurvePlotData;
import org.baratinage.ui.baratin.rating_curve.RatingCurveResults;
import org.baratinage.ui.baratin.rating_curve.RatingCurveStageGrid;
import org.baratinage.ui.component.SimpleSep;
import org.baratinage.ui.container.NoticeBoard;
import org.baratinage.ui.container.NoticePanel;
import org.baratinage.ui.container.SimpleFlowPanel;
import org.baratinage.ui.plot.PlotItem;
import org.baratinage.utils.ConsoleLogger;
import org.json.JSONObject;

public class PriorRatingCurve<HCT extends BamItem & IModelDefinition & IPriors>
    extends SimpleFlowPanel implements IPredictionMaster, IPlotDataProvider {

  private final RatingCurveStageGrid priorRatingCurveStageGrid;
  private final NoticeBoard noticeBoard;

  private final BamExecutionController bamExeController = new BamExecutionController();

  private final SimpleFlowPanel resultsPanel;
  private final MultiRatingCurveResults multiResultsPanel;
  private final RatingCurveResults singleResultsPanel;

  private final HCT hydraulicConfiguration;

  private List<RatingCurveData> ratingCurveData;

  public PriorRatingCurve(HCT hct) {
    super(true);
    setPadding(5);
    setGap(5);

    hydraulicConfiguration = hct;
    priorRatingCurveStageGrid = new RatingCurveStageGrid();
    priorRatingCurveStageGrid.addChangeListener(e -> {
      checkSync();
    });

    noticeBoard = new NoticeBoard();
    noticeBoard.setOverlayDirectionAsBelow(false);

    resultsPanel = new SimpleFlowPanel();

    singleResultsPanel = new RatingCurveResults(hct.PROJECT, true);

    multiResultsPanel = new MultiRatingCurveResults();

    bamExeController.config.modelDefinition = hydraulicConfiguration;
    bamExeController.config.priors = hydraulicConfiguration;
    bamExeController.config.predictionExperiments = this;
    bamExeController.setOnDone(() -> {
      updateResults();
      checkSync();
    });

    SimpleFlowPanel topPanel = new SimpleFlowPanel();
    topPanel.setGap(5);
    topPanel.addChild(priorRatingCurveStageGrid, true);
    topPanel.addChild(bamExeController.runButton, false);

    addChild(topPanel, false);
    addChild(new SimpleSep(), 0, 5, 0);
    addChild(resultsPanel, true);
    addChild(noticeBoard, false);

    T.updateHierarchy(this, priorRatingCurveStageGrid);
    T.t(bamExeController, bamExeController.runButton, true, "compute_prior_rc");
    checkSync();
  }

  public void checkSync() {
    ConfigDiff report = ConfigDiff.of(bamExeController);
    noticeBoard.clear();
    switch (report.status()) {
      case NOT_COMPUTED, IN_SYNC -> {}
      case INVALID -> {
        noticeBoard.addNotice(
            new JLabel(T.text("cannot_run_invalid_configuration")), NoticePanel.TYPE.ERROR);
      }
      case UNKNOWN -> {
        noticeBoard.addNotice(new JLabel(T.text("sync_status_unknown")), NoticePanel.TYPE.WARNING);
      }
      case OUT_OF_SYNC -> {
        String modelId = hydraulicConfiguration.getModelId();
        for (ConfigDiffItem reason : report.reasons()) {
          NoticePanel.TYPE type =
              reason.affectsCalibration() ? NoticePanel.TYPE.ERROR : NoticePanel.TYPE.WARNING;
          noticeBoard.addNotice(ConfigSyncNoticeRenderer.render(reason, modelId), type);
        }
      }
    }

    T.clear(bamExeController);
    T.t(
        bamExeController,
        bamExeController.runButton,
        true,
        bamExeController.getLastRunResults() == null ? "compute_prior_rc" : "recompute_prior_rc");
    boolean highlight =
        report.status() == ConfigDiff.Status.INVALID
            || report.status() == ConfigDiff.Status.OUT_OF_SYNC;
    bamExeController.runButton.setForeground(highlight ? AppSetup.COLORS.INVALID_FG : null);
  }

  @Override
  public PredExpSet getPredExps() {
    List<PredExp> experiments = new ArrayList<>();
    PredictionConfig[] predConfigs = getPredictionConfigs(null);
    for (PredictionConfig pc : predConfigs) {
      experiments.add(new PredExp(pc));
    }
    return new PredExpSet(experiments);
  }

  @Override
  public PredictionConfig[] getPredictionConfigs(PeriodLayout periodLayout) {
    List<PredictionConfig> predictionConfigs = new ArrayList<>();

    PredictionOutput maxpostOutput = PredictionOutput.buildPredictionOutput("maxpost", "Q", false);
    PredictionOutput uParamOutput = PredictionOutput.buildPredictionOutput("uParam", "Q", false);
    PredictionInput predInput = priorRatingCurveStageGrid.getPredictionInput();
    if (predInput == null) {
      ConsoleLogger.warn("No valid rating curve stage grid.");
      return null;
    }

    predictionConfigs.add(
        PredictionConfig.buildPriorPrediction(
            "maxpost",
            new PredictionInput[] {predInput},
            new PredictionOutput[] {maxpostOutput},
            new PredictionState[] {},
            false,
            AppSetup.CONFIG.N_SAMPLES_PRIOR_RUN.get(),
            false));

    predictionConfigs.add(
        PredictionConfig.buildPriorPrediction(
            "u",
            new PredictionInput[] {predInput},
            new PredictionOutput[] {uParamOutput},
            new PredictionState[] {},
            true,
            AppSetup.CONFIG.N_SAMPLES_PRIOR_RUN.get(),
            false));

    return predictionConfigs.toArray(PredictionConfig[]::new);
  }

  public BamConfig saveConfig(boolean writeFiles) {
    BamConfig config = new BamConfig(0);
    config.JSON.put("stageGridConfig", priorRatingCurveStageGrid.toJSON());
    BamGroupExecution bamRunResult = bamExeController.getLastRunResults();
    if (bamRunResult != null) {
      config.JSON.put("bamRunId", bamRunResult.id);
      String zipName = bamRunResult.id + ".zip";
      Path zipPath = Path.of(AppSetup.PATH_APP_TEMP_DIR, zipName);
      if (writeFiles) {
        bamRunResult.zipRun(zipPath.toString());
      }
      config.FILE_PATHS.add(zipPath.toString());
    }
    if (bamExeController.getLastRunSnapshot() != null) {
      config.JSON.put("configSnapshot", bamExeController.getLastRunSnapshot().toJson());
    }
    config.JSON.put("plotEditor", singleResultsPanel.ratingCurvePlot.plotEditor.toJSON());

    return config;
  }

  public void loadConfig(JSONObject json) {
    if (json.has("stageGridConfig")) {
      JSONObject stageGridJson = json.getJSONObject("stageGridConfig");
      priorRatingCurveStageGrid.fromJSON(stageGridJson);
    } else {
      ConsoleLogger.log("missing 'stageGridConfig'");
    }

    bamExeController.fromJSON(json);
    if (bamExeController.getLastRunResults() != null) {
      updateResults();
    }

    if (json.has("plotEditor")) {
      singleResultsPanel.ratingCurvePlot.plotEditor.fromJSON(json.getJSONObject("plotEditor"));
    }

    checkSync();
  }

  private void updateResults() {
    BamGroupExecution bamRunResult = bamExeController.getLastRunResults();
    if (bamRunResult == null) {
      return;
    }

    List<CalibrationResult> calRes = bamRunResult.getCalibrationResults();
    List<PredictionResult[]> predRes = bamRunResult.getPredictionResults();

    int n = calRes.size();

    ratingCurveData = new ArrayList<>();
    List<RatingCurvePlotData> rcPlotData = new ArrayList<>();
    for (int k = 0; k < n; k++) {
      RatingCurveData d = new RatingCurveData(true, calRes.get(k), predRes.get(k), null);
      ratingCurveData.add(d);
      rcPlotData.add(d.stage == null ? null : new RatingCurvePlotData(d));
    }

    resultsPanel.removeAll();
    if (n == 2) {
      singleResultsPanel.updateResults(rcPlotData.get(1), ratingCurveData.get(1).rcParameters);
      resultsPanel.addChild(singleResultsPanel);
    } else {
      multiResultsPanel.clearResults();
      for (int k = 0; k < n; k++) {
        if (rcPlotData.get(k) == null) {
          continue;
        }
        RatingCurveResults rcResPanel =
            new RatingCurveResults(hydraulicConfiguration.PROJECT, true);
        rcResPanel.updateResults(rcPlotData.get(k), ratingCurveData.get(k).rcParameters);
        multiResultsPanel.addResults("<html>k = <b>%d</b></html>".formatted(k), rcResPanel);
      }
      resultsPanel.addChild(multiResultsPanel);
    }
  }

  public RatingCurvePlotData getRatingCurvePlotData() {
    return null;
  }

  @Override
  public HashMap<String, PlotItem> getPlotItems() {
    return new HashMap<>();
  }
}

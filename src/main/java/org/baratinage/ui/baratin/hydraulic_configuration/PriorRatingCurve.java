package org.baratinage.ui.baratin.hydraulic_configuration;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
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
import org.baratinage.ui.baratin.rating_curve.MultiRatingCurveResults;
import org.baratinage.ui.baratin.rating_curve.RatingCurveData;
import org.baratinage.ui.baratin.rating_curve.RatingCurveParameters;
import org.baratinage.ui.baratin.rating_curve.RatingCurvePlotData;
import org.baratinage.ui.baratin.rating_curve.RatingCurveResults;
import org.baratinage.ui.baratin.rating_curve.RatingCurveStageGrid;
import org.baratinage.ui.component.SimpleSep;
import org.baratinage.ui.container.SimpleFlowPanel;
import org.baratinage.ui.plot.PlotItem;
import org.baratinage.utils.ConsoleLogger;
import org.json.JSONObject;

public class PriorRatingCurve<HCT extends BamItem & IModelDefinition & IPriors>
    extends SimpleFlowPanel implements IPredictionMaster, IPlotDataProvider {

  private final RatingCurveStageGrid priorRatingCurveStageGrid;
  private final SimpleFlowPanel outOufSyncPanel;

  private final BamExecutionController bamExeController = new BamExecutionController();

  private final SimpleFlowPanel resultsPanel;
  private final MultiRatingCurveResults multiResultsPanel;
  private final RatingCurveResults singleResultsPanel;

  private final HCT hydraulicConfiguration;
  private BamGroupExecution bamRunResult;

  public PriorRatingCurve(HCT hct) {
    super(true);
    setPadding(5);
    setGap(5);

    hydraulicConfiguration = hct;
    priorRatingCurveStageGrid = new RatingCurveStageGrid();
    priorRatingCurveStageGrid.addChangeListener(e -> {
      checkSync();
    });

    outOufSyncPanel = new SimpleFlowPanel(true);
    outOufSyncPanel.setPadding(5);

    resultsPanel = new SimpleFlowPanel();

    singleResultsPanel = new RatingCurveResults(hct.PROJECT, true);

    multiResultsPanel = new MultiRatingCurveResults();

    bamExeController.config.modelDefinition = hydraulicConfiguration;
    bamExeController.config.priors = hydraulicConfiguration;
    bamExeController.config.predictionExperiments = this;
    bamExeController.setOnDone((BamGroupExecution res) -> {
      bamRunResult = res;

      List<CalibrationResult> calRes = bamRunResult.getCalibrationResults();
      List<PredictionResult[]> predRes = bamRunResult.getPredictionResults();

      int n = calRes.size();

      List<RatingCurveData> rcData = new ArrayList<>();
      List<RatingCurvePlotData> rcPlotData = new ArrayList<>();
      for (int k = 0; k < n; k++) {
        RatingCurveData d = new RatingCurveData(true, calRes.get(k), predRes.get(k), null);
        rcData.add(d);
        rcPlotData.add(d.stage == null ? null : new RatingCurvePlotData(d));
      }

      resultsPanel.removeAll();
      if (n == 2) {
        singleResultsPanel.updateResults(rcPlotData.get(1), rcData.get(1).rcParameters);
        resultsPanel.addChild(singleResultsPanel);
      } else {
        multiResultsPanel.clearResults();
        for (int k = 0; k < n; k++) {
          if (rcPlotData.get(k) == null) {
            continue;
          }
          RatingCurveResults rcResPanel = new RatingCurveResults(hct.PROJECT, true);
          rcResPanel.updateResults(rcPlotData.get(k), rcData.get(k).rcParameters);
          multiResultsPanel.addResults("<html>k = <b>%d</b></html>".formatted(k), rcResPanel);
        }
        resultsPanel.addChild(multiResultsPanel);
      }
    });

    SimpleFlowPanel topPanel = new SimpleFlowPanel();
    topPanel.setGap(5);
    topPanel.addChild(priorRatingCurveStageGrid, true);
    topPanel.addChild(bamExeController.runButton, false);

    addChild(topPanel, false);
    addChild(new SimpleSep(), 0, 5, 0);
    addChild(outOufSyncPanel, false);
    addChild(resultsPanel, true);

    T.updateHierarchy(this, priorRatingCurveStageGrid);
    T.updateHierarchy(this, outOufSyncPanel);
    T.t(bamExeController, bamExeController.runButton, true, "compute_prior_rc");
  }

  private void updateRunBamButton(boolean rerunNeeded) {
    if (!rerunNeeded) {
      T.t(bamExeController, bamExeController.runButton, true, "compute_prior_rc");
      bamExeController.runButton.setForeground(null);
    } else {
      T.t(
          bamExeController,
          bamExeController.runButton,
          true,
          bamRunResult == null ? "compute_prior_rc" : "recompute_prior_rc");

      bamExeController.runButton.setForeground(AppSetup.COLORS.INVALID_FG);
    }
    updateUI();
  }

  public void checkSync() {
    T.clear(outOufSyncPanel);
    T.clear(bamExeController);
    outOufSyncPanel.removeAll();
    updateRunBamButton(false);
    // FIXME: implement out of sync detection
  }

  private void buildPlot() {
    RatingCurveParameters rcParameters = getRatingCurveParameters();
    RatingCurvePlotData rcPlotData = getRatingCurvePlotData();
    singleResultsPanel.updateResults(rcPlotData, rcParameters);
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
    if (bamRunResult != null) {
      config.JSON.put("bamRunId", bamRunResult.id);
      String zipName = bamRunResult.id + ".zip";
      Path zipPath = Path.of(AppSetup.PATH_APP_TEMP_DIR, zipName);
      if (writeFiles) {
        bamRunResult.zipRun(zipPath.toString());
      }
      config.FILE_PATHS.add(zipPath.toString());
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
    if (json.has("bamRunId")) {
      // FIXME: implement back compatibility
      String bamRunId = json.getString("bamRunId");
      String zipName = bamRunId + ".zip";
      Path zipPath = Path.of(AppSetup.PATH_APP_TEMP_DIR, zipName);
      bamRunResult = BamGroupExecution.buildFromZip(zipPath.toString());

      buildPlot();
    } else {
      ConsoleLogger.log("missing 'bamRunZipFileName'");
    }

    if (json.has("plotEditor")) {
      singleResultsPanel.ratingCurvePlot.plotEditor.fromJSON(json.getJSONObject("plotEditor"));
    }
  }

  private RatingCurveParameters getRatingCurveParameters() {
    CalibrationResult calResults = bamRunResult.getCalibrationResult();
    return new RatingCurveParameters(calResults);
  }

  public RatingCurvePlotData getRatingCurvePlotData() {
    if (bamRunResult == null) {
      return null;
    }

    List<PredictionResult[]> allPredResults = bamRunResult.getPredictionResults();
    if (allPredResults == null || allPredResults.size() != 1) {
      // TODO: proper handling of mutli rating curve results
      return null;
    }
    PredictionResult[] predResults = allPredResults.get(0);

    RatingCurveParameters rcParameters = getRatingCurveParameters();

    List<double[]> stageTransitions = rcParameters.getStageTransitions(true);

    double[] stage = predResults[0].predictionConfig.inputs[0].dataColumns.get(0);
    double[] dischargeMaxpost = predResults[0].outputResults.get(0).spag().get(0);
    List<double[]> dischargeParamU = predResults[1].outputResults.get(0).env().subList(1, 3);

    RatingCurvePlotData rcPlotData =
        new RatingCurvePlotData(
            stage, dischargeMaxpost, dischargeParamU, null, stageTransitions, null);

    return rcPlotData;
  }

  @Override
  public HashMap<String, PlotItem> getPlotItems() {
    RatingCurvePlotData rcPlotData = getRatingCurvePlotData();
    if (rcPlotData == null) {
      return new HashMap<>();
    }
    return rcPlotData.getPlotItems();
  }
}

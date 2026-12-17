package org.baratinage.ui.baratin;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import javax.swing.JLabel;
import org.baratinage.AppSetup;
import org.baratinage.jbam.CalDataResidualConfig;
import org.baratinage.jbam.CalibrationConfig;
import org.baratinage.jbam.CalibrationResult;
import org.baratinage.jbam.McmcConfig;
import org.baratinage.jbam.McmcCookingConfig;
import org.baratinage.jbam.McmcSummaryConfig;
import org.baratinage.jbam.Model;
import org.baratinage.jbam.ModelOutput;
import org.baratinage.jbam.PredictionConfig;
import org.baratinage.jbam.PredictionInput;
import org.baratinage.jbam.PredictionOutput;
import org.baratinage.jbam.PredictionResult;
import org.baratinage.jbam.PredictionState;
import org.baratinage.jbam.StructuralErrorModel;
import org.baratinage.jbam.run.BamGroupExecution;
import org.baratinage.jbam.utils.BamFilesHelpers;
import org.baratinage.jbam.utils.PeriodLayout;
import org.baratinage.translation.T;
import org.baratinage.ui.bam.BamConfig;
import org.baratinage.ui.bam.BamItem;
import org.baratinage.ui.bam.BamItemType;
import org.baratinage.ui.bam.ICalibratedModel;
import org.baratinage.ui.bam.ICalibrationData;
import org.baratinage.ui.bam.IMcmc;
import org.baratinage.ui.bam.IModelDefinition;
import org.baratinage.ui.bam.IPlotDataProvider;
import org.baratinage.ui.bam.IPredictionMaster;
import org.baratinage.ui.bam.IPriors;
import org.baratinage.ui.bam.IStructuralErrorModels;
import org.baratinage.ui.bam.PredExp;
import org.baratinage.ui.bam.PredExpSet;
import org.baratinage.ui.bam.run.BamExecutionController;
import org.baratinage.ui.bam.sync.ConfigDiff;
import org.baratinage.ui.bam.sync.ConfigDiffItem;
import org.baratinage.ui.baratin.rating_curve.ConfigSyncNoticeRenderer;
import org.baratinage.ui.baratin.rating_curve.MultiRatingCurveResults;
import org.baratinage.ui.baratin.rating_curve.RatingCurveData;
import org.baratinage.ui.baratin.rating_curve.RatingCurveParentsConfigPanel;
import org.baratinage.ui.baratin.rating_curve.RatingCurvePlotData;
import org.baratinage.ui.baratin.rating_curve.RatingCurveResults;
import org.baratinage.ui.baratin.rating_curve.RatingCurveStageGrid;
import org.baratinage.ui.commons.ExtraDataset;
import org.baratinage.ui.component.SimpleSep;
import org.baratinage.ui.container.NoticePanel;
import org.baratinage.ui.container.SimpleFlowPanel;
import org.baratinage.ui.plot.PlotItem;
import org.baratinage.utils.ConsoleLogger;
import org.baratinage.utils.perf.TimedActions;
import org.json.JSONObject;

public class RatingCurve extends BamItem
    implements IPredictionMaster, ICalibratedModel, IMcmc, IPlotDataProvider {

  public final RatingCurveParentsConfigPanel parents;

  private final RatingCurveStageGrid ratingCurveStageGrid;
  private final BamExecutionController bamExeController;

  private final SimpleFlowPanel resultsPanel;
  private final MultiRatingCurveResults multiResultsPanel;
  private final RatingCurveResults singleResultsPanel;

  private final SimpleFlowPanel outdatedPanel;

  private ExtraDataset extraData;

  public RatingCurve(String uuid, BaratinProject project) {
    super(BamItemType.RATING_CURVE, uuid, project);

    bamExeController = new BamExecutionController();

    resultsPanel = new SimpleFlowPanel();
    multiResultsPanel = new MultiRatingCurveResults();
    singleResultsPanel = new RatingCurveResults(PROJECT);

    parents = new RatingCurveParentsConfigPanel(this);
    parents.addChangeListener(
        _ -> TimedActions.throttle(ID, AppSetup.CONFIG.THROTTLED_DELAY_MS, this::checkSync));

    ratingCurveStageGrid = new RatingCurveStageGrid();
    ratingCurveStageGrid.addChangeListener(e -> {
      TimedActions.throttle(ID, AppSetup.CONFIG.THROTTLED_DELAY_MS, this::checkSync);
    });

    bamExeController.config.predictionExperiments = (IPredictionMaster) this;
    parents.addChangeListener(_ -> {
      bamExeController.config.modelDefinition = parents.getModelDefinition();
      bamExeController.config.priors = parents.getPriors();
      bamExeController.config.structuralErrorModel = parents.getStructuralErrorModels();
      bamExeController.config.calibrationData = parents.getCalibrationData();
    });

    bamExeController.setOnDone(() -> {
      // FIXME: should find a nice handling for extra data
      // FIXME: broken for sub datasets when using variable parameters
      double[] dateTime = null;
      BamItem gaugingsItem = parents.gaugingsParent.getCurrentBamItem();
      if (gaugingsItem instanceof Gaugings g && g.getGaugingDataset() != null) {
        dateTime = g.getGaugingDataset().getActiveDateTimeAsDouble();
      }
      extraData = dateTime == null ? null : new ExtraDataset(dateTime);
      parents.updateBackup();
      updateResults();
      checkSync();
    });

    outdatedPanel = new SimpleFlowPanel(true);
    outdatedPanel.setPadding(0);
    outdatedPanel.setGap(5);

    SimpleFlowPanel content = new SimpleFlowPanel(true);
    content.setGap(5);
    content.setPadding(5);
    SimpleFlowPanel topPanel = new SimpleFlowPanel();
    topPanel.setGap(5);
    SimpleFlowPanel mainConfigPanel = new SimpleFlowPanel(true);
    mainConfigPanel.setGap(5);
    SimpleFlowPanel mainContentPanel = new SimpleFlowPanel(true);

    mainConfigPanel.addChild(parents, true);
    mainConfigPanel.addChild(new SimpleSep(), false);
    mainConfigPanel.addChild(ratingCurveStageGrid, false);

    topPanel.addChild(mainConfigPanel, true);
    topPanel.addChild(bamExeController.runButton, false);

    mainContentPanel.addChild(outdatedPanel, false);
    mainContentPanel.addChild(resultsPanel, true);

    content.addChild(topPanel, false);
    content.addChild(new SimpleSep(), false);
    content.addChild(mainContentPanel, true);

    setContent(content);

    T.updateHierarchy(this, parents);
    T.updateHierarchy(this, ratingCurveStageGrid);
    T.updateHierarchy(this, bamExeController.runButton);
    T.updateHierarchy(this, resultsPanel);

    T.t(bamExeController, bamExeController.runButton, true, "compute_posterior_rc");

    checkSync();
  }

  @Override
  public McmcConfig getMcmcConfig() {
    return new McmcConfig();
  }

  @Override
  public McmcCookingConfig getMcmcCookingConfig() {
    return new McmcCookingConfig();
  }

  @Override
  public CalibrationConfig getCalibrationConfig() {
    IModelDefinition modelDef = parents.getModelDefinition();
    IPriors priors = parents.getPriors();
    ICalibrationData calData = parents.getCalibrationData();
    IStructuralErrorModels structErrorModels = parents.getStructuralErrorModels();

    if (modelDef == null || priors == null || structErrorModels == null) {
      return null;
    }

    Model model =
        new Model(
            BamFilesHelpers.CONFIG_MODEL,
            modelDef.getModelId(),
            modelDef.getInputNames().length,
            modelDef.getOutputNames().length,
            priors.getParameters(),
            modelDef.getXtra(AppSetup.PATH_BAM_WORKSPACE_DIR),
            BamFilesHelpers.CONFIG_XTRA);

    String[] outputNames = modelDef.getOutputNames();
    ModelOutput[] modelOutputs = new ModelOutput[outputNames.length];
    StructuralErrorModel[] structErrModels = structErrorModels.getStructuralErrorModels();
    for (int k = 0; k < outputNames.length; k++) {
      modelOutputs[k] = new ModelOutput(k, structErrModels[k]);
    }

    return new CalibrationConfig(
        model,
        modelOutputs,
        calData == null ? null : calData.getCalibrationData(),
        getMcmcConfig(),
        getMcmcCookingConfig(),
        new McmcSummaryConfig(),
        new CalDataResidualConfig());
  }

  @Override
  public boolean isCalibrated() {
    return bamExeController.getLastRunResults() != null;
  }

  @Override
  public CalibrationResult getCalibrationResults() {
    // FIXME: obsolete, there are mutliple calibration results...
    if (!isCalibrated()) return null;
    List<CalibrationResult> calibResults =
        bamExeController.getLastRunResults().getCalibrationResults();
    if (calibResults.size() < 1) return null;
    return calibResults.get(0);
  }

  private void checkSync() {
    ConfigDiff report = ConfigDiff.of(bamExeController);
    outdatedPanel.removeAll();
    switch (report.status()) {
      case NOT_COMPUTED, IN_SYNC -> {}
      case INVALID -> {
        outdatedPanel.addChild(
            new NoticePanel(
                new JLabel(T.text("cannot_run_invalid_configuration")), NoticePanel.TYPE.ERROR),
            false);
      }
      case UNKNOWN -> {
        outdatedPanel.addChild(
            new NoticePanel(new JLabel(T.text("sync_status_unknown")), NoticePanel.TYPE.WARNING),
            false);
      }
      case OUT_OF_SYNC -> {
        IModelDefinition modelDef = parents.getModelDefinition();
        String modelId = modelDef == null ? null : modelDef.getModelId();
        for (ConfigDiffItem reason : report.reasons()) {
          NoticePanel.TYPE type =
              reason.affectsCalibration() ? NoticePanel.TYPE.ERROR : NoticePanel.TYPE.WARNING;
          outdatedPanel.addChild(
              new NoticePanel(ConfigSyncNoticeRenderer.render(reason, modelId), type), false);
        }
      }
    }
    // rebuild button
    if (bamExeController.getLastRunResults() != null && report.isOutOfSync()
        || report.isInvalid()) {
      if (report.affectsModelConfiguration()) {
        outdatedPanel.addChild(
            new NoticePanel(
                parents.hydrauConfParent.getRebuildFromBackupPanel(), NoticePanel.TYPE.INFO),
            false);
      }
      if (report.affectsCalibrationData()) {
        outdatedPanel.addChild(
            new NoticePanel(
                parents.gaugingsParent.getRebuildFromBackupPanel(), NoticePanel.TYPE.INFO),
            false);
      }
      if (report.affectStructuralError()) {
        outdatedPanel.addChild(
            new NoticePanel(
                parents.structErrorParent.getRebuildFromBackupPanel(), NoticePanel.TYPE.INFO),
            false);
      }
    }

    // update bam run button
    T.clear(bamExeController);
    T.t(
        bamExeController,
        bamExeController.runButton,
        true,
        bamExeController.getLastRunResults() == null
            ? "compute_posterior_rc"
            : "recompute_posterior_rc");
    boolean highlight =
        report.status() == ConfigDiff.Status.INVALID
            || report.status() == ConfigDiff.Status.OUT_OF_SYNC;
    bamExeController.runButton.setForeground(highlight ? AppSetup.COLORS.INVALID_FG : null);
  }

  @Override
  public BamConfig save(boolean writeFiles) {
    BamConfig config = new BamConfig(0);

    BamConfig gaugingsConfig = parents.gaugingsParent.saveConfig();
    // the file should exist, this line only ensure it is saved
    // along the rest of the project
    config.FILE_PATHS.addAll(gaugingsConfig.FILE_PATHS);
    config.JSON.put("hydrauConfig", parents.hydrauConfParent.saveConfig().JSON);
    config.JSON.put("gaugings", gaugingsConfig.JSON);
    config.JSON.put("structError", parents.structErrorParent.saveConfig().JSON);
    config.JSON.put("periodSets", parents.periodSetFields.toJSON());

    // **********************************************************
    // Stage grid configuration

    JSONObject stageGridConfigJson = ratingCurveStageGrid.toJSON();
    config.JSON.put("stageGridConfig", stageGridConfigJson);

    // **********************************************************
    // BaM run
    // BamGroupExecution bamRunResult = bamExeController.getLastRunResults();

    config.setChild("bamExeController", bamExeController.toJSON());

    if (extraData != null) {
      config.JSON.put("extraDataId", extraData.id);
      if (writeFiles) {
        String extraDataPath = extraData.writeData();
        config.FILE_PATHS.add(extraDataPath);
      }
    }

    // FIXME: implement save/load for multi results
    config.JSON.put("plotEditor", singleResultsPanel.ratingCurvePlot.plotEditor.toJSON());

    config.JSON.put("residualsPlotEditor", singleResultsPanel.rcResiduals.plotEditor.toJSON());

    return config;
  }

  @Override
  public void load(BamConfig config) {
    JSONObject json = config.JSON;

    if (json.has("hydrauConfig")) {
      parents.hydrauConfParent.fromJSON(json.getJSONObject("hydrauConfig"));
    } else {
      ConsoleLogger.log("missing 'hydrauConfig'");
    }

    if (json.has("gaugings")) {
      parents.gaugingsParent.fromJSON(json.getJSONObject("gaugings"));
    } else {
      ConsoleLogger.log("missing 'gaugings'");
    }

    if (json.has("structError")) {
      parents.structErrorParent.fromJSON(json.getJSONObject("structError"));
    } else {
      ConsoleLogger.log("missing 'structError'");
    }

    if (json.has("periodSets")) {
      parents.periodSetFields.fromJSON(json.getJSONObject("periodSets"));
    } else {
      ConsoleLogger.log("missing 'periodSets'");
    }

    if (json.has("stageGridConfig")) {
      JSONObject stageGridConfigJson = json.getJSONObject("stageGridConfig");
      ratingCurveStageGrid.fromJSON(stageGridConfigJson);
    } else {
      ConsoleLogger.log("missing 'stageGridConfig'");
    }

    // **********************************************************
    // rating curve BaM results

    if (json.has("extraDataId")) {
      String extraDataId = json.getString("extraDataId");
      extraData = new ExtraDataset(extraDataId);
    } else {
      ConsoleLogger.log("missing 'extraDataId'");
    }

    if (config.JSON.has("bamExeController")) {
      bamExeController.fromJSON(config.getChild("bamExeController"));
    } else {
      bamExeController.fromJSON(config.JSON);
    }
    updateResults();

    if (json.has("plotEditor")) {
      singleResultsPanel.ratingCurvePlot.plotEditor.fromJSON(json.getJSONObject("plotEditor"));
    }

    if (json.has("residualsPlotEditor")) {
      singleResultsPanel.rcResiduals.plotEditor.fromJSON(json.getJSONObject("residualsPlotEditor"));
    }

    TimedActions.throttle(ID, AppSetup.CONFIG.THROTTLED_DELAY_MS, this::checkSync);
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

    PredictionInput predInput = ratingCurveStageGrid.getPredictionInput();
    if (predInput == null) {
      ConsoleLogger.warn("No valid rating curve stage grid.");
      return null;
    }
    PredictionOutput maxpostOutput = PredictionOutput.buildPredictionOutput("maxpost", "Q", false);
    PredictionOutput uParamOutput = PredictionOutput.buildPredictionOutput("uParam", "Q", false);
    PredictionOutput uTotalOutput = PredictionOutput.buildPredictionOutput("uTotal", "Q", true);

    predictionConfigs.add(
        PredictionConfig.buildPosteriorPrediction(
            "maxpost",
            new PredictionInput[] {predInput},
            new PredictionOutput[] {maxpostOutput},
            new PredictionState[] {},
            false,
            false));
    predictionConfigs.add(
        PredictionConfig.buildPosteriorPrediction(
            "uParam",
            new PredictionInput[] {predInput},
            new PredictionOutput[] {uParamOutput},
            new PredictionState[] {},
            true,
            false));
    predictionConfigs.add(
        PredictionConfig.buildPosteriorPrediction(
            "uTotal",
            new PredictionInput[] {predInput},
            new PredictionOutput[] {uTotalOutput},
            new PredictionState[] {},
            true,
            false));

    return predictionConfigs.toArray(PredictionConfig[]::new);
  }

  private void updateResults() {
    BamGroupExecution bamRunResult = bamExeController.getLastRunResults();
    if (bamRunResult == null) {
      return;
    }

    List<CalibrationResult> calibResults = bamRunResult.getCalibrationResults();
    List<PredictionResult[]> predResults = bamRunResult.getPredictionResults();

    int n = calibResults.size();

    List<RatingCurveData> rcData = new ArrayList<>();
    List<RatingCurvePlotData> rcPlotData = new ArrayList<>();
    for (int k = 0; k < n; k++) {
      RatingCurveData d =
          new RatingCurveData(
              false,
              calibResults.get(k),
              predResults.get(k),
              extraData != null && extraData.data.size() == 1 ? extraData.data.get(0) : null);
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
        RatingCurveResults rcResPanel = new RatingCurveResults(PROJECT);
        rcResPanel.updateResults(rcPlotData.get(k), rcData.get(k).rcParameters);
        multiResultsPanel.addResults("<html>k = <b>%d</b></html>".formatted(k), rcResPanel);
      }
      resultsPanel.addChild(multiResultsPanel);
    }
  }

  public RatingCurvePlotData getRatingCurvePlotData() {
    // FIXME: needed for the RC comparator
    return null;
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

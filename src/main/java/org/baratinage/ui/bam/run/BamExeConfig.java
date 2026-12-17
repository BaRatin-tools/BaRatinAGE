package org.baratinage.ui.bam.run;

import org.baratinage.jbam.AbstractParameter;
import org.baratinage.jbam.BaM;
import org.baratinage.jbam.CalDataResidualConfig;
import org.baratinage.jbam.CalibrationConfig;
import org.baratinage.jbam.CalibrationData;
import org.baratinage.jbam.McmcConfig;
import org.baratinage.jbam.McmcCookingConfig;
import org.baratinage.jbam.McmcSummaryConfig;
import org.baratinage.jbam.Model;
import org.baratinage.jbam.ModelOutput;
import org.baratinage.jbam.PredictionConfig;
import org.baratinage.jbam.StructuralErrorModel;
import org.baratinage.jbam.utils.BamFilesHelpers;
import org.baratinage.jbam.utils.PeriodLayout;
import org.baratinage.ui.bam.ICalibratedModel;
import org.baratinage.ui.bam.ICalibrationData;
import org.baratinage.ui.bam.IModelDefinition;
import org.baratinage.ui.bam.IPredictionMaster;
import org.baratinage.ui.bam.IPriors;
import org.baratinage.ui.bam.IStructuralErrorModels;
import org.baratinage.ui.commons.DefaultStructuralErrorModels;
import org.baratinage.utils.ConsoleLogger;

public class BamExeConfig {

  // FIXME: should this class handle invalid error messages

  // FIXME: should have setters and getters?
  // setting calibratedModel should override modelDefinition, piors and structuralErrorModel
  public IModelDefinition modelDefinition;
  public IPriors priors;
  public IStructuralErrorModels structuralErrorModel;
  public ICalibratedModel calibratedModel;
  public ICalibrationData calibrationData;
  public IPredictionMaster predictionExperiments;

  public boolean canRun() {
    return canRunCalibration() && arePredictionsValid();
  }

  private boolean canRunCalibration() {
    // must have a valid model definition and valid priors
    if (modelDefinition == null) return false;
    if (priors == null) return false;
    AbstractParameter[] parameters = priors.getParameters();
    if (parameters == null) return false;
    if (calibrationData == null) return true; // calibration with no calibration data
    // must have valid calibration data
    PeriodLayout periodLayout = new PeriodLayout(parameters);
    CalibrationData calData = calibrationData.getCalibrationData();
    if (calData == null) return false;
    if (calData.inputs.length != modelDefinition.getInputNames().length) return false;
    if (calData.outputs.length != modelDefinition.getOutputNames().length) return false;
    if (calData.periodIndexColumns.size() != periodLayout.nPeriods.length) return false;
    return true;
  }

  private boolean arePredictionsValid() {
    // must have a valid model definition and valid priors
    if (modelDefinition == null) return false;
    if (priors == null) return false;
    // must have valid prediction configs
    if (predictionExperiments == null) return false;
    PeriodLayout periodLayout = new PeriodLayout(priors.getParameters());
    PredictionConfig[] predConfigs = predictionExperiments.getPredictionConfigs(periodLayout);
    if (predConfigs == null) return false;
    for (PredictionConfig pc : predConfigs) {
      if (pc.inputs.length != modelDefinition.getInputNames().length) return false;
      if (pc.outputs.length != modelDefinition.getOutputNames().length) return false;
    }
    return true;
  }

  private Model buildModel(String workspace) {
    String xTra = modelDefinition.getXtra(workspace);

    AbstractParameter[] parameters = priors.getParameters();

    String[] inputNames = modelDefinition.getInputNames();
    String[] outputNames = modelDefinition.getOutputNames();

    int nInputs = inputNames.length;
    int nOutputs = outputNames.length;

    Model model =
        new Model(
            BamFilesHelpers.CONFIG_MODEL,
            modelDefinition.getModelId(),
            nInputs,
            nOutputs,
            parameters,
            xTra,
            BamFilesHelpers.CONFIG_XTRA);

    return model;
  }

  private ModelOutput[] buildModelOutputs(Model model) {
    // FIXME currently supporting a single error model for all model outputs
    if (structuralErrorModel == null) {
      structuralErrorModel = new DefaultStructuralErrorModels(model.nOutput);
    }
    StructuralErrorModel[] structErrorModels = structuralErrorModel.getStructuralErrorModels();
    ModelOutput[] modelOutputs = new ModelOutput[model.nOutput];
    for (int k = 0; k < model.nOutput; k++) {
      modelOutputs[k] = new ModelOutput(k, structErrorModels[k]);
    }

    return modelOutputs;
  }

  private CalibrationData buildCalibrationData(Model model) {
    if (calibrationData == null) {
      return new EmptyCalibrationDataset(modelDefinition).getCalibrationData();
    }
    CalibrationData calibData = calibrationData.getCalibrationData();
    return calibData;
  }

  public CalibrationConfig buildCalibrationConfig(String workspace) {

    if (calibratedModel != null) {
      return calibratedModel.getCalibrationConfig();
    }

    Model model = buildModel(workspace);

    ModelOutput[] modelOutputs = buildModelOutputs(model);

    CalibrationData calibData = buildCalibrationData(model);

    CalDataResidualConfig calDataResidualConfig = new CalDataResidualConfig();
    McmcCookingConfig mcmcCookingConfig = new McmcCookingConfig();
    McmcSummaryConfig mcmcSummaryConfig = new McmcSummaryConfig();

    // FIXME: a IMcmc should be an argument that provides the MCMC configuration
    McmcConfig mcmcConfig = new McmcConfig();

    return new CalibrationConfig(
        model,
        modelOutputs,
        calibData,
        mcmcConfig,
        mcmcCookingConfig,
        mcmcSummaryConfig,
        calDataResidualConfig);
  }

  public PredictionConfig[] buildPredictionConfigs(String workspace) {
    CalibrationConfig calConfig = buildCalibrationConfig(workspace);
    PredictionConfig[] predConfigs =
        predictionExperiments.getPredictionConfigs(calConfig.periodLayout);
    if (predConfigs == null) {
      ConsoleLogger.log("No valid prediction set");
      return null;
    }
    return predConfigs;
  }

  public BaM buildBamForCalibration(String workspace) {
    PredictionConfig[] predConfigs = buildPredictionConfigs(workspace);
    CalibrationConfig calibConfig = buildCalibrationConfig(workspace);
    BaM bam = BaM.buildBamForCalibration(calibConfig, predConfigs);
    return bam;
  }
}

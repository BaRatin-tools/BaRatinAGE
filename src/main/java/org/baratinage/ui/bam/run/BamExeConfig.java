package org.baratinage.ui.bam.run;

import org.baratinage.jbam.AbstractParameter;
import org.baratinage.jbam.BaM;
import org.baratinage.jbam.CalDataResidualConfig;
import org.baratinage.jbam.CalibrationConfig;
import org.baratinage.jbam.CalibrationData;
import org.baratinage.jbam.CalibrationResult;
import org.baratinage.jbam.McmcConfig;
import org.baratinage.jbam.McmcCookingConfig;
import org.baratinage.jbam.McmcSummaryConfig;
import org.baratinage.jbam.Model;
import org.baratinage.jbam.ModelOutput;
import org.baratinage.jbam.PredictionConfig;
import org.baratinage.jbam.StructuralErrorModel;
import org.baratinage.jbam.utils.BamFilesHelpers;
import org.baratinage.jbam.utils.EmptyCalibrationDataset;
import org.baratinage.jbam.utils.PeriodLayout;
import org.baratinage.ui.bam.ICalibratedModel;
import org.baratinage.ui.bam.ICalibrationData;
import org.baratinage.ui.bam.IModelDefinition;
import org.baratinage.ui.bam.IPredictionMaster;
import org.baratinage.ui.bam.IPriors;
import org.baratinage.ui.bam.IStructuralErrorModels;
import org.baratinage.ui.bam.PredExpSet;
import org.baratinage.ui.commons.DefaultStructuralErrorModels;
import org.baratinage.utils.ConsoleLogger;

public class BamExeConfig {

  public IModelDefinition modelDefinition;
  public IPriors priors;
  public IStructuralErrorModels structuralErrorModel;
  public ICalibrationData calibrationData;
  public IPredictionMaster predictionExperiments;
  public ICalibratedModel calibratedModel;

  public boolean canRun() {
    // TODO: add enum run type argument
    return canRunPriorPrediction();
  }

  public boolean canRunPriorPrediction() {
    int nInputs;
    int nOutputs;
    if (isBamCalibratedModelValid()) {
      nInputs = calibratedModel.getCalibrationConfig().model.nInput;
      nOutputs = calibratedModel.getCalibrationConfig().model.nOutput;
    } else {
      if (isBamModelDefValid() && isBamPriorsValid()) {
        nInputs = modelDefinition.getInputNames().length;
        nOutputs = modelDefinition.getOutputNames().length;
      } else {
        return false;
      }
    }
    if (!isBamPredictionValid(nInputs, nOutputs)) {
      return false;
    }
    return true;
  }

  private boolean isBamCalibratedModelValid() {
    if (calibratedModel == null) {
      return false;
    }
    CalibrationConfig calConfig = calibratedModel.getCalibrationConfig();
    if (calConfig == null) {
      return false;
    }
    if (calConfig.model == null) {
      return false;
    }
    // even if not needed, a calibrated model should be able to provide results
    CalibrationResult calResult = calibratedModel.getCalibrationResults();
    if (calResult == null) {
      return false;
    }
    return true;
  }

  private boolean isBamModelDefValid() {
    if (modelDefinition == null) {
      return false;
    }
    int nPar = modelDefinition.getNumberOfParameters();
    if (nPar < 0) {
      return false;
    }
    String[] outputNames = modelDefinition.getOutputNames();
    if (outputNames == null) {
      return false;
    }
    String[] inputNames = modelDefinition.getInputNames();
    if (inputNames == null) {
      return false;
    }
    return true;
  }

  private boolean isBamPriorsValid() {
    if (priors == null) {
      return false;
    }
    AbstractParameter[] pars = priors.getParameters();
    if (pars == null) {
      return false;
    }
    if (modelDefinition == null) {
      return false;
    }
    int nPar = modelDefinition.getNumberOfParameters();
    if (nPar != pars.length) {
      ConsoleLogger.error(
          "RunPanel Error: number of parameters of bamPriors doesn't match expected number of"
              + " parameters");
      return false;
    }
    return true;
  }

  private boolean isBamPredictionValid(int nInputs, int nOutputs) {
    if (predictionExperiments == null) {
      return false;
    }
    PredExpSet experiments = predictionExperiments.getPredExps();
    if (experiments == null) {
      return false;
    }
    for (PredictionConfig predConf : experiments.getPredictionConfigs()) {
      if (predConf.inputs == null) {
        return false;
      }
      if (predConf.inputs.length != nInputs) {
        return false;
      }
      if (predConf.outputs == null) {
        return false;
      }
      if (predConf.outputs.length != nOutputs) {
        return false;
      }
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
      calibrationData = new EmptyCalibrationDataset(modelDefinition);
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

  public PredictionConfig[] buildPredictionConfigs() {
    PredExpSet predictions = predictionExperiments.getPredExps();
    if (predictions == null) {
      ConsoleLogger.log("No valid prediction set");
      return null;
    }
    PredictionConfig[] predConfigs = predictions.getPredictionConfigs();
    return predConfigs;
  }

  public BaM buildBamForCalibration(String workspace) {
    PredictionConfig[] predConfigs = buildPredictionConfigs();
    CalibrationConfig calibConfig = buildCalibrationConfig(workspace);
    BaM bam = BaM.buildBamForCalibration(calibConfig, predConfigs);
    return bam;
  }

  public PeriodLayout buildPeriodLayout() {
    return new PeriodLayout(priors.getParameters());
  }
}

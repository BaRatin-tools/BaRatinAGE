package org.baratinage.ui.bam.run;

import java.util.List;
import org.baratinage.jbam.CalibrationData;
import org.baratinage.jbam.UncertainData;
import org.baratinage.jbam.utils.BamFilesHelpers;
import org.baratinage.ui.bam.ICalibrationData;
import org.baratinage.ui.bam.IModelDefinition;

public class EmptyCalibrationDataset implements ICalibrationData {

  private final IModelDefinition modelDefinition;

  public EmptyCalibrationDataset(IModelDefinition modelDefinition) {
    this.modelDefinition = modelDefinition;
  }

  private static UncertainData[] buildEmptyUncertaintyDataArray(String[] names) {
    UncertainData[] data = new UncertainData[names.length];
    for (int k = 0; k < names.length; k++) {
      data[k] = new UncertainData(names[k], new double[] {});
    }
    return data;
  }

  @Override
  public UncertainData[] getInputs() {
    return buildEmptyUncertaintyDataArray(modelDefinition.getInputNames());
  }

  @Override
  public UncertainData[] getOutputs() {
    return buildEmptyUncertaintyDataArray(modelDefinition.getOutputNames());
  }

  @Override
  public CalibrationData getCalibrationData() {
    UncertainData[] inputs = getInputs();
    UncertainData[] outputs = getOutputs();
    String dataName = "no_calibration_data_file";
    return new CalibrationData(
        dataName,
        BamFilesHelpers.CONFIG_CALIBRATION,
        String.format(BamFilesHelpers.DATA_CALIBRATION, dataName),
        inputs,
        outputs);
  }

  @Override
  public List<String> getPeriodSetNames() {
    return List.of();
  }

  @Override
  public CalibrationData getCalibrationData(List<String> periodSetNames) {
    return getCalibrationData();
  }
}

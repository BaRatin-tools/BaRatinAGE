package org.baratinage.ui.bam;

import java.util.List;
import org.baratinage.jbam.CalibrationData;
import org.baratinage.jbam.UncertainData;

public interface ICalibrationData {
  public UncertainData[] getInputs();

  public UncertainData[] getOutputs();

  public CalibrationData getCalibrationData();

  public CalibrationData getCalibrationData(List<String> periodSetNames);

  public List<String> getPeriodSetNames();
}

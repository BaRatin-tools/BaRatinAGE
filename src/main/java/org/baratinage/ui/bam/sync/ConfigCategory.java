package org.baratinage.ui.bam.sync;

public enum ConfigCategory {
  MODEL(),
  PARAMETER_GUESS(),
  PARAMETER_DISTRIBUTION(),
  PARAMETER(),
  STRUCTURAL_ERROR(),
  CALIBRATION_DATA(),
  PREDICTION_INPUT(),
  PREDICTION_SETTINGS();

  public boolean affectsCalibration() {
    return !affectsPrediction();
  }

  public boolean affectsPrediction() {
    return this == PREDICTION_INPUT || this == PREDICTION_SETTINGS;
  }

  public boolean isParameter() {
    return (this == PARAMETER_GUESS || this == PARAMETER_DISTRIBUTION || this == PARAMETER);
  }
}

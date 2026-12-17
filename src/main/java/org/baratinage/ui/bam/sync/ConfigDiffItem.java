package org.baratinage.ui.bam.sync;

public record ConfigDiffItem(
    String key, ConfigCategory category, String subject, Object before, Object after) {
  public boolean affectsCalibration() {
    return category != null && category.affectsCalibration();
  }

  public boolean affectsPrediction() {
    return category != null && category.affectsPrediction();
  }
}

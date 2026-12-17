package org.baratinage.ui.bam.sync;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import org.baratinage.ui.bam.run.BamExecutionController;
import org.baratinage.utils.ConsoleLogger;

public record ConfigDiff(Status status, List<ConfigDiffItem> reasons) {
  public enum Status {
    NOT_COMPUTED,
    INVALID,
    UNKNOWN,
    IN_SYNC,
    OUT_OF_SYNC,
  }

  private record ReasonKey(ConfigCategory category, String subject) {}

  public ConfigDiff {
    reasons = reasons == null ? List.of() : List.copyOf(reasons);
  }

  public static ConfigDiff of(BamExecutionController exeCtrl) {

    if (exeCtrl.getLastRunResults() == null) {
      return ConfigDiff.notComputed();
    }

    ConfigSnapshot lastRunSnapshot = exeCtrl.getLastRunSnapshot();
    if (lastRunSnapshot == null || lastRunSnapshot.version() != ConfigSnapshot.VERSION) {
      return ConfigDiff.unknown();
    }

    if (!exeCtrl.config.canRun()) {
      return ConfigDiff.invalid();
    }

    try {
      ConfigSnapshot currentSnapshot =
          ConfigSnapshot.from(
              exeCtrl.config.buildCalibrationConfig(""), exeCtrl.config.buildPredictionConfigs(""));
      ConfigDiff diff = ConfigDiff.compare(lastRunSnapshot, currentSnapshot);
      if (diff.isOutOfSync()) {
        ConsoleLogger.log("Rating curve configuration differs from last run: " + diff.reasons());
      }
      return diff;
    } catch (Exception e) {
      ConsoleLogger.error(e);
      return ConfigDiff.unknown();
    }
  }

  public static ConfigDiff notComputed() {
    return new ConfigDiff(Status.NOT_COMPUTED, List.of());
  }

  public static ConfigDiff invalid() {
    return new ConfigDiff(Status.INVALID, List.of());
  }

  public static ConfigDiff unknown() {
    return new ConfigDiff(Status.UNKNOWN, List.of());
  }

  public static ConfigDiff compare(ConfigSnapshot before, ConfigSnapshot after) {
    Map<String, ConfigField> beforeFields = before.fields();
    Map<String, ConfigField> afterFields = after.fields();

    Set<String> keys = new TreeSet<>();
    keys.addAll(beforeFields.keySet());
    keys.addAll(afterFields.keySet());

    Map<ReasonKey, ConfigDiffItem> reasons = new LinkedHashMap<>();
    for (String key : keys) {
      ConfigField beforeField = beforeFields.get(key);
      ConfigField afterField = afterFields.get(key);
      if (beforeField != null
          && afterField != null
          && Objects.equals(beforeField.value(), afterField.value())) {
        continue;
      }
      if (beforeField == null && afterField == null) {
        continue;
      }
      ConfigField meta = beforeField != null ? beforeField : afterField;
      ConfigDiffItem reason =
          new ConfigDiffItem(
              key,
              meta.category(),
              meta.subject(),
              beforeField == null ? null : beforeField.value(),
              afterField == null ? null : afterField.value());
      ReasonKey reasonKey = new ReasonKey(reason.category(), reason.subject());
      reasons.putIfAbsent(reasonKey, reason);
    }
    List<ConfigDiffItem> list = new ArrayList<>(reasons.values());
    return new ConfigDiff(list.isEmpty() ? Status.IN_SYNC : Status.OUT_OF_SYNC, list);
  }

  public boolean isOutOfSync() {
    return status == Status.OUT_OF_SYNC;
  }

  public boolean isInvalid() {
    return status == Status.INVALID;
  }

  public boolean affectsCalibrationData() {
    return reasons.stream().anyMatch(i -> i.category() == ConfigCategory.CALIBRATION_DATA);
  }

  public boolean affectsModelConfiguration() {
    return reasons.stream()
        .anyMatch(i ->
            i.category() == ConfigCategory.MODEL
                || i.category() == ConfigCategory.PARAMETER
                || i.category() == ConfigCategory.PARAMETER_DISTRIBUTION
                || i.category() == ConfigCategory.PARAMETER_GUESS);
  }

  public boolean affectStructuralError() {
    return reasons.stream().anyMatch(i -> i.category() == ConfigCategory.STRUCTURAL_ERROR);
  }
}
